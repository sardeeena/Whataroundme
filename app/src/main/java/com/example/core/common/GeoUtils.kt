package com.example.core.common

import com.example.core.model.AppLanguage
import com.example.core.model.DistanceUnit
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt(1 - h))
    }

    fun boundingBoxAround(center: GeoPoint, radiusKm: Double): GeoBoundingBox {
        val latDelta = radiusKm / 111.0
        val cosLat = cos(Math.toRadians(center.latitude)).coerceAtLeast(0.1)
        val lonDelta = radiusKm / (111.32 * cosLat)
        return GeoBoundingBox(
            south = (center.latitude - latDelta).coerceAtLeast(-85.0),
            west = (center.longitude - lonDelta).coerceAtLeast(-180.0),
            north = (center.latitude + latDelta).coerceAtMost(85.0),
            east = (center.longitude + lonDelta).coerceAtMost(180.0)
        )
    }

    fun formatDistance(meters: Double, unit: DistanceUnit, language: AppLanguage): String {
        val locale = if (language == AppLanguage.ARABIC) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        return when (unit) {
            DistanceUnit.KILOMETERS -> {
                if (meters < 1000.0) {
                    val m = meters.toInt().coerceAtLeast(1)
                    if (language == AppLanguage.ARABIC) "$m م" else "$m m"
                } else {
                    val km = meters / 1000.0
                    val formatted = String.format(locale, "%.1f", km)
                    if (language == AppLanguage.ARABIC) "$formatted كم" else "$formatted km"
                }
            }
            DistanceUnit.MILES -> {
                val miles = meters / 1609.344
                val formatted = String.format(locale, "%.1f", miles)
                if (language == AppLanguage.ARABIC) "$formatted ميل" else "$formatted mi"
            }
        }
    }

    /**
     * Normalizes Egyptian and international phone numbers for WhatsApp/tel intents.
     * Supports Egyptian formats like 010..., 011..., 012..., 015..., +20..., 0020...
     */
    fun normalizeEgyptianOrIntlPhone(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.length < 8) return null
        return when {
            trimmed.startsWith("+") -> "+$digitsOnly"
            digitsOnly.startsWith("00") -> "+${digitsOnly.drop(2)}"
            digitsOnly.startsWith("20") && digitsOnly.length in 11..13 -> "+$digitsOnly"
            digitsOnly.startsWith("01") && digitsOnly.length == 11 -> "+2$digitsOnly"
            digitsOnly.startsWith("0") && digitsOnly.length in 9..10 -> "+20${digitsOnly.drop(1)}"
            else -> "+$digitsOnly"
        }
    }
}

object CurrencyFormatter {
    fun format(
        amount: Double,
        currencyCode: String,
        language: AppLanguage = AppLanguage.ENGLISH
    ): String {
        val locale = if (language == AppLanguage.ARABIC) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        return runCatching {
            val nf = NumberFormat.getCurrencyInstance(locale)
            nf.currency = Currency.getInstance(currencyCode.uppercase(Locale.US))
            nf.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
            nf.format(amount)
        }.getOrElse {
            "${String.format(locale, "%.0f", amount)} $currencyCode"
        }
    }
}
