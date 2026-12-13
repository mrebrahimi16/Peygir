package com.mrebrahimi.peygir.widget

import android.content.Context

enum class NamePrivacyMode {
    FULL,
    PREFIX,
    HIDDEN
}

object DayCounterWidgetPrefs {
    private const val PREFS_NAME = "peygir_day_counter_widgets"
    private const val KEY_COUNTER_ID_PREFIX = "counter_id_"
    private const val KEY_PRIVACY_PREFIX = "privacy_mode_"

    fun saveConfig(
        context: Context,
        appWidgetId: Int,
        counterId: Long,
        privacyMode: NamePrivacyMode
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong("$KEY_COUNTER_ID_PREFIX$appWidgetId", counterId)
            .putString("$KEY_PRIVACY_PREFIX$appWidgetId", privacyMode.name)
            .apply()
    }

    fun getCounterId(context: Context, appWidgetId: Int): Long {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("$KEY_COUNTER_ID_PREFIX$appWidgetId", -1L)
    }

    fun getPrivacyMode(context: Context, appWidgetId: Int): NamePrivacyMode {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("$KEY_PRIVACY_PREFIX$appWidgetId", NamePrivacyMode.FULL.name)
        return runCatching { NamePrivacyMode.valueOf(raw ?: NamePrivacyMode.FULL.name) }
            .getOrDefault(NamePrivacyMode.FULL)
    }

    fun deleteConfig(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_COUNTER_ID_PREFIX$appWidgetId")
            .remove("$KEY_PRIVACY_PREFIX$appWidgetId")
            .apply()
    }

    fun formatTitle(title: String, mode: NamePrivacyMode): String? {
        return when (mode) {
            NamePrivacyMode.FULL -> title
            NamePrivacyMode.PREFIX -> {
                val trimmed = title.trim()
                if (trimmed.length <= 3) trimmed else "${trimmed.take(3)}…"
            }
            NamePrivacyMode.HIDDEN -> null
        }
    }
}
