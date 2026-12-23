package app.waterreminder

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate

class WaterWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_LOG_GLASS) {
            val settings = SettingsStore(context).load()
            HydrationStore(context).addIntake(settings.glassMl, settings.goalMl)
            if (Scheduler.isEnabled(context)) Scheduler.scheduleNext(context)
            refreshAll(context)
        }
    }

    companion object {
        const val ACTION_LOG_GLASS = "app.waterreminder.WIDGET_LOG_GLASS"

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, WaterWidgetProvider::class.java))
            ids.forEach { id -> updateWidget(context, mgr, id) }
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val settings = SettingsStore(context).load()
            val today = LocalDate.now()
            val todayMl = HydrationStore(context).load(today)[today]?.ml ?: 0
            val pct = ((todayMl * 100f) / settings.goalMl).toInt().coerceIn(0, 100)

            val views = RemoteViews(context.packageName, R.layout.widget_water)
            val progressStr = "${HydrationUnits.formatVolume(todayMl, settings.unit)} / ${HydrationUnits.formatVolume(settings.goalMl, settings.unit)}"
            views.setTextViewText(R.id.widget_progress_text, progressStr)
            views.setProgressBar(R.id.widget_progress_bar, 100, pct, false)
            views.setTextViewText(R.id.widget_add_btn, "+${HydrationUnits.formatVolume(settings.glassMl, settings.unit)}")

            val openIntent = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openIntent)

            val logIntent = Intent(context, WaterWidgetProvider::class.java).setAction(ACTION_LOG_GLASS)
            val logPi = PendingIntent.getBroadcast(
                context, 1, logIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_add_btn, logPi)

            mgr.updateAppWidget(widgetId, views)
        }
    }
}
