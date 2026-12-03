package edu.scau.schedule

import edu.scau.schedule.data.GradeParser
import edu.scau.schedule.data.ScheduleParser
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.Course
import edu.scau.schedule.model.GradeData
import edu.scau.schedule.model.ScauTimeTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleParserTest {

    @Test
    fun testParseWeeksVariants() {
        assertEquals((1..16).toList(), ScheduleParser.parseWeeks("1-16周"))
        assertEquals(listOf(1, 3, 5, 7, 9), ScheduleParser.parseWeeks("1-9周(单)"))
        assertEquals(listOf(2, 4, 6, 8), ScheduleParser.parseWeeks("2-8周（双）"))
        assertEquals(listOf(1, 2, 3, 6, 8, 10, 12), ScheduleParser.parseWeeks("1-3周,6-10周(双),第12周"))
    }

    @Test
    fun testParseSectionsAndDay() {
        assertEquals(Pair(1, 2), ScheduleParser.parseSections("1-2"))
        assertEquals(Pair(8, 10), ScheduleParser.parseSections("8-10节"))
        assertEquals(3, ScheduleParser.parseDayOfWeek("星期三"))
        assertEquals(7, ScheduleParser.parseDayOfWeek("7"))
    }

    @Test
    fun testParseZhengfangPayloadAndMerge() {
        val payload = """
            {
              "ok": true,
              "source": "zf_api",
              "termName": "2026-2027学年 第1学期",
              "courses": [
                {
                  "name": "数据结构",
                  "teacher": "李老师",
                  "room": "教三 201",
                  "day": "2",
                  "sections": "3-4",
                  "weeksText": "1-16周"
                },
                {
                  "name": "数据结构",
                  "teacher": "李老师",
                  "room": "教三 201",
                  "day": "2",
                  "sections": "5-5",
                  "weeksText": "1-16周"
                }
              ]
            }
        """.trimIndent()

        val result = ScheduleParser.parseExtractedPayload(payload)
        assertEquals("2026-2027学年 第1学期", result.termName)
        assertEquals(1, result.courses.size)
        assertEquals(3, result.courses.first().startSection)
        assertEquals(5, result.courses.first().endSection)
    }

    @Test
    fun testTimeLinePosition() {
        val pos = ScauTimeTable.computeCurrentRowPosition(8 * 60 + 20, 12)
        assertNotNull(pos)
        assertTrue(pos!! > 0.4f && pos < 0.6f)
    }

    @Test
    fun testAntiCollisionColors() {
        val courses = (1..10).map { i ->
            Course("课程$i", "", "", 1, 1, 2, listOf(1), "1周")
        }
        val assigned = ScheduleRepository.assignAntiCollisionColors(courses, mapOf("课程1" to 7))
        assertEquals(7, assigned.first().colorIndex)
        assertEquals(10, assigned.map { it.colorIndex }.toSet().size)
    }

    @Test
    fun testGradeParserAndWeightedGpa() {
        val raw = """
            {
              "ok": true,
              "items": [
                {"courseName":"高等数学","termName":"2025-2026 第1学期","credit":"4.0","scoreText":"92","gpa":"4.2","courseType":"必修"},
                {"courseName":"大学英语","termName":"2025-2026 第1学期","credit":"2.0","scoreText":"85","gpa":"3.5","courseType":"必修"}
              ]
            }
        """.trimIndent()
        val items = GradeParser.parseExtractedPayload(raw)
        assertEquals(2, items.size)
        val gpa = GradeData(items = items).weightedGpa()
        assertNotNull(gpa)
        assertEquals((4.0 * 4.2 + 2.0 * 3.5) / 6.0, gpa!!, 0.001)
    }
}
