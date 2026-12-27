package com.example.ui.utilities

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.OsAppId
import com.example.core.TrackerBlocklist
import com.example.ui.components.OsAppHeader
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import com.example.viewmodel.ExperimentOsViewModel
import java.io.ByteArrayInputStream
import java.net.URLEncoder

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SecureBrowserApp(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    val initialPending = remember { viewModel.consumePendingBrowserUrl() }
    var currentUrl by remember { mutableStateOf(initialPending ?: "https://duckduckgo.com") }
    var addressInput by remember { mutableStateOf(currentUrl) }
    var pageTitle by remember { mutableStateOf("Shield Web") }
    var loadingProgress by remember { mutableIntStateOf(0) }
    var showBookmarks by remember { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var httpWarning by remember { mutableStateOf(false) }

    fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return
        val candidate = when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("http://") -> {
                if (st.settings.browserHttpsOnly) {
                    "https://" + trimmed.removePrefix("http://")
                } else trimmed
            }
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        httpWarning = candidate.startsWith("http://")
        currentUrl = candidate
        addressInput = candidate
        showBookmarks = false
        val headers = if (st.settings.browserDntGpc) {
            mapOf("DNT" to "1", "Sec-GPC" to "1")
        } else emptyMap()
        webViewRef?.loadUrl(candidate, headers)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.BROWSER,
            subtitle = "Private Engine • ${st.blockedTrackersSession} trackers blocked",
            onHomeRecents = viewModel::goHomeRecents
        ) {
            IconButton(onClick = { viewModel.addBookmark(pageTitle, currentUrl) }) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Bookmark page")
            }
            IconButton(
                onClick = {
                    webViewRef?.clearCache(true)
                    webViewRef?.clearHistory()
                    CookieManager.getInstance().removeAllCookies(null)
                    WebStorage.getInstance().deleteAllData()
                    viewModel.logPrivacyEvent("BROWSER_WIPED", "Wiped cookies, cache, storage & history")
                    viewModel.showToast("Session wiped privately")
                },
                modifier = Modifier.testTag("browser_wipe_button")
            ) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = "Wipe browsing session", tint = PrivacyEmerald)
            }
        }

        // URL & Privacy Shield Bar
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = { webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Page Back", modifier = Modifier.size(20.dp))
                    }
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        placeholder = { Text("Search DuckDuckGo or enter URL") },
                        leadingIcon = {
                            Icon(
                                if (currentUrl.startsWith("https://")) Icons.Rounded.Lock else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (currentUrl.startsWith("https://")) PrivacyEmerald else AlertAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateTo(addressInput) }),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_url_input")
                    )
                    IconButton(onClick = { navigateTo(addressInput) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Go", modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Active privacy guard pills
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        AssistChip(
                            onClick = { viewModel.updateSettings { it.copy(blockTrackers = !it.blockTrackers) } },
                            label = { Text(if (st.settings.blockTrackers) "Trackers Blocked" else "Trackers Allowed") }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { viewModel.updateSettings { it.copy(browserJavaScript = !it.browserJavaScript) } },
                            label = { Text(if (st.settings.browserJavaScript) "JS: On" else "JS: Off") }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { viewModel.updateSettings { it.copy(blockThirdPartyCookies = !it.blockThirdPartyCookies) } },
                            label = { Text(if (st.settings.blockThirdPartyCookies) "No 3P Cookies" else "3P Cookies") }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { showBookmarks = !showBookmarks },
                            label = { Text("Bookmarks") }
                        )
                    }
                }
            }
        }

        if (httpWarning) {
            Surface(color = ThreatCrimson.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Unencrypted HTTP connection — enable HTTPS-Only in Settings for maximum protection.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ThreatCrimson,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (loadingProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadingProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = PrivacyEmerald
            )
        }

        if (showBookmarks) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(st.bookmarks) { (title, url) ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { navigateTo(url) },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                url.removePrefix("https://").removePrefix("http://").take(26),
                                style = MaterialTheme.typography.labelSmall,
                                color = PrivacyEmerald
                            )
                        }
                    }
                }
            }
        }

        // Dedicated embedded private WebView (does NOT launch Chrome)
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    settings.javaScriptEnabled = st.settings.browserJavaScript
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = false
                    settings.setGeolocationEnabled(false)
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.userAgentString = "Mozilla/5.0 (Linux; Android 13; ExperimentOS) AppleWebKit/537.36 (KHTML, like Gecko) ShieldWeb/1.4 Mobile Safari/537.36"

                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(this, !st.settings.blockThirdPartyCookies)

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadingProgress = newProgress
                        }
                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            if (!title.isNullOrBlank()) pageTitle = title
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            if (st.settings.blockTrackers) {
                                val urlStr = request?.url?.toString().orEmpty()
                                val matched = TrackerBlocklist.matchedTrackerHost(urlStr)
                                if (matched != null) {
                                    viewModel.recordTrackerBlocked(matched)
                                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                }
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            if (!url.isNullOrBlank()) {
                                currentUrl = url
                                addressInput = url
                                httpWarning = url.startsWith("http://")
                            }
                        }
                    }

                    val headers = if (st.settings.browserDntGpc) {
                        mapOf("DNT" to "1", "Sec-GPC" to "1")
                    } else emptyMap()
                    loadUrl(currentUrl, headers)
                }
            },
            update = { webView ->
                webView.settings.javaScriptEnabled = st.settings.browserJavaScript
                CookieManager.getInstance().setAcceptThirdPartyCookies(webView, !st.settings.blockThirdPartyCookies)
            }
        )
    }
}
