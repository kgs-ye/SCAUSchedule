package edu.scau.schedule

import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.Course
import edu.scau.schedule.model.ScauTimeTable
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeTest {
    @Test fun teachingWeek16() {
        val previous = "2026-12-14"
        for (term in listOf("2026-2027学年 第1学期", "华南农业大学")) {
            val start = ScheduleRepository.startForImport(term, previous, "2026-12-16")
            val days = ScheduleRepository.computeWeekDates(start, 16)
            assertEquals("2026-12-16", ScheduleRepository.formatDate(days[2]))
            assertEquals("2026-12-20", ScheduleRepository.formatDate(days.last()))
        }
        assertEquals("2027-02-22", ScheduleRepository.startForImport("2026-2027学年第二学期", previous))
        assertEquals(previous, ScheduleRepository.startForImport("2025-2026学年第一学期", previous))
    }

    @Test fun classEndsAtBell() {
        val courses = listOf(Course("高数", "", "", 1, 1, 2, listOf(16), "16"))
        fun status(minute: Int) = ScauTimeTable.buildTodayStatus(courses, 16, 1, minute)
        assertEquals("正在上：高数", status(8 * 60))
        assertEquals("正在上：高数", status(9 * 60 + 24))
        assertEquals("今日课程已全部结束", status(9 * 60 + 25))
    }
}
