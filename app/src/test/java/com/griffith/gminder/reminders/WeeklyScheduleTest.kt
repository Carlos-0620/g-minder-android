package com.griffith.gminder.reminders

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class WeeklyScheduleTest {
    private val zone = TimeZone.getTimeZone("Europe/Dublin")
    private fun date(month: Int, day: Int, hour: Int = 0) = Calendar.getInstance(zone).apply {
        clear(); set(2026, month - 1, day, hour, 0)
    }.timeInMillis

    @Test fun nextChosenWeekdayStartsAtMidnight() {
        assertEquals(date(12, 11), WeeklySchedule.nextActivation(WeeklySchedule.maskOf(5), date(12, 9, 15), zone))
    }
    @Test fun completingOnChosenDaySchedulesFollowingWeek() {
        assertEquals(date(12, 16), WeeklySchedule.nextActivation(WeeklySchedule.maskOf(3), date(12, 9), zone))
    }
    @Test fun sundayCanScheduleNextMonday() {
        assertEquals(date(12, 14), WeeklySchedule.nextActivation(WeeklySchedule.maskOf(1), date(12, 13, 23), zone))
    }
    @Test fun calendarKeepsLocalMidnightAcrossDaylightSavingChange() {
        assertEquals(date(3, 30), WeeklySchedule.nextActivation(WeeklySchedule.maskOf(1), date(3, 28, 12), zone))
    }
    @Test fun severalWeekdaysChooseTheNearestUpcomingDay() {
        val days = WeeklySchedule.maskOf(1, 3, 5)
        assertEquals(date(12, 11), WeeklySchedule.nextActivation(days, date(12, 9, 15), zone))
        assertEquals(date(12, 14), WeeklySchedule.nextActivation(days, date(12, 11, 12), zone))
    }
    @Test fun everyDaySchedulesTomorrow() {
        assertEquals(date(12, 10), WeeklySchedule.nextActivation(127, date(12, 9, 15), zone))
    }
}
