package com.griffith.gminder.ui.components

import com.griffith.gminder.location.CurrentLocationCapture
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CurrentLocationCard(capture: CurrentLocationCapture, onCapture: () -> Unit, onSelect: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var attempted by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Use where I am", style = MaterialTheme.typography.titleLarge)
            if (capture.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            capture.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { attempted = false; name = ""; onCapture() }, enabled = !capture.loading, modifier = Modifier.fillMaxWidth()) {
                Text(if (capture.loading) "Finding location..." else if (capture.fix != null) "Refresh location" else "Use my current location")
            }
            if (capture.loading) TextButton(onClick = capture::cancel) { Text("Cancel") }
            capture.fix?.let { fix ->
                val nameMissing = attempted && name.isBlank()
                OutlinedTextField(
                    name, { name = it.take(200) }, label = { Text("Location name") },
                    placeholder = { Text("For example, Home or Work") }, singleLine = true,
                    isError = nameMissing,
                    supportingText = { if (nameMissing) Text("Give this place a name.") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    attempted = true
                    if (name.isNotBlank()) onSelect(fix.mapQuery, name.trim())
                }, modifier = Modifier.fillMaxWidth()) { Text("Use this location") }
            }
        }
    }
}
