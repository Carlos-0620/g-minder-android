package com.griffith.gminder.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderDatabaseTest {
    @Test fun versionOneUpgradeKeepsExistingReminderAndAllowsNamedLocations() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test-${java.util.UUID.randomUUID()}.db"
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE reminders (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, note TEXT NOT NULL, place TEXT NOT NULL, completed INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
            old.execSQL("INSERT INTO reminders VALUES ('old', 'Groceries', '', '53.3, -6.2', 0, 1)")
            old.version = 1
        }
        val database = Room.databaseBuilder(context, ReminderDatabase::class.java, name)
            .addMigrations(ReminderDatabase.MIGRATION_1_2, ReminderDatabase.MIGRATION_2_3, ReminderDatabase.MIGRATION_3_4, ReminderDatabase.MIGRATION_4_5).build()
        try {
            val old = database.reminders().find("old")!!
            assertEquals("53.3, -6.2", old.place)
            assertEquals("Saved location", old.displayPlace)
            val named = Reminder("named", "Coffee", "", "53.4, -6.3", placeName = "Mister Magpie")
            database.reminders().insert(named)
            assertEquals("Mister Magpie", database.reminders().find("named")!!.displayPlace)
        } finally { database.close(); context.deleteDatabase(name) }
    }

    @Test fun singleWeekdayUpgradePreservesScheduleAndSupportsSeveralDays() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "weekday-upgrade-${java.util.UUID.randomUUID()}.db"
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE reminders (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, note TEXT NOT NULL, place TEXT NOT NULL, completed INTEGER NOT NULL, createdAt INTEGER NOT NULL, placeName TEXT NOT NULL DEFAULT '', repeatDay INTEGER DEFAULT NULL, nextActivationAt INTEGER DEFAULT NULL)")
            old.execSQL("INSERT INTO reminders VALUES ('old', 'Groceries', '', '53.3, -6.2', 1, 1, 'Tesco', 3, 2000)")
            old.version = 3
        }
        var database = Room.databaseBuilder(context, ReminderDatabase::class.java, name)
            .addMigrations(ReminderDatabase.MIGRATION_3_4, ReminderDatabase.MIGRATION_4_5).build()
        try {
            val old = database.reminders().find("old")!!
            assertEquals(4, old.repeatDays)
            assertEquals(2000L, old.nextActivationAt)
            val multi = Reminder("multi", "Gym", "", "53.3, -6.2", repeatDays = 21)
            database.reminders().insert(multi)
            database.close()
            database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
            assertEquals(multi, database.reminders().find("multi"))
        } finally { database.close(); context.deleteDatabase(name) }
    }

    @Test fun remindersAndCompletionSurviveClosingAndReopeningDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "reminder-test-${java.util.UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
        try {
            val reminder = Reminder("saved", "Buy groceries", "Milk and bread", "53.29000, -6.20000", createdAt = 1L)
            database.reminders().insert(reminder)
            assertEquals(1, database.reminders().setCompleted(reminder.id, true))
            database.close()
            database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
            assertEquals(reminder.copy(completed = true), database.reminders().find(reminder.id))
            assertEquals(listOf(reminder.copy(completed = true)), database.reminders().observeAll().first())
            assertEquals(1, database.reminders().setCompleted(reminder.id, false))
            database.close()
            database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
            assertEquals(reminder, database.reminders().find(reminder.id))
        } finally { database.close(); context.deleteDatabase(name) }
    }

    @Test fun insertConflictCannotOverwriteAnExistingReminder() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ReminderDatabase::class.java).build()
        try {
            val reminder = Reminder("same-id", "Original", "Keep this note", "53.3, -6.2")
            database.reminders().insert(reminder)
            var rejected = false
            try { database.reminders().insert(reminder.copy(title = "Replacement")) }
            catch (_: android.database.sqlite.SQLiteConstraintException) { rejected = true }
            assertTrue(rejected)
            assertEquals(reminder, database.reminders().find(reminder.id))
            assertEquals(0, database.reminders().setCompleted("missing", true))
        } finally { database.close() }
    }

    @Test fun deletionOnlyRemovesCompletedReminderAndPersistsAfterReopening() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "delete-test-${java.util.UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
        try {
            val active = Reminder("active", "Groceries", "", "53.3, -6.2")
            val completed = active.copy(id = "completed", completed = true)
            val keep = completed.copy(id = "keep")
            listOf(active, completed, keep).forEach { database.reminders().insert(it) }
            assertEquals(0, database.reminders().deleteCompleted(active.id))
            assertEquals(1, database.reminders().deleteCompleted(completed.id))
            assertEquals(0, database.reminders().deleteCompleted(completed.id))
            database.close()
            database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
            assertNull(database.reminders().find(completed.id))
            assertEquals(active, database.reminders().find(active.id))
            assertEquals(keep, database.reminders().find(keep.id))
            assertEquals(2, database.reminders().observeAll().first().size)
        } finally { database.close(); context.deleteDatabase(name) }
    }

    @Test fun weeklyReminderReactivatesWhenDueAndDeletionCancelsItsRepeat() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ReminderDatabase::class.java).build()
        try {
            val reminder = Reminder("weekly", "Groceries", "", "53.3, -6.2", repeatDays = 21)
            database.reminders().insert(reminder)
            database.reminders().setCompleted(reminder.id, true, 2000L)
            assertEquals(0, database.reminders().reactivateDue(1999L))
            assertTrue(database.reminders().find(reminder.id)!!.completed)
            assertEquals(1, database.reminders().reactivateDue(2000L))
            assertEquals(reminder, database.reminders().find(reminder.id))
            database.reminders().setCompleted(reminder.id, true, 3000L)
            assertEquals(1, database.reminders().deleteCompleted(reminder.id))
            assertEquals(0, database.reminders().reactivateDue(4000L))
            assertNull(database.reminders().find(reminder.id))
        } finally { database.close() }
    }

    @Test fun notificationClaimsSurviveRestartAndResetForTheNextRepeat() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "notification-test-${java.util.UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
        try {
            val reminder = Reminder("alert", "Coffee", "", "53.3, -6.2", repeatDays = 21)
            database.reminders().insert(reminder)
            assertEquals(1, database.reminders().claimNotification(reminder.id, 1000L))
            database.close()
            database = Room.databaseBuilder(context, ReminderDatabase::class.java, name).build()
            assertEquals(0, database.reminders().claimNotification(reminder.id, 1001L))
            assertEquals(1, database.reminders().completeFromNotification(reminder.id, 2000L))
            assertEquals(0, database.reminders().completeFromNotification(reminder.id, 3000L))
            assertEquals(0, database.reminders().claimNotification(reminder.id, 1002L))
            assertEquals(1, database.reminders().reactivateDue(2000L))
            assertEquals(1, database.reminders().claimNotification(reminder.id, 2001L))
        } finally { database.close(); context.deleteDatabase(name) }
    }

    @Test fun flowStartsEmptyAndKeepsCreationOrderAcrossStatusChanges() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ReminderDatabase::class.java).build()
        try {
            assertTrue(database.reminders().observeAll().first().isEmpty())
            val older = Reminder("older", "Coffee beans", "", "53.3, -6.2", createdAt = 1L)
            val newer = Reminder("newer", "Groceries", "", "53.4, -6.3", createdAt = 2L)
            database.reminders().insert(newer)
            database.reminders().insert(older)
            database.reminders().setCompleted(older.id, true)
            assertEquals(listOf(older.copy(completed = true), newer), database.reminders().observeAll().first())
        } finally { database.close() }
    }
}
