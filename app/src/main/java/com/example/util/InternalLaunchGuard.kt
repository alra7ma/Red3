package com.example.util

import android.content.Intent
import android.net.Uri
import java.security.SecureRandom

/**
 * Protects exported MainActivity entry points against external Intent spoofing / phishing
 * URL injection by requiring either a process-scoped cryptographically random launch token
 * attached by internal PendingIntents, or a verified HTTPS URL belonging to trusted domains.
 */
object InternalLaunchGuard {

    const val EXTRA_INTERNAL_LAUNCH_TOKEN = "extra_internal_launch_token"

    val processToken: String by lazy {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(it) }
    }

    fun Intent.attachInternalToken(): Intent = apply {
        putExtra(EXTRA_INTERNAL_LAUNCH_TOKEN, processToken)
    }

    fun hasValidInternalToken(intent: Intent?): Boolean {
        val provided = intent?.getStringExtra(EXTRA_INTERNAL_LAUNCH_TOKEN) ?: return false
        if (provided.length != processToken.length) return false
        var diff = 0
        for (i in provided.indices) {
            diff = diff or (provided[i].code xor processToken[i].code)
        }
        return diff == 0
    }

    fun isTrustedHttpsUrl(rawUrl: String?): Boolean {
        val clean = rawUrl?.trim().orEmpty()
        if (clean.isEmpty()) return false
        val uri = runCatching { Uri.parse(clean) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) return false
        return host == "vodafone.com.eg" || host.endsWith(".vodafone.com.eg")
    }

    /**
     * Validates an intent-supplied navigation URL before opening it in an in-app WebView.
     * Allows URLs from authenticated internal PendingIntents (still enforcing HTTPS) or
     * external intents whose URL matches known configured counter URLs or trusted Vodafone domains.
     */
    fun sanitizeExternalNavigationUrl(
        intent: Intent?,
        candidateUrl: String?,
        knownCounterUrls: Set<String> = emptySet(),
    ): String? {
        val clean = candidateUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { Uri.parse(clean) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            return null
        }
        if (hasValidInternalToken(intent)) return clean
        if (isTrustedHttpsUrl(clean)) return clean
        val normalizedCandidate = uri.toString().trimEnd('/')
        val matchesKnownCounter = knownCounterUrls.any { known ->
            known.trim().trimEnd('/').equals(normalizedCandidate, ignoreCase = true)
        }
        return if (matchesKnownCounter) clean else null
    }
}
