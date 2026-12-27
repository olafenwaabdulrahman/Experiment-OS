package com.example.ui.utilities

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.InstalledWebApp
import com.example.core.WebAppManager
import com.example.ui.theme.PrivacyEmerald
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

private const val VIRTUAL_ORIGIN = "https://app.experiment.local"

/**
 * Sandboxed runner for user-installed ZIP Web Apps (HTML, CSS, JS, React/Vite/Vue builds).
 * Serves extracted files via a strict canonical-path-checked virtual HTTPS origin so ES modules
 * and local assets work seamlessly without insecure file:// cross-origin exposure.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAppRunnerView(
    webApp: InstalledWebApp,
    onBack: () -> Unit,
    onUninstall: () -> Unit
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember(webApp.id) { mutableStateOf(webApp.name) }

    val baseDir = remember(webApp.id) {
        val root = WebAppManager.getAppDir(context, webApp.id)
        if (webApp.baseDirRelative.isBlank()) root else File(root, webApp.baseDirRelative)
    }
    val entryFileName = remember(webApp.id) {
        webApp.entryRelativePath.substringAfterLast('/')
    }
    val canonicalBase = remember(baseDir) { baseDir.canonicalPath }

    DisposableEffect(webApp.id) {
        onDispose {
            try {
                webViewRef?.destroy()
            } catch (_: Exception) {
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    val wv = webViewRef
                    if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close web app")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(pageTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(
                        "Sandboxed Web App • ${webApp.techBadge}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrivacyEmerald
                    )
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload web app")
                }
                IconButton(
                    onClick = onUninstall,
                    modifier = Modifier.testTag("webapp_uninstall_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Uninstall web app")
                }
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }

                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            if (!title.isNullOrBlank()) pageTitle = title.take(40)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val url = request?.url ?: return null
                            if (url.host != "app.experiment.local") {
                                return super.shouldInterceptRequest(view, request)
                            }
                            val reqPath = (url.path ?: "/").trimStart('/').ifBlank { entryFileName }
                            if (reqPath.contains("..")) {
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    403,
                                    "Forbidden",
                                    emptyMap(),
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            val candidate = File(baseDir, reqPath)
                            val target = when {
                                candidate.exists() && candidate.isFile &&
                                    candidate.canonicalPath.startsWith("$canonicalBase${File.separator}") -> candidate
                                // SPA fallback (React/Vue Router) for extension-less routes
                                !reqPath.contains('.') -> File(baseDir, entryFileName)
                                else -> null
                            }
                            return if (target != null && target.exists() && target.isFile &&
                                target.canonicalPath.startsWith(canonicalBase)
                            ) {
                                try {
                                    WebResourceResponse(
                                        WebAppManager.mimeTypeForPath(target.name),
                                        "UTF-8",
                                        FileInputStream(target)
                                    )
                                } catch (_: Exception) {
                                    null
                                }
                            } else {
                                WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    404,
                                    "Not Found",
                                    emptyMap(),
                                    ByteArrayInputStream("Asset not found".toByteArray())
                                )
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri: Uri = request?.url ?: return false
                            return uri.host != "app.experiment.local" && uri.scheme !in setOf("https", "http")
                        }
                    }
                    loadUrl("$VIRTUAL_ORIGIN/$entryFileName")
                    webViewRef = this
                }
            }
        )
    }
}
