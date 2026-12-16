package edu.scau.schedule

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import edu.scau.schedule.data.ScheduleParser
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.Course
import edu.scau.schedule.model.ScauTimeTable
import edu.scau.schedule.ui.CoursePalette
import edu.scau.schedule.ui.ScheduleImageExporter
import java.util.Calendar
import java.util.Locale

/**
 * 独立设置与工具页：收纳课表导出图片、手动增删改课程、课程配色、成绩查询、周次校准
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var repository: ScheduleRepository
    private lateinit var container: LinearLayout
    private var activeWeek: Int = 1

    private val syncLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            setResult(RESULT_OK)
            rebuildMenu()
            Toast.makeText(this, "课表已同步", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val EXTRA_SELECTED_WEEK = "selected_week"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        repository = ScheduleRepository(this)
        container = findViewById(R.id.settingsContainer)
        activeWeek = intent.getIntExtra(EXTRA_SELECTED_WEEK, 1)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        rebuildMenu()
    }

    private fun rebuildMenu() {
        container.removeAllViews()
        val data = repository.load()
        val realWeek = ScheduleRepository.computeCurrentWeek(data.semesterStartDate, data.totalWeeks)

        addSectionHeader("课表工具")
        addCardGroup(
            listOf(
                Triple("保存本周课表为图片", "将第 $activeWeek 周完整课表导出为高清 PNG 到相册") {
                    exportWeekImage()
                },
                Triple("课程管理（手动增删改）", "新增自定义课程、修改教室/时间或删除单节课程") {
                    showCourseManagerDialog()
                },
                Triple("课程配色管理", "防撞色自动分配，点击可手动更换每门课的颜色") {
                    showColorManagerDialog()
                }
            )
        )

        addSectionHeader("教务扩展")
        addCardGroup(
            listOf(
                Triple("成绩查询", "独立页面查看各学期成绩、已修学分与加权 GPA") {
                    startActivity(Intent(this, GradesActivity::class.java))
                },
                Triple("重新从教务系统同步课表", "登录校外 VPN 后进入教务系统") {
                    syncLauncher.launch(Intent(this, JwxtSyncActivity::class.java))
                }
            )
        )

        addSectionHeader("时间与数据")
        addCardGroup(
            listOf(
                Triple("校准当前周次", "当前设定：今天所在周为第 $realWeek 周") {
                    showCalibrateCurrentWeekDialog(realWeek, data.totalWeeks)
                },
                Triple("恢复示例课表预览", "重置为内置示例课表（用于查看排版效果）") {
                    repository.resetToSample()
                    setResult(RESULT_OK)
                    rebuildMenu()
                    Toast.makeText(this, "已恢复示例课表", Toast.LENGTH_SHORT).show()
                },
                Triple("关于华农课表", "${data.termName} · 已缓存 ${data.courses.size} 个时段") {
                    AlertDialog.Builder(this)
                        .setTitle("华农课表 v1.2.2")
                        .setMessage(
                            "简洁轻快的华南农业大学课表与成绩工具。\n\n" +
                                "· 支持桌面小组件（在手机桌面长按添加「华农课表」）\n" +
                                "· 支持高清课表长图导出、课程手动编辑与自定义配色\n" +
                                "· 数据仅存于本机，不上传任何账号密码"
                        )
                        .setPositiveButton("知道了", null)
                        .show()
                }
            )
        )
    }

    private fun exportWeekImage() {
        try {
            val data = repository.load()
            val msg = ScheduleImageExporter.exportWeekToGallery(this, data, activeWeek)
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "导出失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showCourseManagerDialog() {
        val data = repository.load()
        val items = mutableListOf("+ 新增一门课程")
        data.courses.forEach { c ->
            val day = ScauTimeTable.dayLabels.getOrElse(c.dayOfWeek - 1) { "周${c.dayOfWeek}" }
            items.add("${c.name}（$day 第${c.startSection}-${c.endSection}节）")
        }

        AlertDialog.Builder(this)
            .setTitle("课程管理（点击编辑或删除）")
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) {
                    editCourse(repository, null, null) { setResult(RESULT_OK); rebuildMenu() }
                } else {
                    val idx = which - 1
                    editCourse(repository, idx, data.courses[idx]) { setResult(RESULT_OK); rebuildMenu() }
                }
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showColorManagerDialog() {
        val data = repository.load()
        val uniqueCourses = data.courses.distinctBy { it.name }
        if (uniqueCourses.isEmpty()) {
            Toast.makeText(this, "当前没有课程可改色", Toast.LENGTH_SHORT).show()
            return
        }

        val names = uniqueCourses.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("选择要改色的课程")
            .setItems(names) { _, which ->
                showColorPickerForCourse(uniqueCourses[which])
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showColorPickerForCourse(course: Course) {
        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * density).toInt()
            setPadding(p, p, p, p)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("为「${course.name}」选色")
            .setView(root)
            .setNegativeButton("取消", null)
            .create()

        // 两行，每行 5 个色块
        for (rowIdx in 0..1) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val rowLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
            row.layoutParams = rowLp

            for (colIdx in 0..4) {
                val colorIdx = rowIdx * 5 + colIdx
                val (bgHex, _, accentHex) = CoursePalette.get(colorIdx)
                val isCurrent = Math.floorMod(course.colorIndex, CoursePalette.schemes.size) == colorIdx

                val swatch = TextView(this).apply {
                    text = if (isCurrent) "✓" else ""
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor(accentHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor(bgHex))
                        setStroke((2.5f * density).toInt(), Color.parseColor(accentHex))
                    }
                    setOnClickListener {
                        repository.setCourseColor(course.name, colorIdx)
                        setResult(RESULT_OK)
                        dialog.dismiss()
                        Toast.makeText(this@SettingsActivity, "已更新「${course.name}」颜色", Toast.LENGTH_SHORT).show()
                    }
                }
                val size = (44 * density).toInt()
                val m = (6 * density).toInt()
                val sLp = LinearLayout.LayoutParams(size, size).apply { setMargins(m, 0, m, 0) }
                row.addView(swatch, sLp)
            }
            root.addView(row)
        }

        dialog.show()
    }

    private fun showCalibrateCurrentWeekDialog(realWeek: Int, totalWeeks: Int) {
        val items = (1..totalWeeks).map { "今天所在周是第 $it 周" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("校准当前周次")
            .setSingleChoiceItems(items, (realWeek - 1).coerceIn(0, totalWeeks - 1)) { dialog, which ->
                val targetCurrentWeek = which + 1
                val cal = Calendar.getInstance(Locale.CHINA).apply {
                    firstDayOfWeek = Calendar.MONDAY
                    val dow = get(Calendar.DAY_OF_WEEK)
                    val diffToMonday = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
                    add(Calendar.DAY_OF_MONTH, diffToMonday)
                    add(Calendar.DAY_OF_MONTH, -(targetCurrentWeek - 1) * 7)
                }
                repository.updateSemesterStartDate(ScheduleRepository.formatDate(cal))
                activeWeek = targetCurrentWeek
                setResult(RESULT_OK)
                rebuildMenu()
                Toast.makeText(this, "已将本周校准为第 $targetCurrentWeek 周", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .show()
    }

    private fun addSectionHeader(title: String) {
        val density = resources.displayMetrics.density
        val tv = TextView(this).apply {
            text = title
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            paint.isFakeBoldText = true
            setPadding((4 * density).toInt(), (10 * density).toInt(), 0, (6 * density).toInt())
        }
        container.addView(tv)
    }

    private fun addCardGroup(rows: List<Triple<String, String, () -> Unit>>) {
        val density = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.bg_widget_card)
        }
        val cardLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * density).toInt() }
        card.layoutParams = cardLp

        rows.forEachIndexed { idx, (title, subtitle, onClick) ->
            val selectableBg = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, selectableBg, true)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(selectableBg.resourceId)
                setPadding((16 * density).toInt(), (14 * density).toInt(), (14 * density).toInt(), (14 * density).toInt())
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8 * density).toInt()
                }
            }
            val tvTitle = TextView(this).apply {
                text = title
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.text_primary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            }
            val tvSub = TextView(this).apply {
                text = subtitle
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.text_muted))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, (2 * density).toInt(), 0, 0)
            }
            textCol.addView(tvTitle)
            textCol.addView(tvSub)

            val arrow = ImageView(this).apply {
                setImageResource(R.drawable.ic_chevron_right)
                alpha = 0.45f
                val iconSize = (18 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
            }
            row.addView(textCol)
            row.addView(arrow)
            card.addView(row)

            if (idx < rows.lastIndex) {
                val divider = View(this).apply {
                    setBackgroundColor(ContextCompat.getColor(this@SettingsActivity, R.color.divider_soft))
                }
                val dLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                    marginStart = (16 * density).toInt()
                }
                card.addView(divider, dLp)
            }
        }
        container.addView(card)
    }
}
