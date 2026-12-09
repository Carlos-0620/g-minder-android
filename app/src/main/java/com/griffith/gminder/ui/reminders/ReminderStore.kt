package com.griffith.gminder.ui.reminders

import com.griffith.gminder.data.local.Reminder
import com.griffith.gminder.data.local.ReminderDatabase
import com.griffith.gminder.location.LocationFix

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.griffith.gminder.reminders.WeeklySchedule

class ReminderStore(application: Application) : AndroidViewModel(application) {
    private val dao = ReminderDatabase.get(application).reminders()
    private var observation: Job? = null
    private var recurrence: Job? = null

    var reminders by mutableStateOf<List<Reminder>?>(null)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var writeError by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init { load() }

    fun load() {
        observation?.cancel()
        loadError = null
        observation = viewModelScope.launch {
            try { dao.observeAll().collect { saved ->
                reminders = saved
                recurrence?.cancel()
                val next = saved.filter { it.completed && it.repeatDays > 0 }.mapNotNull { it.nextActivationAt }.minOrNull()
                if (next != null) recurrence = viewModelScope.launch {
                    delay((next - System.currentTimeMillis()).coerceAtLeast(1_000L))
                    refreshRecurring()
                }
            } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { loadError = "Saved reminders could not be loaded. Please try again." }
        }
    }

    fun add(title: String, note: String, place: String, placeName: String, repeatDays: Int, onSaved: () -> Unit) {
        if (saving) return
        if ((repeatDays !in 0..127) || title.isBlank() || LocationFix.fromMapQuery(place) == null) {
            writeError = "Enter a title and confirm a location before saving."
            return
        }
        write {
            dao.insert(Reminder(java.util.UUID.randomUUID().toString(), title.trim(), note.trim(), place, placeName = placeName.trim().take(200), repeatDays = repeatDays))
            onSaved()
        }
    }

    fun setCompleted(id: String, completed: Boolean, onSaved: () -> Unit = {}) {
        if (saving) return
        write {
            val reminder = checkNotNull(dao.find(id))
            val next = if (completed && reminder.repeatDays > 0) WeeklySchedule.nextActivation(reminder.repeatDays, System.currentTimeMillis()) else null
            check(dao.setCompleted(id, completed, next) == 1)
            if (completed) com.griffith.gminder.notifications.ReminderNotifications.cancel(getApplication(), id)
            onSaved()
        }
    }

    fun refreshRecurring() {
        viewModelScope.launch {
            try { dao.reactivateDue(System.currentTimeMillis()) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { loadError = "Repeating reminders could not be updated. Please try again." }
        }
    }

    fun deleteCompleted(id: String, onDeleted: () -> Unit) {
        if (saving) return
        write {
            check(dao.deleteCompleted(id) == 1)
            com.griffith.gminder.notifications.ReminderNotifications.cancel(getApplication(), id)
            onDeleted()
        }
    }

    fun dismissError() { writeError = null }

    private fun write(action: suspend () -> Unit) {
        saving = true
        writeError = null
        viewModelScope.launch {
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { writeError = "The change could not be saved. Please try again." }
            finally { saving = false }
        }
    }
}
