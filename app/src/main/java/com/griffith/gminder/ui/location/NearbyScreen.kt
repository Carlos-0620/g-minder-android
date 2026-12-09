package com.griffith.gminder.ui.location

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.griffith.gminder.data.local.Reminder
import com.griffith.gminder.location.LocationFix
import com.griffith.gminder.notifications.ReminderMonitoring
import com.griffith.gminder.ui.components.ReminderNotificationCard
import kotlin.math.ceil

@Composable
fun NearbyScreen(reminders: List<Reminder>, radiusMetres: Int, onEnabled: (Boolean) -> Unit, onAndroidSettings: () -> Unit, onRange: () -> Unit) {
    ReminderNotificationCard(onEnabled, onAndroidSettings)
    val active = reminders.filter { !it.completed && LocationFix.fromMapQuery(it.place) != null }
    Text("Range: $radiusMetres m - ${active.size} active reminders", style = MaterialTheme.typography.titleMedium)
    TextButton(onClick = onRange) { Text("Change range") }
    if (active.isEmpty()) Text("Create an active reminder to start checking nearby places.")
    active.forEach { reminder ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(reminder.title, style = MaterialTheme.typography.titleMedium)
                Text(reminder.displayPlace)
                Text(ReminderMonitoring.distances[reminder.id]?.let { "About ${ceil(it).toLong()} m away" }
                    ?: if (ReminderMonitoring.enabled) "Waiting for location" else "Monitoring is off", style = MaterialTheme.typography.bodyMedium)
                if (reminder.notifiedAt != null) Text("Already notified - mark completed when finished.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
