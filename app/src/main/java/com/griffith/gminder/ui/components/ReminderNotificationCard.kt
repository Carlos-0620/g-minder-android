package com.griffith.gminder.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.griffith.gminder.notifications.ReminderMonitoring

@Composable
fun ReminderNotificationCard(onEnabled: (Boolean) -> Unit, onAndroidSettings: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Reminder notifications", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = ReminderMonitoring.enabled, onCheckedChange = onEnabled)
            }
            Text("Checks nearby places while you use other apps or lock the phone.", style = MaterialTheme.typography.bodyMedium)
            Text(ReminderMonitoring.status, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onAndroidSettings) { Text("Android notification settings") }
        }
    }
}
