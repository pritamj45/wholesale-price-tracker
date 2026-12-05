package com.ratebook.app.domain.usecases

import com.ratebook.app.domain.models.PurchaseUnit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object PriceFormatter {
    private val displayDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)

    fun rupeesToPaise(input: String): Long? {
        val cleaned = input.trim().replace(",", "").removePrefix("₹").trim()
        if (cleaned.isEmpty()) return null
        return try {
            val decimal = BigDecimal(cleaned)
            if (decimal <= BigDecimal.ZERO) return null
            val paise = decimal.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            if (paise <= 0L) null else paise
        } catch (_: Exception) {
            null
        }
    }

    fun paiseToRupeesString(costPaise: Long): String {
        val rupees = costPaise / 100
        val paise = kotlin.math.abs(costPaise % 100)
        return String.format(Locale.ENGLISH, "₹%d.%02d", rupees, paise)
    }

    fun paiseWithUnit(costPaise: Long, unit: PurchaseUnit): String =
        "${paiseToRupeesString(costPaise)}/${unit.shortLabel}"

    fun paiseToPlainRupees(costPaise: Long): String {
        val rupees = costPaise / 100
        val paise = kotlin.math.abs(costPaise % 100)
        return String.format(Locale.ENGLISH, "%d.%02d", rupees, paise)
    }

    fun formatDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(displayDateFormatter)

    fun formatShortDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(shortDateFormatter)
}
