package com.example.core.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.core.security.SecurityValidators
import java.net.URLEncoder

object IntentActions {
    private const val TAG = "IntentActions"

    fun openHttpsUrl(context: Context, rawUrl: String): Boolean {
        val safeUri = SecurityValidators.validateHttpsUrl(rawUrl) ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, safeUri)
            context.startActivity(intent)
            true
        }.onFailure { Log.e(TAG, "Failed to open URL", it) }.getOrDefault(false)
    }

    fun dialPhone(context: Context, rawPhone: String): Boolean {
        val normalized = GeoUtils.normalizeEgyptianOrIntlPhone(rawPhone) ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$normalized"))
            context.startActivity(intent)
            true
        }.onFailure { Log.e(TAG, "Failed to launch dialer", it) }.getOrDefault(false)
    }

    fun openWhatsApp(context: Context, rawPhone: String, prefilledMessage: String = ""): Boolean {
        val normalized = GeoUtils.normalizeEgyptianOrIntlPhone(rawPhone) ?: return false
        val digits = normalized.filter { it.isDigit() }
        val encodedText = URLEncoder.encode(prefilledMessage, "UTF-8")
        val url = if (prefilledMessage.isNotBlank()) {
            "https://wa.me/$digits?text=$encodedText"
        } else {
            "https://wa.me/$digits"
        }
        return openHttpsUrl(context, url)
    }

    fun openExternalDirections(context: Context, latitude: Double, longitude: Double, label: String): Boolean {
        val encodedLabel = Uri.encode(label)
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, geoUri)
            context.startActivity(intent)
            true
        }.getOrElse {
            openHttpsUrl(context, "https://www.openstreetmap.org/?mlat=$latitude&mlon=$longitude#map=16/$latitude/$longitude")
        }
    }

    fun sharePlainText(context: Context, subject: String, body: String): Boolean {
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
            val chooser = Intent.createChooser(sendIntent, subject)
            context.startActivity(chooser)
            true
        }.onFailure { Log.e(TAG, "Failed to share text", it) }.getOrDefault(false)
    }
}
