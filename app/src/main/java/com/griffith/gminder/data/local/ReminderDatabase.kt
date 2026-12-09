package com.griffith.gminder.data.local

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey val id: String,
    val title: String,
    val note: String,
    val place: String,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "''") val placeName: String = "",
    @ColumnInfo(defaultValue = "NULL") val repeatDay: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val nextActivationAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val repeatDays: Int = 0,
    @ColumnInfo(defaultValue = "NULL") val notifiedAt: Long? = null
) {
    val displayPlace: String get() = placeName.ifBlank { "Saved location" }
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY createdAt, id")
    fun observeAll(): Flow<List<Reminder>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reminder: Reminder)

    @Query("UPDATE reminders SET completed = :completed, nextActivationAt = :nextActivationAt, notifiedAt = NULL WHERE id = :id")
    suspend fun setCompleted(id: String, completed: Boolean, nextActivationAt: Long? = null): Int

    @Query("UPDATE reminders SET completed = 0, nextActivationAt = NULL, notifiedAt = NULL WHERE completed = 1 AND repeatDays > 0 AND nextActivationAt <= :now")
    suspend fun reactivateDue(now: Long): Int

    @Query("UPDATE reminders SET notifiedAt = :now WHERE id = :id AND completed = 0 AND notifiedAt IS NULL")
    suspend fun claimNotification(id: String, now: Long): Int

    @Query("UPDATE reminders SET notifiedAt = NULL WHERE id = :id AND notifiedAt = :claimTime")
    suspend fun releaseNotification(id: String, claimTime: Long)

    @Query("UPDATE reminders SET completed = 1, nextActivationAt = :next, notifiedAt = NULL WHERE id = :id AND completed = 0")
    suspend fun completeFromNotification(id: String, next: Long?): Int

    // Guard the delete in SQL too, so active reminders cannot be removed accidentally.
    @Query("DELETE FROM reminders WHERE id = :id AND completed = 1")
    suspend fun deleteCompleted(id: String): Int

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun find(id: String): Reminder?
}

@Database(entities = [Reminder::class], version = 5, exportSchema = true)
abstract class ReminderDatabase : RoomDatabase() {
    abstract fun reminders(): ReminderDao

    companion object {
        // Keep existing coordinates and reminders when adding user-friendly location names.
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN placeName TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN repeatDay INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE reminders ADD COLUMN nextActivationAt INTEGER DEFAULT NULL")
            }
        }

        // Preserve the single weekday selected in the previous version.
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN repeatDays INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE reminders SET repeatDays = (1 << (repeatDay - 1)) WHERE repeatDay BETWEEN 1 AND 7")
            }
        }

        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN notifiedAt INTEGER DEFAULT NULL")
            }
        }

        @Volatile private var instance: ReminderDatabase? = null

        fun get(context: Context): ReminderDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ReminderDatabase::class.java, "reminders.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build().also { instance = it }
        }
    }
}
