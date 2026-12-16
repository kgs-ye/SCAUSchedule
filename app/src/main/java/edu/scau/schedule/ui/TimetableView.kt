package edu.scau.schedule.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import edu.scau.schedule.R
import edu.scau.schedule.model.Course
import edu.scau.schedule.model.ScauTimeTable
import java.util.Calendar
import java.util.Locale

/**
 * 轻量周课表网格视图：左侧节次时间轴 + 7列网格 + 今日列高亮 + 课程卡片 + 实时时间红线
 */
class TimetableView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()
    private fun dpF(v: Float): Float = v * density

    private val timeColWidthPx = dp(42f)
    private val rowHeightPx = dp(60f)

    private var dayCount = 7
    private var visibleSections = 12
    private var courses: List<Course> = emptyList()
    private var highlightDayOfWeek: Int = -1   // 1..7, -1 表示不在本周
    private var showNowLine: Boolean = false
    private var onCourseClick: ((Course) -> Unit)? = null

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.divider_soft)
        strokeWidth = dpF(0.65f)
    }
    private val periodDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.period_divider)
        strokeWidth = dpF(1.6f)
    }
    private val todayBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.today_column_bg)
        style = Paint.Style.FILL
    }
    private val nowLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.now_line)
        strokeWidth = dpF(1.8f)
    }
    private val nowDotHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.now_line).let {
            Color.argb(55, Color.red(it), Color.green(it), Color.blue(it))
        }
        style = Paint.Style.FILL
    }
    private val nowDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.now_line)
        style = Paint.Style.FILL
    }

    // 使用全局统一配色 CoursePalette.schemes

    init {
        setWillNotDraw(false)
    }

    fun setOnCourseClickListener(listener: (Course) -> Unit) {
        this.onCourseClick = listener
    }

    fun bind(
        weekCourses: List<Course>,
        dayCount: Int,
        maxSectionInSchedule: Int,
        todayDayOfWeek: Int,
        isCurrentWeek: Boolean
    ) {
        this.dayCount = dayCount
        this.courses = weekCourses
        this.visibleSections = if (maxSectionInSchedule > 12) 15 else 12
        this.highlightDayOfWeek = if (isCurrentWeek) todayDayOfWeek else -1
        this.showNowLine = isCurrentWeek && todayDayOfWeek in 1..dayCount
        rebuildChildren()
        requestLayout()
        invalidate()
    }

    fun refreshTimeIndicator() {
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalHeight = visibleSections * rowHeightPx + dp(16f)
        val exactHeightSpec = MeasureSpec.makeMeasureSpec(totalHeight, MeasureSpec.EXACTLY)
        super.onMeasure(widthMeasureSpec, exactHeightSpec)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw && w > 0) {
            post { rebuildChildren() }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val totalW = width.toFloat()
        if (totalW <= timeColWidthPx) return

        val dayColW = (totalW - timeColWidthPx) / dayCount
        val gridBottom = visibleSections * rowHeightPx.toFloat()

        // 1. 高亮今天所在列
        if (highlightDayOfWeek in 1..dayCount) {
            val left = timeColWidthPx + (highlightDayOfWeek - 1) * dayColW
            canvas.drawRect(left, 0f, left + dayColW, gridBottom, todayBgPaint)
        }

        // 2. 水平节次分隔线（第5节午休、第12节晚课前加粗时段线）
        for (i in 1..visibleSections) {
            val y = i * rowHeightPx.toFloat()
            val paint = if (i == 5 || (i == 12 && visibleSections > 12)) {
                periodDividerPaint
            } else {
                gridPaint
            }
            canvas.drawLine(0f, y, totalW, y, paint)
        }

        // 3. 垂直列分隔线
        for (col in 0 until dayCount) {
            val x = timeColWidthPx + col * dayColW
            canvas.drawLine(x, 0f, x, gridBottom, gridPaint)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        // 将实时时间红线绘制在课程卡片之上，清晰不遮挡阅读
        if (!showNowLine || width <= timeColWidthPx) return
        val cal = Calendar.getInstance(Locale.CHINA)
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val rowPos = ScauTimeTable.computeCurrentRowPosition(nowMinutes, visibleSections) ?: return
        val y = rowPos * rowHeightPx

        val columnWidth = (width - timeColWidthPx).toFloat() / dayCount
        val left = timeColWidthPx + (highlightDayOfWeek - 1) * columnWidth
        canvas.drawLine(left, y, left + columnWidth, y, nowLinePaint)
        canvas.drawCircle(left + dpF(3f), y, dpF(5.5f), nowDotHaloPaint)
        canvas.drawCircle(left + dpF(3f), y, dpF(2.8f), nowDotPaint)
    }

    private fun rebuildChildren() {
        removeAllViews()
        val totalW = width
        if (totalW <= timeColWidthPx) return

        val dayColW = (totalW - timeColWidthPx) / dayCount

        // 1. 左侧节次与时间标签
        for (i in 0 until visibleSections) {
            val sec = ScauTimeTable.getSection(i + 1)
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            val tvNum = TextView(context).apply {
                text = sec.section.toString()
                setTextColor(context.getColor(R.color.text_primary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
            }
            val tvStart = TextView(context).apply {
                text = sec.startText
                setTextColor(context.getColor(R.color.text_secondary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                gravity = Gravity.CENTER
            }
            val tvEnd = TextView(context).apply {
                text = sec.endText
                setTextColor(context.getColor(R.color.text_muted))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
                gravity = Gravity.CENTER
            }
            cell.addView(tvNum)
            cell.addView(tvStart)
            cell.addView(tvEnd)

            val lp = LayoutParams(timeColWidthPx, rowHeightPx).apply {
                leftMargin = 0
                topMargin = i * rowHeightPx
            }
            addView(cell, lp)
        }

        // 2. 课程卡片
        val pad = dp(2f)
        for (course in courses) {
            val startIdx = (course.startSection - 1).coerceIn(0, visibleSections - 1)
            val endIdx = (course.endSection - 1).coerceIn(startIdx, visibleSections - 1)
            val span = endIdx - startIdx + 1

            val cardLeft = (timeColWidthPx + (course.dayOfWeek - 1) * dayColW).toInt() + pad
            val cardWidth = dayColW.toInt() - pad * 2
            val cardTop = startIdx * rowHeightPx + pad
            val cardHeight = span * rowHeightPx - pad * 2

            val (bgHex, fgHex, accentHex) = CoursePalette.get(course.colorIndex)
            val accentColor = Color.parseColor(accentHex)
            val rippleColor = Color.argb(45, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            val cardShape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(11f)
                setColor(Color.parseColor(bgHex))
                setStroke(
                    dp(1f),
                    Color.argb(55, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                )
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(4f), dp(5f), dp(4.5f), dp(5f))
                background = RippleDrawable(ColorStateList.valueOf(rippleColor), cardShape, null)
                isClickable = true
                isFocusable = true
                setOnClickListener { onCourseClick?.invoke(course) }
            }

            val accentBar = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(2f)
                    setColor(accentColor)
                }
            }
            val barLp = LinearLayout.LayoutParams(dp(3f), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(4f)
            }
            card.addView(accentBar, barLp)

            val contentCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }

            val tvName = TextView(context).apply {
                text = course.name
                includeFontPadding = false
                setTextColor(Color.parseColor(fgHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                paint.isFakeBoldText = true
                maxLines = if (span >= 3) 4 else if (span == 2) 3 else 2
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(0f, 1.06f)
            }
            contentCol.addView(tvName)

            if (course.room.isNotBlank()) {
                val tvRoom = TextView(context).apply {
                    text = course.room
                    setTextColor(Color.parseColor(fgHex))
                    alpha = 0.85f
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    maxLines = if (span == 1) 1 else 2
                    includeFontPadding = false
                    ellipsize = TextUtils.TruncateAt.END
                }
                val rLp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2.5f) }
                contentCol.addView(tvRoom, rLp)
            }

            card.addView(contentCol)

            val lp = LayoutParams(cardWidth.coerceAtLeast(dp(20f)), cardHeight.coerceAtLeast(dp(20f))).apply {
                leftMargin = cardLeft
                topMargin = cardTop
            }
            addView(card, lp)
        }
    }
}
