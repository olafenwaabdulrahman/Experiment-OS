package com.example.core

import java.util.Locale

object TrackerBlocklist {
    private val blockedHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "facebook.net",
        "connect.facebook.net",
        "analytics.tiktok.com",
        "scorecardresearch.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "pubmatic.com",
        "rubiconproject.com",
        "adnxs.com",
        "quantserve.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "ads-twitter.com",
        "amazon-adsystem.com",
        "moatads.com",
        "chartbeat.com",
        "newrelic.com",
        "sentry.io",
        "clarity.ms",
        "mc.yandex.ru"
    )

    fun matchedTrackerHost(url: String): String? {
        val host = try {
            android.net.Uri.parse(url).host?.lowercase(Locale.US).orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (host.isBlank()) return null
        return blockedHosts.firstOrNull { tracker ->
            host == tracker || host.endsWith(".$tracker")
        }
    }
}
