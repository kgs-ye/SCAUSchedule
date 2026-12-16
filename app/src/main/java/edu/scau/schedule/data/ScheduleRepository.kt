package edu.scau.schedule.data

import android.content.Context
import edu.scau.schedule.model.Course
import edu.scau.schedule.model.GradeData
import edu.scau.schedule.model.GradeItem
import edu.scau.schedule.model.ScheduleData
import edu.scau.schedule.ui.CoursePalette
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * 离线课表、配色与成绩持久化（SharedPreferences JSON，毫秒级读取，断网秒开）
 */
class ScheduleRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): ScheduleData {
        val raw = prefs.getString(KEY_SCHEDULE_JSON, null)
        if (!raw.isNullOrBlank()) {
            try {
                return ScheduleData.fromJson(JSONObject(raw))
            } catch (_: Exception) {
            }
        }
        return buildSampleSchedule()
    }

    fun save(data: ScheduleData) {
        val customColors = loadCustomColors()
        val coloredCourses = assignAntiCollisionColors(data.courses, customColors)
        val finalData = data.copy(courses = coloredCourses)
        prefs.edit().putString(KEY_SCHEDULE_JSON, finalData.toJson().toString()).apply()
        notifyWidgetRefresh()
    }

    fun updateSemesterStartDate(startDate: String) {
        val current = load()
        save(current.copy(semesterStartDate = startDate))
    }

    fun addOrUpdateCourse(index: Int?, course: Course): ScheduleData {
        val current = load()
        val list = current.courses.toMutableList()
        if (index != null && index in list.indices) {
            list[index] = course
        } else {
            list.add(course)
        }
        val updated = current.copy(
            courses = list.sortedWith(compareBy({ it.dayOfWeek }, { it.startSection }, { it.name })),
            isSample = false,
            updatedAt = System.currentTimeMillis()
        )
        save(updated)
        return load()
    }

    fun deleteCourse(index: Int): ScheduleData {
        val current = load()
        val list = current.courses.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
        }
        val updated = current.copy(
            courses = list,
            updatedAt = System.currentTimeMillis()
        )
        save(updated)
        return load()
    }

    fun setCourseColor(courseName: String, colorIndex: Int): ScheduleData {
        val map = loadCustomColors().toMutableMap()
        map[courseName] = Math.floorMod(colorIndex, CoursePalette.schemes.size)
        saveCustomColors(map)
        val current = load()
        save(current)
        return load()
    }

    fun loadCustomColors(): Map<String, Int> {
        val raw = prefs.getString(KEY_CUSTOM_COLORS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optInt(k, 0)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveCustomColors(map: Map<String, Int>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_CUSTOM_COLORS, obj.toString()).apply()
    }

    fun resetToSample(): ScheduleData {
        val sample = buildSampleSchedule()
        save(sample)
        return load()
    }

    fun loadGrades(): GradeData {
        val raw = prefs.getString(KEY_GRADES_JSON, null)
        if (!raw.isNullOrBlank()) {
            try {
                return GradeData.fromJson(JSONObject(raw))
            } catch (_: Exception) {
            }
        }
        return GradeData()
    }

    fun saveGrades(items: List<GradeItem>) {
        val data = GradeData(updatedAt = System.currentTimeMillis(), items = items)
        prefs.edit().putString(KEY_GRADES_JSON, data.toJson().toString()).apply()
    }

    private fun notifyWidgetRefresh() {
        try {
            edu.scau.schedule.widget.TodayScheduleWidget.requestUpdate(context)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val PREFS_NAME = "scau_schedule_store"
        private const val KEY_SCHEDULE_JSON = "schedule_data_v1"
        private const val KEY_CUSTOM_COLORS = "course_custom_colors_v1"
        private const val KEY_GRADES_JSON = "grades_data_v1"

        private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)

        /**
         * 防撞色分配：优先保留用户手动指定的颜色；其余课程按出现顺序轮流取未用过的颜色，
         * 保证 10 门课以内零重色，且同一门课跨天/跨周始终同色。
         */
        fun assignAntiCollisionColors(
            courses: List<Course>,
            customColors: Map<String, Int> = emptyMap()
        ): List<Course> {
            val paletteSize = CoursePalette.schemes.size
            val assigned = mutableMapOf<String, Int>()
            val usedColors = mutableSetOf<Int>()

            // 先锁定用户自定义配色
            for (c in courses) {
                val custom = customColors[c.name]
                if (custom != null) {
                    val norm = Math.floorMod(custom, paletteSize)
                    assigned[c.name] = norm
                    usedColors.add(norm)
                }
            }

            var cursor = 0
            for (c in courses) {
                if (assigned.containsKey(c.name)) continue
                var picked = -1
                for (step in 0 until paletteSize) {
                    val candidate = (cursor + step) % paletteSize
                    if (!usedColors.contains(candidate)) {
                        picked = candidate
                        break
                    }
                }
                if (picked == -1) {
                    picked = cursor % paletteSize
                }
                assigned[c.name] = picked
                usedColors.add(picked)
                cursor = (picked + 1) % paletteSize
            }

            return courses.map { c ->
                c.copy(colorIndex = assigned[c.name] ?: c.colorIndex)
            }
        }

        // 教务处校历 https://jwc.scau.edu.cn/2026/0427/c6957a433190/page.htm
        fun startForImport(term: String, previous: String, today: String = formatDate(Calendar.getInstance())): String {
            val fall = "2026-08-31"
            val spring = "2027-02-22"
            val fallback = previous.ifBlank { defaultSemesterStartMonday() }
            if (term.isBlank() || term == "华南农业大学") {
                return when (today) {
                    in fall.."2027-01-17" -> fall
                    in spring.."2027-07-11" -> spring
                    else -> fallback
                }
            }
            if (!Regex("""2026\s*[-—~至]\s*2027""").containsMatchIn(term)) return fallback
            return when {
                Regex("""[一1]\s*学期""").containsMatchIn(term) -> fall
                Regex("""[二2]\s*学期""").containsMatchIn(term) -> spring
                else -> fallback
            }
        }

        fun defaultSemesterStartMonday(): String {
            // 默认将当前所在周设为第1周的周一，或按当前日期推算本学期大概起始周一
            val cal = Calendar.getInstance(Locale.CHINA)
            cal.firstDayOfWeek = Calendar.MONDAY
            val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
            val diffToMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
            cal.add(Calendar.DAY_OF_MONTH, diffToMonday)
            return dateFormat.format(cal.time)
        }

        fun computeCurrentWeek(semesterStartDate: String, totalWeeks: Int): Int {
            val startCal = parseDate(semesterStartDate) ?: return 1
            val todayCal = Calendar.getInstance(Locale.CHINA).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffMillis = todayCal.timeInMillis - startCal.timeInMillis
            val diffDays = (diffMillis / (24L * 60 * 60 * 1000)).toInt()
            val week = if (diffDays < 0) 1 else (diffDays / 7) + 1
            return week.coerceIn(1, totalWeeks)
        }

        fun computeWeekDates(semesterStartDate: String, week: Int): List<Calendar> {
            val base = parseDate(semesterStartDate) ?: Calendar.getInstance(Locale.CHINA).apply {
                firstDayOfWeek = Calendar.MONDAY
                val dow = get(Calendar.DAY_OF_WEEK)
                val diff = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
                add(Calendar.DAY_OF_MONTH, diff)
            }
            base.add(Calendar.DAY_OF_MONTH, (week - 1) * 7)
            return (0 until 7).map { offset ->
                (base.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
            }
        }

        fun parseDate(dateStr: String): Calendar? {
            if (dateStr.isBlank()) return null
            return try {
                val d = dateFormat.parse(dateStr) ?: return null
                Calendar.getInstance(Locale.CHINA).apply {
                    time = d
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            } catch (_: Exception) {
                null
            }
        }

        fun formatDate(cal: Calendar): String = dateFormat.format(cal.time)

        fun buildSampleSchedule(): ScheduleData {
            val fullWeeks = (1..16).toList()
            val oddWeeks = (1..15 step 2).toList()
            return ScheduleData(
                termName = "示例课表（SCAU）",
                totalWeeks = 20,
                semesterStartDate = defaultSemesterStartMonday(),
                isSample = true,
                courses = listOf(
                    Course("高等数学(上)", "陈老师", "教三 201", 1, 1, 2, fullWeeks, "1-16周"),
                    Course("C++程序设计", "林老师", "院楼 305", 1, 3, 4, fullWeeks, "1-16周"),
                    Course("大学英语", "王老师", "教四 402", 2, 3, 4, fullWeeks, "1-16周"),
                    Course("数据结构与算法", "李老师", "信息楼 208", 2, 8, 9, fullWeeks, "1-16周"),
                    Course("线性代数", "周老师", "教三 105", 3, 1, 2, fullWeeks, "1-16周"),
                    Course("离散数学", "张老师", "教五 301", 3, 8, 9, oddWeeks, "1-15周(单)"),
                    Course("计算机组成原理", "吴老师", "信息楼 401", 4, 3, 4, fullWeeks, "1-16周"),
                    Course("体育（羽毛球）", "黄老师", "东区体育馆", 4, 10, 11, fullWeeks, "1-16周"),
                    Course("软件工程导论", "刘老师", "教四 210", 5, 1, 2, fullWeeks, "1-16周"),
                    Course("创新创业通识课", "郑老师", "红满堂", 5, 13, 14, (1..12).toList(), "1-12周")
                )
            )
        }
    }
}
