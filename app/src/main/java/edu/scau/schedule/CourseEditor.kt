package edu.scau.schedule

import android.app.AlertDialog
import android.text.InputType
import android.util.TypedValue
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import edu.scau.schedule.data.ScheduleParser
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.Course

internal fun AppCompatActivity.editCourse(repository: ScheduleRepository, index: Int?, existing: Course?, onChange: () -> Unit) {
    val density = resources.displayMetrics.density
    val pad = (16 * density).toInt()
    val form = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pad, (8 * density).toInt(), pad, 0)
    }

    fun makeField(hint: String, initial: String, numeric: Boolean = false): EditText {
        return EditText(this).apply {
            this.hint = hint
            setText(initial)
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }.also { form.addView(it) }
    }

    val etName = makeField("课程名称（必填）", existing?.name ?: "")
    val etRoom = makeField("教室（如 教三 201）", existing?.room ?: "")
    val etTeacher = makeField("任课教师", existing?.teacher ?: "")
    val etDay = makeField("星期几（填 1-7，1=周一）", (existing?.dayOfWeek ?: 1).toString(), true)
    val etStart = makeField("开始节次（1-15）", (existing?.startSection ?: 1).toString(), true)
    val etEnd = makeField("结束节次（1-15）", (existing?.endSection ?: 2).toString(), true)
    val etWeeks = makeField("周次（如 1-16周 或 1-15周(单)）", existing?.weeksText ?: "1-16周")

    val scroll = ScrollView(this).apply { addView(form) }

    val builder = AlertDialog.Builder(this)
        .setTitle(if (existing == null) "新增课程" else "编辑课程")
        .setView(scroll)
        .setPositiveButton("保存") { _, _ ->
            val name = etName.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "课程名称不能为空", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }
            val day = (etDay.text.toString().trim().toIntOrNull() ?: 1).coerceIn(1, 7)
            val start = (etStart.text.toString().trim().toIntOrNull() ?: 1).coerceIn(1, 15)
            val end = (etEnd.text.toString().trim().toIntOrNull() ?: start).coerceIn(start, 15)
            val weeksText = etWeeks.text.toString().trim()
            val weeks = if (existing != null && weeksText == existing.weeksText) existing.weeks else ScheduleParser.parseWeeks(weeksText)

            val course = Course(
                name = name,
                teacher = etTeacher.text.toString().trim(),
                room = etRoom.text.toString().trim(),
                dayOfWeek = day,
                startSection = start,
                endSection = end,
                weeks = weeks,
                weeksText = weeksText,
                colorIndex = existing?.colorIndex ?: Course.stableColorIndex(name)
            )
            repository.addOrUpdateCourse(index, course)
            onChange()
            Toast.makeText(this, "已保存课程：$name", Toast.LENGTH_SHORT).show()
        }
        .setNegativeButton("取消", null)

    if (index != null && existing != null) {
        builder.setNeutralButton("删除") { _, _ ->
            repository.deleteCourse(index)
            onChange()
            Toast.makeText(this, "已删除：${existing.name}", Toast.LENGTH_SHORT).show()
        }
    }
    builder.show()
}
