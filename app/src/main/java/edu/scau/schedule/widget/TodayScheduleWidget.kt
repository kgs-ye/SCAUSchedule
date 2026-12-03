package edu.scau.schedule.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import edu.scau.schedule.MainActivity
import edu.scau.schedule.R
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.ScauTimeTable
import java.util.Calendar
import java.util.Locale

class TodayScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            requestUpdate(context)
        }
    }

    companion object {
        private const val ACTION_REFRESH = "edu.scau.schedule.widget.ACTION_REFRESH"

        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayScheduleWidget::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateSingleWidget(context, manager, id)
                }
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_today_schedule)
            val repo = ScheduleRepository(context)
            val data = repo.load()

            val now = Calendar.getInstance(Locale.CHINA)
            val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val currentWeek = ScheduleRepository.computeCurrentWeek(data.semesterStartDate, data.totalWeeks)
            val todayDow = isoDow(now)

            val todayRemaining = data.courses
                .filter { it.dayOfWeek == todayDow && it.isInWeek(currentWeek) }
                .filter { ScauTimeTable.getSection(it.endSection).endMinutes >= nowMin }
                .sortedBy { it.startSection }

            val showTomorrow = todayRemaining.isEmpty() && now.get(Calendar.HOUR_OF_DAY) >= 19
            val (title, list) = if (showTomorrow) {
                val tom = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
                val tomDow = isoDow(tom)
                val tomWeek = if (tomDow == 1) (currentWeek + 1).coerceAtMost(data.totalWeeks) else currentWeek
                val tomLabel = ScauTimeTable.dayLabels.getOrElse(tomDow - 1) { "" }
                val tomList = data.courses
                    .filter { it.dayOfWeek == tomDow && it.isInWeek(tomWeek) }
                    .sortedBy { it.startSection }
                "明日课表 · 第${tomWeek}周 $tomLabel" to tomList
            } else {
                val todayLabel = ScauTimeTable.dayLabels.getOrElse(todayDow - 1) { "" }
                "今日课表 · 第${currentWeek}周 $todayLabel" to todayRemaining
            }

            views.setTextViewText(R.id.tvWidgetTitle, title)

            val rowIds = intArrayOf(
                R.id.tvWidgetRow1,
                R.id.tvWidgetRow2,
                R.id.tvWidgetRow3,
                R.id.tvWidgetRow4
            )

            if (list.isEmpty()) {
                views.setViewVisibility(R.id.tvWidgetEmpty, View.VISIBLE)
                views.setViewVisibility(R.id.widgetListContainer, View.GONE)
                views.setTextViewText(
                    R.id.tvWidgetEmpty,
                    if (showTomorrow) "明天没有课，安心休息" else "今日无剩余课程"
                )
            } else {
                views.setViewVisibility(R.id.tvWidgetEmpty, View.GONE)
                views.setViewVisibility(R.id.widgetListContainer, View.VISIBLE)
                for (i in rowIds.indices) {
                    if (i < list.size) {
                        val c = list[i]
                        val time = ScauTimeTable.getSection(c.startSection).startText
                        val room = if (c.room.isNotBlank()) " @${c.room}" else ""
                        val text = if (i == 3 && list.size > 4) {
                            "还有 ${list.size - 3} 节课，点击查看全部"
                        } else {
                            "$time  ${c.name}$room"
                        }
                        views.setTextViewText(rowIds[i], text)
                        views.setViewVisibility(rowIds[i], View.VISIBLE)
                    } else {
                        views.setViewVisibility(rowIds[i], View.GONE)
                    }
                }
            }

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, openPi)

            val refreshIntent = Intent(context, TodayScheduleWidget::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btnWidgetRefresh, refreshPi)

            manager.updateAppWidget(widgetId, views)
        }

        private fun isoDow(cal: Calendar): Int = when (cal.get(Calendar.DAY_OF_WEEK)) {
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
