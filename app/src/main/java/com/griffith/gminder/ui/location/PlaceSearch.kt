package com.griffith.gminder.ui.location

import com.griffith.gminder.location.PlaceResult
import com.griffith.gminder.location.PlaceResults

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

internal class PlaceLookup(private val context: android.content.Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "Place lookup").apply { isDaemon = true } }
    @Volatile private var generation = 0
    @Volatile private var closed = false
    @Volatile private var connection: HttpURLConnection? = null
    private var job: Future<*>? = null
    private var timeout: Runnable? = null
    private var fallbackStarted = false
    private var lastRequest = -2_000L
    private val cache = linkedMapOf<String, List<PlaceResult>>()

    var loading by mutableStateOf(false)
        private set
    var results by mutableStateOf<List<PlaceResult>>(emptyList())
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun cancel() {
        fallbackStarted = false
        generation++
        timeout?.let(handler::removeCallbacks)
        timeout = null
        job?.cancel(true)
        job = null
        connection?.disconnect()
        connection = null
        loading = false
        results = emptyList()
        message = null
    }

    fun search(query: String) {
        cancel()
        val text = query.trim()
        if (text.length < 3) { message = "Enter at least 3 characters."; return }
        val cacheKey = text.lowercase(Locale.ROOT)
        cache[cacheKey]?.let { results = it; showResultMessage(); return }
        val now = SystemClock.elapsedRealtime()
        if (now - lastRequest < 1_200L) { message = "Please wait a moment before searching again."; return }
        lastRequest = now
        val request = generation
        loading = true
        message = "Searching…"
        timeout = Runnable {
            if (!closed && request == generation) {
                job?.cancel(true)
                connection?.disconnect()
                searchWithDevice(text, request, cacheKey)
            }
        }.also { handler.postDelayed(it, 15_000L) }
        job = worker.submit {
            var active: HttpURLConnection? = null
            try {
                if (closed || request != generation) return@submit
                val url = URL("https://photon.komoot.io/api/?q=${URLEncoder.encode(text, "UTF-8")}&limit=8&lang=en")
                active = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6_000
                    readTimeout = 8_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "G-Minder/1.0 (+https://github.com/Carlos-0620/g-minder-android)")
                    setRequestProperty("Accept", "application/json")
                }
                connection = active
                if (closed || request != generation) return@submit
                val responseCode = active.responseCode
                if (responseCode != 200) throw IOException(if (responseCode == 429) "busy" else "network")
                val bytes = active.inputStream.use { it.readBytesLimited(512_000) }
                val matches = PlaceResults.parse(bytes.toString(Charsets.UTF_8))
                handler.post {
                    if (closed || request != generation) return@post
                    finishRequest()
                    cache[cacheKey] = matches
                    if (cache.size > 20) cache.remove(cache.keys.first())
                    results = matches
                    showResultMessage()
                }
            } catch (error: Exception) {
                android.util.Log.w("PlaceLookup", "Search failed: ${error.javaClass.simpleName}")
                handler.post {
                    if (closed || request != generation) return@post
                    if (error.message == "busy") {
                        finishRequest()
                        message = "Search is busy. Please try again shortly."
                    } else searchWithDevice(text, request, cacheKey)
                }
            } finally {
                active?.disconnect()
                if (connection === active) connection = null
            }
        }
    }

    // Use Android's geocoder if the public Photon service is unavailable.
    private fun searchWithDevice(text: String, request: Int, cacheKey: String) {
        if (closed || request != generation || fallbackStarted) return
        fallbackStarted = true
        if (!android.location.Geocoder.isPresent()) {
            finishRequest()
            message = "Place search is unavailable. Try again shortly, or tap the map."
            return
        }
        message = "Trying alternative search..."
        timeout?.let(handler::removeCallbacks)
        timeout = Runnable {
            if (!closed && request == generation) {
                cancel()
                message = "Place search is unavailable. Try again shortly, or tap the map."
            }
        }.also { handler.postDelayed(it, 10_000L) }
        fun deliver(addresses: List<android.location.Address>) {
            val matches = addresses.mapNotNull { address ->
                if (!address.hasLatitude() || !address.hasLongitude()) return@mapNotNull null
                val point = com.griffith.gminder.location.LocationFix.from(address.latitude, address.longitude, null, 0L) ?: return@mapNotNull null
                val label = address.featureName?.takeIf { it.isNotBlank() }
                    ?: address.thoroughfare ?: address.locality ?: text
                PlaceResult(label, address.getAddressLine(0).orEmpty(), point)
            }.distinctBy { it.point.mapQuery }.take(5)
            handler.post {
                if (closed || request != generation) return@post
                finishRequest()
                cache[cacheKey] = matches
                if (cache.size > 20) cache.remove(cache.keys.first())
                results = matches
                showResultMessage()
            }
        }
        fun failed() { handler.post {
            if (closed || request != generation) return@post
            finishRequest()
            message = "Place search is unavailable. Try again shortly, or tap the map."
        } }
        val geocoder = android.location.Geocoder(context, Locale.getDefault())
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                geocoder.getFromLocationName(text, 5, object : android.location.Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<android.location.Address>) = deliver(addresses)
                    override fun onError(errorMessage: String?) = failed()
                })
            } catch (_: Exception) { failed() }
        } else {
            job = worker.submit {
                try {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocationName(text, 5).orEmpty()
                    deliver(addresses)
                } catch (_: Exception) { failed() }
            }
        }
    }

    private fun finishRequest() {
        timeout?.let(handler::removeCallbacks)
        timeout = null
        generation++
        loading = false
    }

    private fun showResultMessage() {
        message = when (results.size) {
            0 -> "No places found. Try adding a town or street, or choose a map pin."
            1 -> "1 place found"
            else -> "${results.size} places found"
        }
    }

    fun close() { closed = true; cancel(); worker.shutdownNow() }
}

private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8_192)
    while (true) {
        val count = read(buffer)
        if (count == -1) break
        if (output.size() + count > limit) throw IOException("Response too large")
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

@Composable
fun PlaceSearch(onSelect: (PlaceResult) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val lookup = remember(context) { PlaceLookup(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    DisposableEffect(lookup, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) lookup.cancel() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); lookup.close() }
    }
    OutlinedTextField(query, { query = it.take(160); lookup.cancel(); selectedKey = null }, label = { Text("Search for a place") },
        placeholder = { Text("Tesco Dublin") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Button(onClick = { focus.clearFocus(); selectedKey = null; lookup.search(query) }, enabled = query.trim().length >= 3 && !lookup.loading,
        modifier = Modifier.fillMaxWidth()) { Text(if (lookup.loading) "Searching…" else "Search places") }
    lookup.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    if (lookup.results.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lookup.results.forEach { result ->
                OutlinedCard(onClick = { selectedKey = result.key; onSelect(result); focus.clearFocus() }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(result.name, style = MaterialTheme.typography.titleMedium)
                            if (result.address.isNotBlank()) Text(result.address, style = MaterialTheme.typography.bodySmall)
                        }
                        RadioButton(selected = selectedKey == result.key, onClick = null)
                    }
                }
            }
        }
    }
}
