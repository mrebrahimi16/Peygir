package com.mrebrahimi.peygir.adviser

import android.content.Context

class AdviserStateStore(context: Context) {
    private val prefs = context.getSharedPreferences("peygir_adviser", Context.MODE_PRIVATE)

    fun getDismissedKeys(): Set<String> {
        return prefs.getStringSet(KEY_DISMISSED, emptySet())?.toSet() ?: emptySet()
    }

    fun dismissKey(itemKey: String) {
        val next = getDismissedKeys().toMutableSet().apply { add(itemKey) }
        prefs.edit().putStringSet(KEY_DISMISSED, next).apply()
    }

    fun getSnoozedUntilMap(): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        for ((k, v) in prefs.all) {
            if (k.startsWith(PREFIX_SNOOZE) && v is Long) {
                result[k.removePrefix(PREFIX_SNOOZE)] = v
            }
        }
        return result
    }

    fun snoozeKey(itemKey: String, untilEpochMillis: Long) {
        prefs.edit().putLong(PREFIX_SNOOZE + itemKey, untilEpochMillis).apply()
    }

    fun getLastWatchdogNotifyDay(): String {
        return prefs.getString(KEY_LAST_NOTIFY_DAY, "") ?: ""
    }

    fun setLastWatchdogNotifyDay(dayKey: String) {
        prefs.edit().putString(KEY_LAST_NOTIFY_DAY, dayKey).apply()
    }

    companion object {
        private const val KEY_DISMISSED = "dismissed_keys"
        private const val PREFIX_SNOOZE = "snooze_"
        private const val KEY_LAST_NOTIFY_DAY = "last_watchdog_notify_day"
    }
}