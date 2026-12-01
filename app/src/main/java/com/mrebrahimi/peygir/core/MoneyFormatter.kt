package com.mrebrahimi.peygir.core

enum class CurrencyDisplay {
    TOMAN,
    RIAL
}

object MoneyFormatter {

    fun toDisplayAmount(amountRial: Long, display: CurrencyDisplay): Long {
        return when (display) {
            CurrencyDisplay.TOMAN -> amountRial / 10L
            CurrencyDisplay.RIAL -> amountRial
        }
    }

    fun format(
        amountRial: Long,
        display: CurrencyDisplay,
        persianDigits: Boolean = true
    ): String {
        val value = toDisplayAmount(amountRial, display)
        val absFormatted = groupThousands(kotlin.math.abs(value))
        val signed = if (value < 0) "-$absFormatted" else absFormatted
        val unit = if (display == CurrencyDisplay.TOMAN) "تومان" else "ریال"
        val out = "$signed $unit"
        return if (persianDigits) PersianText.toPersianDigits(out) else out
    }

    fun parseInputToRial(rawInput: String, inputDisplay: CurrencyDisplay): Long? {
        val normalized = PersianText.normalizeDigits(rawInput)
            .replace(",", "")
            .replace("٬", "")
            .replace(" ", "")
            .replace("تومان", "")
            .replace("ریال", "")
            .trim()
        if (normalized.isEmpty()) return null
        val parsed = normalized.toLongOrNull() ?: return null
        if (parsed < 0L) return null
        return when (inputDisplay) {
            CurrencyDisplay.TOMAN -> parsed * 10L
            CurrencyDisplay.RIAL -> parsed
        }
    }

    private fun groupThousands(value: Long): String {
        val raw = value.toString()
        if (raw.length <= 3) return raw
        val sb = StringBuilder(raw.length + raw.length / 3)
        var count = 0
        for (i in raw.length - 1 downTo 0) {
            sb.append(raw[i])
            count++
            if (count == 3 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString()
    }
}