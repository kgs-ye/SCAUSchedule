package edu.scau.schedule

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.Course
import edu.scau.schedule.model.ScauTimeTable
import edu.scau.schedule.model.ScheduleData
import edu.scau.schedule.ui.CoursePalette
import edu.scau.schedule.ui.TimetableView
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var repository: ScheduleRepository
    private lateinit var scheduleData: ScheduleData

    private lateinit var tvWeekTitle: TextView
    private lateinit var tvSubtitle: TextView
    private lateinit var btnBackToday: TextView
    private lateinit var tvSampleBanner: TextView
    private lateinit var tvMonth: TextView
    private lateinit var dayHeadersContainer: LinearLayout
    private lateinit var timetableView: TimetableView
    private lateinit var scrollTimetable: ScrollView

    private var currentRealWeek = 1
    private var selectedWeek = 1
    private val expandedWeeks = mutableSetOf<Int>()

    private val tickHandler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            updateTodaySubtitle()
            timetableView.refreshTimeIndicator()
            tickHandler.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L)
        }
    }

    private val syncLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            reloadSchedule(jumpToCurrentWeek = true)
            Toast.makeText(this, "课表已更新并离线保存", Toast.LENGTH_SHORT).show()
        }
    }

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            reloadSchedule(jumpToCurrentWeek = false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = ScheduleRepository(this)

        tvWeekTitle = findViewById(R.id.tvWeekTitle)
        tvSubtitle = findViewById(R.id.tvSubtitle)
        btnBackToday = findViewById(R.id.btnBackToday)
        tvSampleBanner = findViewById(R.id.tvSampleBanner)
        tvMonth = findViewById(R.id.tvMonth)
        dayHeadersContainer = findViewById(R.id.dayHeadersContainer)
        timetableView = findViewById(R.id.timetableView)
        scrollTimetable = findViewById(R.id.scrollTimetable)

        findViewById<View>(R.id.btnWeekSelector).setOnClickListener { showWeekPicker() }
        btnBackToday.setOnClickListener {
            selectedWeek = currentRealWeek
            renderCurrentWeek()
        }
        findViewById<View>(R.id.btnPrevWeek).setOnClickListener { shiftWeek(-1) }
        findViewById<View>(R.id.btnNextWeek).setOnClickListener { shiftWeek(1) }
        findViewById<View>(R.id.btnSync).setOnClickListener {
            syncLauncher.launch(Intent(this, JwxtSyncActivity::class.java))
        }
        findViewById<View>(R.id.btnSettings).setOnClickListener {
            val intent = Intent(this, SettingsActivity::class.java).apply {
                putExtra(SettingsActivity.EXTRA_SELECTED_WEEK, selectedWeek)
            }
            settingsLauncher.launch(intent)
        }

        timetableView.setOnCourseClickListener { showCourseDetail(it) }
        setupHorizontalSwipe()

        savedInstanceState?.getIntArray("expandedWeeks")?.let { expandedWeeks.addAll(it.toList()) }
        selectedWeek = savedInstanceState?.getInt("selectedWeek") ?: 1
        reloadSchedule(jumpToCurrentWeek = savedInstanceState == null)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("selectedWeek", selectedWeek)
        outState.putIntArray("expandedWeeks", expandedWeeks.toIntArray())
    }

    override fun onResume() {
        super.onResume()
        tickHandler.removeCallbacks(tickRunnable)
        tickHandler.post(tickRunnable)
    }

    override fun onPause() {
        super.onPause()
        tickHandler.removeCallbacks(tickRunnable)
    }

    private fun reloadSchedule(jumpToCurrentWeek: Boolean) {
        scheduleData = repository.load()
        currentRealWeek = ScheduleRepository.computeCurrentWeek(
            scheduleData.semesterStartDate,
            scheduleData.totalWeeks
        )
        if (jumpToCurrentWeek) {
            selectedWeek = currentRealWeek
        } else {
            selectedWeek = selectedWeek.coerceIn(1, scheduleData.totalWeeks)
        }
        tvSampleBanner.visibility = if (scheduleData.isSample) View.VISIBLE else View.GONE
        renderCurrentWeek()
    }

    private fun shiftWeek(delta: Int) {
        val next = (selectedWeek + delta).coerceIn(1, scheduleData.totalWeeks)
        if (next != selectedWeek) {
            selectedWeek = next
            val shiftPx = (if (delta > 0) 24f else -24f) * resources.displayMetrics.density
            timetableView.animate().cancel()
            timetableView.alpha = 0.35f
            timetableView.translationX = shiftPx
            renderCurrentWeek()
            timetableView.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(160L)
                .start()
        }
    }

    private fun renderCurrentWeek() {
        val isCurrentWeek = (selectedWeek == currentRealWeek)
        tvWeekTitle.text = "第 $selectedWeek 周"
        btnBackToday.visibility = if (isCurrentWeek) View.GONE else View.VISIBLE
        updateTodaySubtitle()

        val dates = ScheduleRepository.computeWeekDates(scheduleData.semesterStartDate, selectedWeek)
        val monthNum = dates.first().get(Calendar.MONTH) + 1
        tvMonth.text = "${monthNum}月"

        val todayCal = Calendar.getInstance(Locale.CHINA)
        val todayYear = todayCal.get(Calendar.YEAR)
        val todayDayOfYear = todayCal.get(Calendar.DAY_OF_YEAR)
        val todayDow = getIsoDayOfWeek(todayCal)

        val weekCourses = scheduleData.courses.filter { it.isInWeek(selectedWeek) }
        val hasWeekend = weekCourses.any { it.dayOfWeek in 6..7 }
        val expanded = selectedWeek in expandedWeeks
        val dayCount = if (hasWeekend || expanded) 7 else 5
        findViewById<TextView>(R.id.btnWeekend).apply {
            visibility = if (hasWeekend) View.GONE else View.VISIBLE
            text = if (expanded) "收起周末" else "展开周末"
            setOnClickListener {
                if (expanded) expandedWeeks.remove(selectedWeek) else expandedWeeks.add(selectedWeek)
                renderCurrentWeek()
            }
        }
        dayHeadersContainer.removeAllViews()
        for (i in 0 until dayCount) {
            val d = dates[i]
            val isToday = d.get(Calendar.YEAR) == todayYear && d.get(Calendar.DAY_OF_YEAR) == todayDayOfYear

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                if (isToday) {
                    background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_today_header)
                }
            }
            val tvDayName = TextView(this).apply {
                text = ScauTimeTable.dayLabels[i]
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(
                    if (isToday) ContextCompat.getColor(this@MainActivity, R.color.brand_primary)
                    else ContextCompat.getColor(this@MainActivity, R.color.text_primary)
                )
                paint.isFakeBoldText = isToday
                gravity = Gravity.CENTER
            }
            val tvDate = TextView(this).apply {
                text = "${d.get(Calendar.DAY_OF_MONTH)}日"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTextColor(
                    if (isToday) ContextCompat.getColor(this@MainActivity, R.color.brand_primary)
                    else ContextCompat.getColor(this@MainActivity, R.color.text_muted)
                )
                gravity = Gravity.CENTER
            }
            col.addView(tvDayName)
            col.addView(tvDate)

            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                val m = (2 * resources.displayMetrics.density).toInt()
                setMargins(m, m * 2, m, m * 2)
            }
            dayHeadersContainer.addView(col, lp)
        }

        val maxSec = scheduleData.courses.maxOfOrNull { it.endSection } ?: 12
        timetableView.bind(
            weekCourses = weekCourses,
            dayCount = dayCount,
            maxSectionInSchedule = maxSec,
            todayDayOfWeek = todayDow,
            isCurrentWeek = isCurrentWeek
        )
    }

    private fun updateTodaySubtitle() {
        val cal = Calendar.getInstance(Locale.CHINA)
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val todayDow = getIsoDayOfWeek(cal)
        val status = ScauTimeTable.buildTodayStatus(
            courses = scheduleData.courses,
            currentWeek = currentRealWeek,
            todayDayOfWeek = todayDow,
            nowMinutes = nowMinutes
        )
        tvSubtitle.text = if (selectedWeek == currentRealWeek) {
            status
        } else {
            "${scheduleData.termName} · 当前为第 $currentRealWeek 周"
        }
    }

    private fun showWeekPicker() {
        val items = (1..scheduleData.totalWeeks).map { w ->
            if (w == currentRealWeek) "第 $w 周（本周）" else "第 $w 周"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("切换周次")
            .setSingleChoiceItems(items, selectedWeek - 1) { dialog, which ->
                selectedWeek = which + 1
                renderCurrentWeek()
                dialog.dismiss()
            }
            .show()
    }

    private fun showCourseDetail(course: Course) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_course_detail, null)
        val (_, _, accentHex) = CoursePalette.get(course.colorIndex)
        view.findViewById<View>(R.id.viewDetailAccent).setBackgroundColor(Color.parseColor(accentHex))
        view.findViewById<TextView>(R.id.tvDetailName).text = course.name
        val dayLabel = ScauTimeTable.dayLabels.getOrElse(course.dayOfWeek - 1) { "周${course.dayOfWeek}" }
        val secRange = if (course.startSection == course.endSection) {
            "第${course.startSection}节"
        } else {
            "第${course.startSection}-${course.endSection}节"
        }
        val clockRange = ScauTimeTable.formatRange(course.startSection, course.endSection)
        view.findViewById<TextView>(R.id.tvDetailTime).text = "$dayLabel $secRange · $clockRange"
        view.findViewById<TextView>(R.id.tvDetailRoom).text =
            course.room.ifBlank { "未注明教室" }
        view.findViewById<TextView>(R.id.tvDetailTeacher).text =
            course.teacher.ifBlank { "未注明教师" }
        view.findViewById<TextView>(R.id.tvDetailWeeks).text =
            course.weeksText.ifBlank { "全周" }

        view.findViewById<View>(R.id.btnEditCourse).setOnClickListener {
            dialog.dismiss()
            val index = scheduleData.courses.indexOfFirst { it === course }
            if (index >= 0) editCourse(repository, index, course) {
                reloadSchedule(jumpToCurrentWeek = false)
            }
        }
        dialog.setContentView(view)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }

    private fun showSettingsMenu() {
        val options = arrayOf(
            "校准当前周次（现在是第 $currentRealWeek 周）",
            "重新从教务系统同步课表",
            "恢复示例课表预览",
            "关于华农课表"
        )
        AlertDialog.Builder(this)
            .setTitle("课表设置")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showCalibrateCurrentWeekDialog()
                    1 -> syncLauncher.launch(Intent(this, JwxtSyncActivity::class.java))
                    2 -> {
                        repository.resetToSample()
                        reloadSchedule(jumpToCurrentWeek = true)
                        Toast.makeText(this, "已恢复示例课表", Toast.LENGTH_SHORT).show()
                    }
                    3 -> {
                        val count = scheduleData.courses.size
                        AlertDialog.Builder(this)
                            .setTitle("华农课表 v1.0")
                            .setMessage(
                                "简洁轻快的华南农业大学课表工具。\n\n" +
                                    "当前学期：${scheduleData.termName}\n" +
                                    "已缓存时段：$count 条\n" +
                                    "数据仅保存在本机，不上传任何账号或密码。"
                            )
                            .setPositiveButton("知道了", null)
                            .show()
                    }
                }
            }
            .show()
    }

    private fun showCalibrateCurrentWeekDialog() {
        val items = (1..scheduleData.totalWeeks).map { "今天所在周是第 $it 周" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("校准当前周次")
            .setSingleChoiceItems(items, currentRealWeek - 1) { dialog, which ->
                val targetCurrentWeek = which + 1
                // 反推第1周周一日期
                val cal = Calendar.getInstance(Locale.CHINA).apply {
                    firstDayOfWeek = Calendar.MONDAY
                    val dow = get(Calendar.DAY_OF_WEEK)
                    val diffToMonday = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
                    add(Calendar.DAY_OF_MONTH, diffToMonday)
                    add(Calendar.DAY_OF_MONTH, -(targetCurrentWeek - 1) * 7)
                }
                repository.updateSemesterStartDate(ScheduleRepository.formatDate(cal))
                reloadSchedule(jumpToCurrentWeek = true)
                Toast.makeText(this, "已将本周校准为第 $targetCurrentWeek 周", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .show()
    }

    private fun setupHorizontalSwipe() {
        val minSwipePx = 72f * resources.displayMetrics.density
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) > abs(dy) * 1.25f && abs(dx) > minSwipePx && abs(velocityX) > 160f) {
                    if (dx < 0) shiftWeek(1) else shiftWeek(-1)
                    return true
                }
                return false
            }
        })
        scrollTimetable.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            false
        }
    }

    private fun getIsoDayOfWeek(cal: Calendar): Int {
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }
}
