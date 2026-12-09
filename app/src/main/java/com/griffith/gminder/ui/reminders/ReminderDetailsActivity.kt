package com.griffith.gminder.ui.reminders

import com.griffith.gminder.navigation.openMaps
import com.griffith.gminder.sensors.LightAwareActivity
import com.griffith.gminder.ui.components.Page
import com.griffith.gminder.ui.theme.GMinderTheme

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider

class ReminderDetailsActivity : LightAwareActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = ViewModelProvider(this)[ReminderStore::class.java]
        val reminderId = intent.getStringExtra("id").orEmpty()
        setContent {
            GMinderTheme(darkTheme = useDarkTheme) {
                Page("Reminder Details", back = { finish() }) {
                    store.loadError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                        Button(onClick = store::load) { Text("Try again") }
                    }
                    val reminders = store.reminders
                    if (reminders == null) {
                        if (store.loadError == null) Text("Loading saved reminder…")
                        return@Page
                    }
                    val reminder = reminders.firstOrNull { it.id == reminderId }
                    if (reminder == null) { Text("This reminder is no longer available."); return@Page }
                    store.writeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text(reminder.title, style = MaterialTheme.typography.headlineMedium)
                    SuggestionChip(onClick = {}, label = { Text(if (reminder.completed) "Completed" else "Active") })
                    Text("LOCATION", style = MaterialTheme.typography.labelLarge)
                    Text(reminder.place, style = MaterialTheme.typography.titleLarge)
                    Text("NOTES", style = MaterialTheme.typography.labelLarge)
                    Text(reminder.note.ifBlank { "No notes added." })
                    OutlinedButton(onClick = { openMaps(reminder.place) }, modifier = Modifier.fillMaxWidth()) { Text("Open in Maps") }
                    Button(enabled = !store.saving, onClick = {
                        store.setCompleted(reminder.id, !reminder.completed) { finish() }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (store.saving) "Saving…" else if (reminder.completed) "Mark active" else "Mark completed") }
                }
            }
        }
    }
}
