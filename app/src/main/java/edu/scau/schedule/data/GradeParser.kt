package edu.scau.schedule.data

import edu.scau.schedule.model.GradeItem
import org.json.JSONArray
import org.json.JSONObject

object GradeParser {
    fun parseExtractedPayload(rawJson: String): List<GradeItem> {
        val root = JSONObject(rawJson)
        val ok = root.optBoolean("ok", false)
        if (!ok) {
            throw IllegalArgumentException(root.optString("error", "未在当前页面检测到成绩数据"))
        }
        val arr = root.optJSONArray("items") ?: JSONArray()
        val out = mutableListOf<GradeItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("courseName", "").trim()
            if (name.isEmpty()) continue
            val term = obj.optString("termName", "").trim().ifBlank { "未知学期" }
            val credit = obj.optString("credit", "0").trim().toDoubleOrNull() ?: 0.0
            val scoreText = obj.optString("scoreText", "-").trim().ifBlank { "-" }
            val gpaStr = obj.optString("gpa", "").trim()
            val gpa = gpaStr.toDoubleOrNull()
            val type = obj.optString("courseType", "").trim()
            out.add(GradeItem(name, term, credit, scoreText, gpa, type))
        }
        if (out.isEmpty()) {
            throw IllegalArgumentException("页面已识别，但未解析出成绩记录（请确认该学期已有成绩）")
        }
        return out
    }
}
