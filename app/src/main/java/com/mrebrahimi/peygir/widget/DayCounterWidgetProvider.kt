package com.mrebrahimi.peygir.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.mrebrahimi.peygir.MainActivity
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.DayCounterFormatter
import com.mrebrahimi.peygir.core.JalaliDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DayCounterWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (appWidgetId in appWidgetIds) {
                    updateAppWidgetSuspend(context, appWidgetManager, appWidgetId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val widgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            val ids = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                intArrayOf(widgetId)
            } else {
                manager.getAppWidgetIds(ComponentName(context, DayCounterWidgetProvider::class.java))
            }
            if (ids.isNotEmpty()) {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        for (id in ids) {
                            updateAppWidgetSuspend(context, manager, id)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            DayCounterWidgetPrefs.deleteConfig(context, appWidgetId)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.mrebrahimi.peygir.widget.ACTION_REFRESH_DAY_COUNTER"
        const val EXTRA_OPEN_DAY_COUNTERS = "extra_open_day_counters"

        fun updateAll(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(
                ComponentName(appCtx, DayCounterWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                for (id in ids) {
                    updateAppWidgetSuspend(appCtx, manager, id)
                }
            }
        }

        suspend fun updateAppWidgetSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_day_counter)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_DAY_COUNTERS, true)
            }
            val openPi = PendingIntent.getActivity(
                context,
                appWidgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            val refreshIntent = Intent(context, DayCounterWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                100_000 + appWidgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_refresh, refreshPi)

            val counterId = DayCounterWidgetPrefs.getCounterId(context, appWidgetId)
            if (counterId <= 0L) {
                views.setViewVisibility(R.id.tv_widget_title, View.GONE)
                views.setTextViewText(R.id.tv_widget_elapsed, context.getString(R.string.widget_not_configured))
                appWidgetManager.updateAppWidget(appWidgetId, views)
                return
            }

            val db = (context.applicationContext as PeygirApp).database
            val counter = db.dayCounterDao().getById(counterId)
            if (counter == null) {
                views.setViewVisibility(R.id.tv_widget_title, View.GONE)
                views.setTextViewText(R.id.tv_widget_elapsed, context.getString(R.string.widget_counter_deleted))
                appWidgetManager.updateAppWidget(appWidgetId, views)
                return
            }

            val privacyMode = DayCounterWidgetPrefs.getPrivacyMode(context, appWidgetId)
            val displayTitle = DayCounterWidgetPrefs.formatTitle(counter.title, privacyMode)
            if (displayTitle == null) {
                views.setViewVisibility(R.id.tv_widget_title, View.GONE)
            } else {
                views.setViewVisibility(R.id.tv_widget_title, View.VISIBLE)
                views.setTextViewText(R.id.tv_widget_title, displayTitle)
            }

            val start = JalaliDate(counter.startJy, counter.startJm, counter.startJd)
            val elapsedText = if (counter.isActive) {
                DayCounterFormatter.formatElapsedWithTimePersian(counter.startEpochMillis, start)
            } else {
                val end = JalaliDate(
                    counter.stoppedJy ?: start.year,
                    counter.stoppedJm ?: start.month,
                    counter.stoppedJd ?: start.day
                )
                val days = DayCounterFormatter.elapsedDays(start, end)
                context.getString(
                    R.string.widget_elapsed_stopped_fmt,
                    DayCounterFormatter.formatElapsedPersian(days)
                )
            }
            views.setTextViewText(R.id.tv_widget_elapsed, elapsedText)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
