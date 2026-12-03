package edu.scau.schedule.model

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

data class Course(
    val name: String,
    val teacher: String,
    val room: String,
    val dayOfWeek: Int,       // 1 = 周一 .. 7 = 周日
    val startSection: Int,    // 1..15
    val endSection: Int,      // 1..15
    val weeks: List<Int>,     // 上课周次列表
    val weeksText: String,    // 原始周次描述
    val colorIndex: Int = stableColorIndex(name)
) {
    fun isInWeek(week: Int): Boolean = weeks.isEmpty() || weeks.contains(week)

    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("teacher", teacher)
        put("room", room)
        put("dayOfWeek", dayOfWeek)
        put("startSection", startSection)
        put("endSection", endSection)
        put("weeks", JSONArray(weeks))
        put("weeksText", weeksText)
        put("colorIndex", colorIndex)
    }

    companion object {
        fun stableColorIndex(name: String): Int = abs(name.hashCode()) % 10

        fun fromJson(obj: JSONObject): Course {
            val weeksArr = obj.optJSONArray("weeks")
            val weeksList = mutableListOf<Int>()
            if (weeksArr != null) {
                for (i in 0 until weeksArr.length()) {
                    val w = weeksArr.optInt(i, -1)
                    if (w > 0) weeksList.add(w)
                }
            }
            val name = obj.optString("name", "未命名课程")
            return Course(
                name = name,
                teacher = obj.optString("teacher", ""),
                room = obj.optString("room", ""),
                dayOfWeek = obj.optInt("dayOfWeek", 1).coerceIn(1, 7),
                startSection = obj.optInt("startSection", 1).coerceIn(1, 15),
                endSection = obj.optInt("endSection", 1).coerceIn(1, 15),
                weeks = weeksList,
                weeksText = obj.optString("weeksText", ""),
                colorIndex = obj.optInt("colorIndex", stableColorIndex(name))
            )
        }
    }
}

data class ScheduleData(
    val termName: String,
    val totalWeeks: Int = 20,
    val semesterStartDate: String, // yyyy-MM-dd (第1周周一)
    val updatedAt: Long = System.currentTimeMillis(),
    val isSample: Boolean = false,
    val courses: List<Course> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("termName", termName)
        put("totalWeeks", totalWeeks)
        put("semesterStartDate", semesterStartDate)
        put("updatedAt", updatedAt)
        put("isSample", isSample)
        val arr = JSONArray()
        courses.forEach { arr.put(it.toJson()) }
        put("courses", arr)
    }

    companion object {
        fun fromJson(obj: JSONObject): ScheduleData {
            val arr = obj.optJSONArray("courses")
            val list = mutableListOf<Course>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    list.add(Course.fromJson(item))
                }
            }
            return ScheduleData(
                termName = obj.optString("termName", "华南农业大学"),
                totalWeeks = obj.optInt("totalWeeks", 20).coerceIn(1, 30),
                semesterStartDate = obj.optString("semesterStartDate", ""),
                updatedAt = obj.optLong("updatedAt", 0L),
                isSample = obj.optBoolean("isSample", false),
                courses = list
            )
        }
    }
}
