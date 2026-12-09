package com.griffith.gminder.reminders

import java.util.Calendar
import java.util.TimeZone

object WeeklySchedule {
    private val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    fun dayName(day: Int): String = days[day - 1]

    fun maskOf(vararg selected: Int): Int {
        require(selected.all { it in 1..7 })
        return selected.fold(0) { mask, day -> mask or (1 shl (day - 1)) }
    }
    fun selectedDays(mask: Int): List<Int> = (1..7).filter { mask and maskOf(it) != 0 }
    fun describe(mask: Int): String = selectedDays(mask).joinToString(", ") { dayName(it) }

    // Pick the next selected day at local midnight, rather than adding fixed 24-hour periods.
    fun nextActivation(mask: Int, now: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        require(mask in 1..127)
        val calendar = Calendar.getInstance(zone).apply { timeInMillis = now }
        val today = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
        val daysAhead = (1..7).first { offset -> mask and maskOf((today - 1 + offset) % 7 + 1) != 0 }
        calendar.add(Calendar.DAY_OF_MONTH, daysAhead)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
