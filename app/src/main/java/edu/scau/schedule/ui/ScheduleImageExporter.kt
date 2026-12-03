package edu.scau.schedule.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.ScauTimeTable
import edu.scau.schedule.model.ScheduleData
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 将指定周次的完整课表渲染为高清 PNG 长图并保存到系统相册
 */
object ScheduleImageExporter {

    fun exportWeekToGallery(context: Context, data: ScheduleData, week: Int): String {
        val bitmap = renderWeekBitmap(data, week)
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val fileName = "SCAU_第${week}周课表_$ts.png"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SCAUSchedule")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("无法创建相册图片")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "已保存到系统相册 Pictures/SCAUSchedule/$fileName"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: context.filesDir
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                "已保存到 ${file.absolutePath}"
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderWeekBitmap(data: ScheduleData, week: Int): Bitmap {
        val width = 1440
        val titleHeight = 140
        val headerHeight = 104
        val timeColWidth = 112
        val maxSec = data.courses.maxOfOrNull { it.endSection } ?: 12
        val visibleSections = if (maxSec > 12) 15 else 12
        val rowHeight = 170
        val bottomPad = 48
        val height = titleHeight + headerHeight + visibleSections * rowHeight + bottomPad

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#F7FAF8"))

        // 1. 顶部白色标题栏
        val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, width.toFloat(), (titleHeight + headerHeight).toFloat(), surfacePaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#203830")
            textSize = 48f
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#50675E")
            textSize = 28f
        }
        val dates = ScheduleRepository.computeWeekDates(data.semesterStartDate, week)
        val startM = dates.first().get(Calendar.MONTH) + 1
        val startD = dates.first().get(Calendar.DAY_OF_MONTH)
        val endM = dates.last().get(Calendar.MONTH) + 1
        val endD = dates.last().get(Calendar.DAY_OF_MONTH)

        canvas.drawText("华农课表 · 第 $week 周", 42f, 68f, titlePaint)
        canvas.drawText("${data.termName}  ($startM/$startD - $endM/$endD)", 42f, 112f, subPaint)

        // 2. 星期表头
        val dayColW = (width - timeColWidth) / 7f
        val monthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#50675E")
            textSize = 30f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("${startM}月", timeColWidth / 2f, titleHeight + 62f, monthPaint)

        val dayLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#203830")
            textSize = 30f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val dateLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#62766E")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        for (i in 0 until 7) {
            val cx = timeColWidth + i * dayColW + dayColW / 2f
            canvas.drawText(ScauTimeTable.dayLabels[i], cx, titleHeight + 46f, dayLabelPaint)
            canvas.drawText("${dates[i].get(Calendar.DAY_OF_MONTH)}日", cx, titleHeight + 84f, dateLabelPaint)
        }

        // 3. 网格线 & 左侧节次
        val gridTop = (titleHeight + headerHeight).toFloat()
        val gridBottom = gridTop + visibleSections * rowHeight
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DFEAE4")
            strokeWidth = 2f
        }
        canvas.drawLine(0f, gridTop, width.toFloat(), gridTop, linePaint)
        for (i in 1..visibleSections) {
            val y = gridTop + i * rowHeight
            canvas.drawLine(0f, y, width.toFloat(), y, linePaint)
        }
        for (col in 0..6) {
            val x = timeColWidth + col * dayColW
            canvas.drawLine(x, gridTop, x, gridBottom, linePaint)
        }

        val secNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#203830")
            textSize = 30f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val secTimePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#62766E")
            textSize = 21f
            textAlign = Paint.Align.CENTER
        }
        for (i in 0 until visibleSections) {
            val sec = ScauTimeTable.getSection(i + 1)
            val cy = gridTop + i * rowHeight
            canvas.drawText(sec.section.toString(), timeColWidth / 2f, cy + 52f, secNumPaint)
            canvas.drawText(sec.startText, timeColWidth / 2f, cy + 88f, secTimePaint)
            canvas.drawText(sec.endText, timeColWidth / 2f, cy + 116f, secTimePaint)
        }

        // 4. 课程卡片
        val weekCourses = data.courses.filter { it.isInWeek(week) }
        val cardPad = 6f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }

        for (course in weekCourses) {
            val sIdx = (course.startSection - 1).coerceIn(0, visibleSections - 1)
            val eIdx = (course.endSection - 1).coerceIn(sIdx, visibleSections - 1)
            val left = timeColWidth + (course.dayOfWeek - 1) * dayColW + cardPad
            val right = timeColWidth + course.dayOfWeek * dayColW - cardPad
            val top = gridTop + sIdx * rowHeight + cardPad
            val bottom = gridTop + (eIdx + 1) * rowHeight - cardPad
            val rect = RectF(left, top, right, bottom)

            val (bgHex, fgHex, accentHex) = CoursePalette.get(course.colorIndex)
            bgPaint.color = Color.parseColor(bgHex)
            val accentColor = Color.parseColor(accentHex)
            strokePaint.color = Color.argb(90, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))

            canvas.drawRoundRect(rect, 18f, 18f, bgPaint)
            canvas.drawRoundRect(rect, 18f, 18f, strokePaint)

            val innerW = (right - left - 20f).toInt().coerceAtLeast(20)
            val content = buildString {
                append(course.name)
                if (course.room.isNotBlank()) append("\n${course.room}")
                if (course.teacher.isNotBlank() && (eIdx - sIdx + 1) >= 2) append("\n${course.teacher}")
            }
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(fgHex)
                textSize = 25f
                isFakeBoldText = true
            }
            val layout = StaticLayout.Builder.obtain(content, 0, content.length, textPaint, innerW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.0f)
                .setMaxLines(if (eIdx - sIdx + 1 >= 3) 8 else 5)
                .build()

            canvas.save()
            canvas.clipRect(left + 8f, top + 8f, right - 8f, bottom - 8f)
            canvas.translate(left + 10f, top + 10f)
            layout.draw(canvas)
            canvas.restore()
        }

        return bmp
    }
}
