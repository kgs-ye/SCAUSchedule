package edu.scau.schedule.model

data class SectionTime(
    val section: Int,
    val startText: String,
    val endText: String
) {
    val startMinutes: Int = toMinutes(startText)
    val endMinutes: Int = toMinutes(endText)

    companion object {
        fun toMinutes(hhmm: String): Int {
            val parts = hhmm.split(":")
            if (parts.size != 2) return 0
            return (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
        }
    }
}

/**
 * 华南农业大学（SCAU）本科作息时间表（1-15 节）
 */
object ScauTimeTable {
    val sections: List<SectionTime> = listOf(
        SectionTime(1, "08:00", "08:40"),
        SectionTime(2, "08:45", "09:25"),
        SectionTime(3, "09:55", "10:35"),
        SectionTime(4, "10:40", "11:20"),
        SectionTime(5, "11:25", "12:05"),
        SectionTime(6, "12:40", "13:20"),
        SectionTime(7, "13:25", "14:05"),
        SectionTime(8, "14:30", "15:10"),
        SectionTime(9, "15:15", "15:55"),
        SectionTime(10, "16:25", "17:05"),
        SectionTime(11, "17:10", "17:50"),
        SectionTime(12, "17:55", "18:35"),
        SectionTime(13, "19:30", "20:10"),
        SectionTime(14, "20:15", "20:55"),
        SectionTime(15, "21:00", "21:40")
    )

    val dayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun getSection(index: Int): SectionTime =
        sections[(index - 1).coerceIn(0, sections.lastIndex)]

    fun formatRange(startSection: Int, endSection: Int): String {
        val s = getSection(startSection)
        val e = getSection(endSection)
        return "${s.startText} - ${e.endText}"
    }

    /**
     * 计算当前时间在课表网格中的行位置（0f..visibleSections），超出范围返回 null
     */
    fun computeCurrentRowPosition(nowMinutes: Int, visibleSections: Int): Float? {
        val count = visibleSections.coerceIn(1, sections.size)
        val firstStart = sections.first().startMinutes
        val lastEnd = sections[count - 1].endMinutes
        if (nowMinutes < firstStart || nowMinutes > lastEnd) return null

        for (i in 0 until count) {
            val sec = sections[i]
            if (nowMinutes <= sec.endMinutes) {
                if (nowMinutes >= sec.startMinutes) {
                    val ratio = (nowMinutes - sec.startMinutes).toFloat() /
                        (sec.endMinutes - sec.startMinutes).coerceAtLeast(1)
                    return i + ratio
                } else {
                    // 处于课间休息，放在上一节与本节交界处
                    return i.toFloat()
                }
            }
        }
        return count.toFloat()
    }

    /**
     * 生成顶部简洁状态提示（正在上哪节课 / 下一节课）
     */
    fun buildTodayStatus(
        courses: List<Course>,
        currentWeek: Int,
        todayDayOfWeek: Int,
        nowMinutes: Int
    ): String {
        val todayCourses = courses
            .filter { it.dayOfWeek == todayDayOfWeek && it.isInWeek(currentWeek) }
            .sortedBy { it.startSection }

        if (todayCourses.isEmpty()) return "今天没有课"

        for (c in todayCourses) {
            val startMin = getSection(c.startSection).startMinutes
            val endMin = getSection(c.endSection).endMinutes
            if (nowMinutes in startMin until endMin) {
                val roomPart = if (c.room.isNotBlank()) " · ${c.room}" else ""
                return "正在上：${c.name}$roomPart"
            }
            if (nowMinutes < startMin) {
                val startTime = getSection(c.startSection).startText
                val roomPart = if (c.room.isNotBlank()) " @${c.room}" else ""
                return "下节 $startTime · ${c.name}$roomPart"
            }
        }
        return "今日课程已全部结束"
    }
}
