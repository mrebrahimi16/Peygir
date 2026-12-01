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

    companion object {
        private const val KEY_CURRENCY = "currency_display"
    }
}