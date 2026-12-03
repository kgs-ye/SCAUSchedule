package edu.scau.schedule.data

import edu.scau.schedule.model.Course
import org.json.JSONArray
import org.json.JSONObject

data class ParseResult(
    val termName: String,
    val courses: List<Course>,
    val source: String
)

/**
 * 华南农业大学教务课表解析器（兼容正方 V9.0 JSON 接口 + 正方/强智 DOM 抓取结果）
 */
object ScheduleParser {

    fun parseExtractedPayload(rawJson: String): ParseResult {
        val root = JSONObject(rawJson)
        val ok = root.optBoolean("ok", false)
        if (!ok) {
            val msg = root.optString("error", "未在当前页面检测到课表数据")
            throw IllegalArgumentException(msg)
        }

        val source = root.optString("source", "unknown")
        val termName = root.optString("termName", "").ifBlank { "华南农业大学" }
        val rawCourses = root.optJSONArray("courses") ?: JSONArray()

        val parsed = mutableListOf<Course>()
        for (i in 0 until rawCourses.length()) {
            val obj = rawCourses.optJSONObject(i) ?: continue
            val name = cleanText(obj.optString("name", ""))
            if (name.isBlank()) continue

            val teacher = cleanText(obj.optString("teacher", ""))
            val room = cleanText(obj.optString("room", ""))
            val day = parseDayOfWeek(obj.optString("day", obj.optInt("dayOfWeek", 0).toString()))
            if (day !in 1..7) continue

            val sectionPair = if (obj.has("startSection") && obj.has("endSection")) {
                val s = obj.optInt("startSection", 0)
                val e = obj.optInt("endSection", s)
                if (s > 0) Pair(s, e.coerceAtLeast(s)) else parseSections(obj.optString("sections", ""))
            } else {
                parseSections(obj.optString("sections", ""))
            } ?: continue

            val weeksText = cleanText(obj.optString("weeksText", ""))
            val weeks = parseWeeks(weeksText)

            parsed.add(
                Course(
                    name = name,
                    teacher = teacher,
                    room = room,
                    dayOfWeek = day,
                    startSection = sectionPair.first.coerceIn(1, 15),
                    endSection = sectionPair.second.coerceIn(1, 15),
                    weeks = weeks,
                    weeksText = weeksText.ifBlank { formatWeeksFallback(weeks) }
                )
            )
        }

        val merged = deduplicateAndMerge(parsed)
        if (merged.isEmpty()) {
            throw IllegalArgumentException("页面已识别，但未解析出有效课程（请确认已选择正确学期并显示了课表）")
        }
        return ParseResult(termName = termName, courses = merged, source = source)
    }

    /**
     * 解析常见教务周次字符串，如：
     * "1-16周"、"1-15周(单)"、"2-16周(双)"、"1-4周,6-10周(单),12周"、"第5周"
     */
    fun parseWeeks(raw: String): List<Int> {
        if (raw.isBlank()) return emptyList()
        val normalized = raw
            .replace("（", "(")
            .replace("）", ")")
            .replace("，", ",")
            .replace("、", ",")
            .replace(";", ",")
            .replace("；", ",")
            .replace("~", "-")
            .replace("至", "-")
            .replace("到", "-")

        val result = sortedSetOf<Int>()
        val parts = normalized.split(",")
        val rangeRegex = Regex("""(\d+)\s*-\s*(\d+)""")
        val singleRegex = Regex("""\d+""")

        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val oddOnly = trimmed.contains("单")
            val evenOnly = trimmed.contains("双")

            val rangeMatch = rangeRegex.find(trimmed)
            if (rangeMatch != null) {
                val start = rangeMatch.groupValues[1].toIntOrNull() ?: continue
                val end = rangeMatch.groupValues[2].toIntOrNull() ?: continue
                val low = minOf(start, end).coerceAtLeast(1)
                val high = maxOf(start, end).coerceAtMost(30)
                for (w in low..high) {
                    if (oddOnly && w % 2 == 0) continue
                    if (evenOnly && w % 2 != 0) continue
                    result.add(w)
                }
            } else {
                for (m in singleRegex.findAll(trimmed)) {
                    val w = m.value.toIntOrNull() ?: continue
                    if (w in 1..30) result.add(w)
                }
            }
        }
        return result.toList()
    }

    /**
     * 解析节次，如 "1-2"、"3-4节"、"01-02"、"5"
     */
    fun parseSections(raw: String): Pair<Int, Int>? {
        val cleaned = raw.replace("~", "-").replace("至", "-")
        val range = Regex("""(\d+)\s*-\s*(\d+)""").find(cleaned)
        if (range != null) {
            val a = range.groupValues[1].toIntOrNull() ?: return null
            val b = range.groupValues[2].toIntOrNull() ?: return null
            return Pair(minOf(a, b), maxOf(a, b))
        }
        val nums = Regex("""\d+""").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
        if (nums.isEmpty()) return null
        return Pair(nums.min(), nums.max())
    }

    fun parseDayOfWeek(raw: String): Int {
        val s = raw.trim()
        s.toIntOrNull()?.let { if (it in 1..7) return it }
        return when {
            s.contains("一") || s.equals("Mon", true) -> 1
            s.contains("二") || s.equals("Tue", true) -> 2
            s.contains("三") || s.equals("Wed", true) -> 3
            s.contains("四") || s.equals("Thu", true) -> 4
            s.contains("五") || s.equals("Fri", true) -> 5
            s.contains("六") || s.equals("Sat", true) -> 6
            s.contains("日") || s.contains("天") || s.equals("Sun", true) -> 7
            else -> 0
        }
    }

    private fun deduplicateAndMerge(courses: List<Course>): List<Course> {
        // 先按同课程同天同教室同教师同周次分组，合并紧邻节次
        val grouped = courses.groupBy {
            listOf(it.name, it.teacher, it.room, it.dayOfWeek, it.weeks.joinToString(","))
        }
        val out = mutableListOf<Course>()
        for ((_, list) in grouped) {
            val sorted = list.sortedBy { it.startSection }
            var current = sorted.first()
            for (i in 1 until sorted.size) {
                val next = sorted[i]
                if (next.startSection <= current.endSection + 1) {
                    current = current.copy(endSection = maxOf(current.endSection, next.endSection))
                } else {
                    out.add(current)
                    current = next
                }
            }
            out.add(current)
        }
        return out.sortedWith(compareBy({ it.dayOfWeek }, { it.startSection }, { it.name }))
    }

    private fun cleanText(s: String): String =
        s.replace("\u00A0", " ").replace(Regex("\\s+"), " ").trim()

    private fun formatWeeksFallback(weeks: List<Int>): String {
        if (weeks.isEmpty()) return "全周"
        return if (weeks.size == 1) "第${weeks.first()}周"
        else "${weeks.first()}-${weeks.last()}周"
    }
}
