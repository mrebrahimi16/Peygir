package com.mrebrahimi.peygir.core

import android.content.Context

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("peygir_prefs", Context.MODE_PRIVATE)

    var currencyDisplay: CurrencyDisplay
        get() {
            val raw = prefs.getString(KEY_CURRENCY, CurrencyDisplay.TOMAN.name)
            return runCatching { CurrencyDisplay.valueOf(raw ?: CurrencyDisplay.TOMAN.name) }
                .getOrDefault(CurrencyDisplay.TOMAN)
        }
        set(value) {
            prefs.edit().putString(KEY_CURRENCY, value.name).apply()
        }

    var defaultUnit: String
        get() = prefs.getString(KEY_DEFAULT_UNIT, "عدد") ?: "عدد"
        set(value) {
            prefs.edit().putString(KEY_DEFAULT_UNIT, value.ifBlank { "عدد" }).apply()
        }

    var lockPasswordHash: String?
        get() = prefs.getString(KEY_LOCK_HASH, null)
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_LOCK_HASH).apply()
            } else {
                prefs.edit().putString(KEY_LOCK_HASH, value).apply()
            }
        }

    val isAppLockEnabled: Boolean
        get() = !lockPasswordHash.isNullOrBlank()

    companion object {
        private const val KEY_CURRENCY = "currency_display"
        private const val KEY_DEFAULT_UNIT = "default_unit"
        private const val KEY_LOCK_HASH = "lock_password_hash"
    }
}