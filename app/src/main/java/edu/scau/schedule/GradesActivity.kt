package edu.scau.schedule

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.GradeData
import edu.scau.schedule.model.GradeItem
import java.util.Locale

class GradesActivity : AppCompatActivity() {

    private lateinit var repository: ScheduleRepository
    private lateinit var tvSummaryGpa: TextView
    private lateinit var tvSummaryCredits: TextView
    private lateinit var tvSummaryCount: TextView
    private lateinit var termFilterRow: LinearLayout
    private lateinit var gradesListContainer: LinearLayout

    private var gradeData = GradeData()
    private var selectedTerm: String = "全部学期"

    private val syncLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            loadAndRender()
            Toast.makeText(this, "成绩已更新并离线保存", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_grades)

        repository = ScheduleRepository(this)
        tvSummaryGpa = findViewById(R.id.tvSummaryGpa)
        tvSummaryCredits = findViewById(R.id.tvSummaryCredits)
        tvSummaryCount = findViewById(R.id.tvSummaryCount)
        termFilterRow = findViewById(R.id.termFilterRow)
        gradesListContainer = findViewById(R.id.gradesListContainer)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnSyncGrades).setOnClickListener {
            val intent = Intent(this, JwxtSyncActivity::class.java).apply {
                putExtra(JwxtSyncActivity.EXTRA_MODE, JwxtSyncActivity.MODE_GRADES)
            }
            syncLauncher.launch(intent)
        }

        loadAndRender()
    }

    private fun loadAndRender() {
        gradeData = repository.loadGrades()
        val terms = listOf("全部学期") + gradeData.items.map { it.termName }.distinct().sortedDescending()
        if (!terms.contains(selectedTerm)) selectedTerm = "全部学期"

        val density = resources.displayMetrics.density
        termFilterRow.removeAllViews()
        for (term in terms) {
            val active = term == selectedTerm
            val chip = TextView(this).apply {
                text = term
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(
                    if (active) Color.WHITE
                    else ContextCompat.getColor(this@GradesActivity, R.color.text_secondary)
                )
                background = ContextCompat.getDrawable(
                    this@GradesActivity,
                    if (active) R.drawable.bg_pill_primary else R.drawable.bg_pill_subtle
                )
                setPadding((12 * density).toInt(), (6 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
                setOnClickListener {
                    selectedTerm = term
                    loadAndRender()
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * density).toInt() }
            termFilterRow.addView(chip, lp)
        }

        val filtered = if (selectedTerm == "全部学期") {
            gradeData.items
        } else {
            gradeData.items.filter { it.termName == selectedTerm }
        }

        val gpa = gradeData.weightedGpa(filtered)
        tvSummaryGpa.text = gpa?.let { String.format(Locale.CHINA, "%.2f", it) } ?: "--"
        val totalCredits = filtered.sumOf { it.credit }
        tvSummaryCredits.text = String.format(Locale.CHINA, "%.1f", totalCredits)
        tvSummaryCount.text = filtered.size.toString()

        gradesListContainer.removeAllViews()
        if (filtered.isEmpty()) {
            val empty = TextView(this).apply {
                text = "暂无本地成绩缓存\n点击右上角「同步成绩」从教务拉取"
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@GradesActivity, R.color.text_muted))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setPadding(0, (60 * density).toInt(), 0, 0)
            }
            gradesListContainer.addView(empty)
            return
        }

        for (item in filtered) {
            gradesListContainer.addView(buildGradeCard(item, density))
        }
    }

    private fun buildGradeCard(item: GradeItem, density: Float): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(this@GradesActivity, R.drawable.bg_surface_card)
            setPadding((15 * density).toInt(), (13 * density).toInt(), (15 * density).toInt(), (13 * density).toInt())
        }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10 * density).toInt() }
        row.layoutParams = lp

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (10 * density).toInt()
            }
        }
        val tvName = TextView(this).apply {
            text = item.courseName
            setTextColor(ContextCompat.getColor(this@GradesActivity, R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            paint.isFakeBoldText = true
        }
        val metaText = buildString {
            append(item.termName)
            append(" · ${item.credit}学分")
            if (item.courseType.isNotBlank()) append(" · ${item.courseType}")
        }
        val tvMeta = TextView(this).apply {
            text = metaText
            setTextColor(ContextCompat.getColor(this@GradesActivity, R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, (3 * density).toInt(), 0, 0)
        }
        left.addView(tvName)
        left.addView(tvMeta)

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
        }
        val scoreNum = item.scoreText.toDoubleOrNull()
        val (scoreColor, scoreBg) = when {
            scoreNum != null && scoreNum < 60 -> Color.parseColor("#DC2626") to Color.parseColor("#FEE2E2")
            scoreNum != null && scoreNum >= 85 -> ContextCompat.getColor(this@GradesActivity, R.color.brand_primary) to ContextCompat.getColor(this@GradesActivity, R.color.brand_primary_soft)
            else -> ContextCompat.getColor(this@GradesActivity, R.color.text_primary) to ContextCompat.getColor(this@GradesActivity, R.color.surface_subtle)
        }
        right.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12f * density
            setColor(scoreBg)
        }
        val tvScore = TextView(this).apply {
            text = item.scoreText
            setTextColor(scoreColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            paint.isFakeBoldText = true
        }
        val tvGpa = TextView(this).apply {
            text = item.gpa?.let { "绩点 ${String.format(Locale.CHINA, "%.2f", it)}" } ?: ""
            setTextColor(ContextCompat.getColor(this@GradesActivity, R.color.text_muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        }
        right.addView(tvScore)
        if (item.gpa != null) right.addView(tvGpa)

        row.addView(left)
        row.addView(right)
        return row
    }
}
