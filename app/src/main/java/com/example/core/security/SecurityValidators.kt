package com.example.core.security

import android.net.Uri

object SecurityValidators {
    fun validateHttpsUrl(raw: String?): Uri? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val normalized = if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.removePrefix("http://")
        } else if (!trimmed.startsWith("https://", ignoreCase = true)) {
            "https://$trimmed"
        } else {
            trimmed
        }
        val uri = runCatching { Uri.parse(normalized) }.getOrNull() ?: return null
        return if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            uri
        } else {
            null
        }
    }

    fun sanitizeUserText(input: String, maxLength: Int = 500): String {
        return input.replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            .trim()
            .take(maxLength)
    }

    fun redactPhoneForLog(phone: String?): String {
        if (phone.isNullOrBlank()) return "<none>"
        return if (phone.length <= 4) "****" else "***${phone.takeLast(4)}"
    }
}
