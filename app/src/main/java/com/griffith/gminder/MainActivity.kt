package com.griffith.gminder

import com.griffith.gminder.location.CurrentLocationCapture
import com.griffith.gminder.notifications.ReminderMonitoring
import com.griffith.gminder.location.LocationFix
import com.griffith.gminder.location.ReminderRange
import com.griffith.gminder.navigation.openMaps
import com.griffith.gminder.profile.ProfileName
import com.griffith.gminder.sensors.LightAwareActivity
import com.griffith.gminder.ui.components.AboutScreen
import com.griffith.gminder.ui.components.AppDrawer
import com.griffith.gminder.ui.components.CurrentLocationCard
import com.griffith.gminder.ui.components.Page
import com.griffith.gminder.ui.home.HomeScreen
import com.griffith.gminder.ui.location.MapLocationPicker
import com.griffith.gminder.ui.location.NearbyScreen
import com.griffith.gminder.ui.profile.ProfileForm
import com.griffith.gminder.ui.profile.WelcomeFlow
import com.griffith.gminder.ui.reminders.ReminderDetailsActivity
import com.griffith.gminder.ui.reminders.RepeatPicker
import com.griffith.gminder.reminders.WeeklySchedule
import com.griffith.gminder.ui.reminders.ReminderStore
import com.griffith.gminder.ui.settings.SettingsScreen
import com.griffith.gminder.ui.theme.GMinderTheme

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.ViewModelProvider

class MainActivity : LightAwareActivity() {
    private lateinit var reminderStore: ReminderStore
    private var reminderRangeMetres by mutableStateOf(ReminderRange.DEFAULT_METRES)

    private fun setReminderRange(metres: Int) {
        reminderRangeMetres = ReminderRange.normalise(metres)
        getSharedPreferences("reminder_settings", MODE_PRIVATE).edit()
            .putInt("radius_metres", reminderRangeMetres).apply()
    }

    private lateinit var locationCapture: CurrentLocationCapture
    private var locationPermissionPurpose: String? = null
    private var locationScreenVisible = false
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val purpose = locationPermissionPurpose
        locationPermissionPurpose = null
        when (purpose) {
            "capture" -> if (locationScreenVisible) {
                if (locationCapture.hasPermission()) locationCapture.start() else locationCapture.permissionDenied()
            }
            "notifications" -> if (ReminderMonitoring.hasLocation(this)) requestReminderMonitoring() else { ReminderMonitoring.status = "Location permission was not granted." }
        }
    }

    private fun requestCurrentLocation() {
        if (locationCapture.hasPermission()) locationCapture.start()
        else {
            locationPermissionPurpose = "capture"
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) requestReminderMonitoring() else ReminderMonitoring.status = "Notification permission was not granted."
    }

    private fun setReminderNotifications(enabled: Boolean) {
        if (!enabled) ReminderMonitoring.stop(this) else requestReminderMonitoring()
    }

    private fun requestReminderMonitoring() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!ReminderMonitoring.canNotify(this)) {
            ReminderMonitoring.status = "Allow reminder notifications in Android settings."
        } else if (!ReminderMonitoring.hasLocation(this)) {
            locationPermissionPurpose = "notifications"
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else ReminderMonitoring.start(this)
    }

    private fun openNotificationSettings() {
        startActivity(Intent(if (android.os.Build.VERSION.SDK_INT >= 26) android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS else android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            if (android.os.Build.VERSION.SDK_INT >= 26) putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
            else data = android.net.Uri.parse("package:$packageName")
        })
    }

    override fun onResume() {
        super.onResume()
        ReminderMonitoring.restore(this)
        if (ReminderMonitoring.enabled && (!ReminderMonitoring.canNotify(this) || !ReminderMonitoring.hasLocation(this))) {
            ReminderMonitoring.stop(this)
            ReminderMonitoring.status = "Monitoring stopped. Check notification and location permissions."
        } else if (ReminderMonitoring.enabled && !ReminderMonitoring.running) ReminderMonitoring.start(this)
    }

    override fun onStart() {
        super.onStart()
        if (::reminderStore.isInitialized) reminderStore.refreshRecurring()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("location_permission_purpose", locationPermissionPurpose)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        if (::locationCapture.isInitialized) locationCapture.cancel()
        super.onStop()
    }
    private val details = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        locationPermissionPurpose = savedInstanceState?.getString("location_permission_purpose")
        reminderStore = ViewModelProvider(this)[ReminderStore::class.java]
        reminderRangeMetres = ReminderRange.normalise(
            getSharedPreferences("reminder_settings", MODE_PRIVATE).getInt("radius_metres", ReminderRange.DEFAULT_METRES)
        )
        locationCapture = CurrentLocationCapture(this)
        setContent {
            GMinderTheme(darkTheme = useDarkTheme) {
                val profilePreferences = remember { getSharedPreferences("local_profile", MODE_PRIVATE) }
                var profileName by remember { mutableStateOf(ProfileName.validated(profilePreferences.getString("name", "").orEmpty())) }
                val saveProfile: (String) -> Unit = { name ->
                    profilePreferences.edit().putString("name", name).apply()
                    profileName = name
                }
                if (profileName == null) {
                    WelcomeFlow(onProfileCreated = saveProfile)
                    return@GMinderTheme
                }
                val name = profileName.orEmpty()
                val reminders = reminderStore.reminders
                if (reminders == null) {
                    Page("My reminders") {
                        Text(reminderStore.loadError ?: "Loading saved reminders…")
                        if (reminderStore.loadError != null) Button(onClick = reminderStore::load) { Text("Try again") }
                    }
                    return@GMinderTheme
                }
                var screen by rememberSaveable { mutableStateOf("home") }
                var title by rememberSaveable { mutableStateOf("") }
                var note by rememberSaveable { mutableStateOf("") }
                var place by rememberSaveable { mutableStateOf("") }
                var placeName by rememberSaveable { mutableStateOf("") }
                var repeatDays by rememberSaveable { mutableStateOf(0) }
                var attempted by rememberSaveable { mutableStateOf(false) }
                var completedOnly by rememberSaveable { mutableStateOf(false) }
                DisposableEffect(screen) {
                    locationScreenVisible = screen == "location"
                    onDispose { locationScreenVisible = false; locationCapture.cancel() }
                }
                val goBack = {
                    screen = when (screen) {
                        "map" -> "location"
                        "location" -> "create"
                        "create" -> "reminders"
                        "intro" -> "about"
                        else -> "home"
                    }
                }
                val newReminder = {
                    title = ""; note = ""; place = ""; placeName = ""; repeatDays = 0; attempted = false; screen = "create"
                }
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                BackHandler(screen != "home" && !drawer.isOpen, onBack = goBack)
                BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
                ModalNavigationDrawer(
                    drawerState = drawer,
                    gesturesEnabled = screen != "map",
                    drawerContent = { AppDrawer(name, screen) { route -> screen = route; scope.launch { drawer.close() } } }
                ) {
                    if (screen == "intro") {
                        WelcomeFlow(existingName = name, onReturn = { screen = "about" }, onProfileCreated = saveProfile)
                    } else Page(when (screen) { "home" -> "Home"; "create" -> "Create Reminder"; "location" -> "Choose Location"; "map" -> "Pin on Map"; "settings" -> "Settings"; "nearby" -> "Nearby reminders"; "profile" -> "My profile"; "about" -> "About G-Minder"; else -> "My Reminders" },
                        back = if (screen == "home") null else goBack,
                        onMenu = { scope.launch { drawer.open() } }, showTitle = screen != "home") {
                        reminderStore.writeError?.let { message ->
                            Text(message, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = reminderStore::dismissError) { Text("Dismiss") }
                        }
                        reminderStore.loadError?.let { message ->
                            Text(message, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = reminderStore::load) { Text("Try again") }
                        }
                        when (screen) {
                            "home" -> {
                                HomeScreen(
                                    name = name,
                                    activeCount = reminders.count { !it.completed },
                                    completedCount = reminders.count { it.completed },
                                    onViewReminders = { completedOnly = it; screen = "reminders" },
                                    onNewReminder = newReminder,
                                    onActivity = { suggested -> title = suggested; note = ""; place = ""; placeName = ""; repeatDays = 0; attempted = false; screen = "create" }
                                )
                            }
                            "reminders" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(!completedOnly, { completedOnly = false }, { Text("Active") })
                                    FilterChip(completedOnly, { completedOnly = true }, { Text("Completed") })
                                }
                                val visible = reminders.filter { it.completed == completedOnly }
                                if (visible.isEmpty()) Text(if (completedOnly) "No completed reminders yet." else "No active reminders. Create one to get started.")
                                visible.forEach { reminder ->
                                    Card(onClick = {
                                        // Explicit Android intent: open our own details activity.
                                        details.launch(Intent(this@MainActivity, ReminderDetailsActivity::class.java).apply {
                                            putExtra("id", reminder.id); putExtra("title", reminder.title)
                                            putExtra("note", reminder.note); putExtra("place", reminder.place)
                                            putExtra("completed", reminder.completed)
                                        })
                                    }, modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(reminder.title, style = MaterialTheme.typography.titleLarge)
                                            Text(reminder.displayPlace)
                                            if (reminder.repeatDays > 0) Text("Weekly - ${WeeklySchedule.describe(reminder.repeatDays)}", style = MaterialTheme.typography.bodyMedium)
                                            Text(if (reminder.completed) "Completed · View details" else "Active · View details", color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                Button(onClick = newReminder, modifier = Modifier.fillMaxWidth()) { Text("+ New reminder") }
                            }
                            "settings" -> SettingsScreen(lightLevel, hasLightSensor, lightSensorActive, adaptToLight, useDarkTheme, ::setLightAdaptation, reminderRangeMetres, ::setReminderRange, ::setReminderNotifications, ::openNotificationSettings)
                            "nearby" -> NearbyScreen(reminders, reminderRangeMetres, ::setReminderNotifications, ::openNotificationSettings) { screen = "settings" }
                            "profile" -> ProfileForm(name = name, onSave = saveProfile)
                            "about" -> AboutScreen { screen = "intro" }
                            "create" -> {
                                Text("What would you like to remember?", style = MaterialTheme.typography.titleLarge)
                                OutlinedTextField(title, { title = it.take(100) }, label = { Text("Title *") }, singleLine = true, isError = attempted && title.isBlank(), modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(note, { note = it.take(500) }, label = { Text("Notes (optional)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                                RepeatPicker(repeatDays) { repeatDays = it }
                                OutlinedButton(onClick = { screen = "location" }, modifier = Modifier.fillMaxWidth()) { Text(placeName.ifBlank { if (place.isBlank()) "Choose a location *" else "Saved location" }) }
                                if (attempted && (title.isBlank() || place.isBlank())) Text("Enter a title and choose a location.", color = MaterialTheme.colorScheme.error)
                                Text("Reminders are saved on this phone. Enable reminder notifications in Settings for nearby alerts.", style = MaterialTheme.typography.bodySmall)
                                Button(enabled = !reminderStore.saving, onClick = {
                                    attempted = true
                                    if (title.isNotBlank() && place.isNotBlank()) {
                                        reminderStore.add(title, note, place, placeName, repeatDays) {
                                            completedOnly = false; screen = "reminders"
                                        }
                                    }
                                }, modifier = Modifier.fillMaxWidth()) { Text(if (reminderStore.saving) "Saving…" else "Save reminder") }
                            }
                            "location" -> {
                                Text("Pick a place", style = MaterialTheme.typography.headlineMedium)
                                OutlinedButton(onClick = { screen = "map" }, modifier = Modifier.fillMaxWidth()) { Text("Search places or pin on map") }
                                Text("Selected location: ${if (place.isBlank()) "None yet" else placeName.ifBlank { "Saved location" }}")
                                if (place.isNotBlank()) {
                                    Button(onClick = { screen = "create" }, modifier = Modifier.fillMaxWidth()) { Text("Use this location") }
                                    OutlinedButton(onClick = { openMaps(place) }, modifier = Modifier.fillMaxWidth()) { Text("Preview in Maps") }
                                }
                                CurrentLocationCard(locationCapture, ::requestCurrentLocation) { query, name -> place = query; placeName = name; screen = "create" }
                            }
                            "map" -> MapLocationPicker(LocationFix.fromMapQuery(place) ?: locationCapture.fix) { query, name ->
                                place = query
                                placeName = name
                                screen = "create"
                            }
                        }
                    }
                }
            }
        }
    }
}
