package edu.scau.schedule.model

import org.json.JSONArray
import org.json.JSONObject

data class GradeItem(
    val courseName: String,
    val termName: String,     // 如 2025-2026 第1学期
    val credit: Double,       // 学分
    val scoreText: String,    // 原始成绩（如 92 / 良好 / 通过）
    val gpa: Double?,         // 绩点（若教务未返回则为 null）
    val courseType: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("courseName", courseName)
        put("termName", termName)
        put("credit", credit)
        put("scoreText", scoreText)
        put("gpa", gpa ?: JSONObject.NULL)
        put("courseType", courseType)
    }

    companion object {
        fun fromJson(obj: JSONObject): GradeItem = GradeItem(
            courseName = obj.optString("courseName", "未命名课程"),
            termName = obj.optString("termName", "未知学期"),
            credit = obj.optDouble("credit", 0.0),
            scoreText = obj.optString("scoreText", "-"),
            gpa = if (obj.isNull("gpa")) null else obj.optDouble("gpa"),
            courseType = obj.optString("courseType", "")
        )
    }
}

data class GradeData(
    val updatedAt: Long = System.currentTimeMillis(),
    val items: List<GradeItem> = emptyList()
) {
    fun weightedGpa(filtered: List<GradeItem> = items): Double? {
        var totalWeighted = 0.0
        var totalCredits = 0.0
        for (item in filtered) {
            val g = item.gpa ?: continue
            if (item.credit > 0.0) {
                totalWeighted += g * item.credit
                totalCredits += item.credit
            }
        }
        return if (totalCredits > 0.0) totalWeighted / totalCredits else null
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("updatedAt", updatedAt)
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        put("items", arr)
    }

    companion object {
        fun fromJson(obj: JSONObject): GradeData {
            val arr = obj.optJSONArray("items")
            val list = mutableListOf<GradeItem>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    list.add(GradeItem.fromJson(item))
                }
            }
            return GradeData(
                updatedAt = obj.optLong("updatedAt", 0L),
                items = list
            )
        }
    }
}
