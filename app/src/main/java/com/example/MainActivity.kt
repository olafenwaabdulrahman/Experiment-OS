package com.example

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.ExperimentOsBackBarService
import com.example.core.OsCrashGuard
import com.example.core.configureAppCheck
import com.example.ui.ExperimentOsShell
import com.example.ui.theme.ExperimentOsTheme
import com.example.ui.theme.OsCornerStyle
import com.example.ui.theme.OsThemePalette
import com.example.viewmodel.ExperimentOsViewModel

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_SHADE = "com.example.extra.OPEN_SHADE"
    }

    private var keepBarsHidden: Boolean = true
    private val pendingOpenShadeNonce = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Production local crash guard (zero telemetry upload)
        OsCrashGuard.install(this)

        // Step 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        if (intent?.getBooleanExtra(EXTRA_OPEN_SHADE, false) == true) {
            pendingOpenShadeNonce.value += 1
        }

        // Step 2: True edge-to-edge layout
        enableEdgeToEdge()

        setContent {
            val osViewModel: ExperimentOsViewModel = viewModel()
            val uiState by osViewModel.state.collectAsState()
            val shadeNonce by pendingOpenShadeNonce.collectAsState()

            LaunchedEffect(shadeNonce) {
                if (shadeNonce > 0) {
                    osViewModel.setShadeOpen(true)
                }
            }

            val vpnPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    osViewModel.startShieldVpnAfterPermission()
                } else {
                    osViewModel.showToast("VPN permission declined")
                }
            }

            // Trigger real Android VpnService permission consent when user/Ria requests VPN start
            LaunchedEffect(uiState.pendingVpnStartNonce) {
                if (uiState.pendingVpnStartNonce > 0) {
                    val prepareIntent = try {
                        VpnService.prepare(this@MainActivity)
                    } catch (_: Exception) {
                        null
                    }
                    if (prepareIntent != null) {
                        vpnPermissionLauncher.launch(prepareIntent)
                    } else {
                        osViewModel.startShieldVpnAfterPermission()
                    }
                }
            }

            // Hide or show Android status and navigation bars via Sticky Immersive Mode
            LaunchedEffect(uiState.settings.immersiveBarsHidden) {
                keepBarsHidden = uiState.settings.immersiveBarsHidden
                applySystemBarsMode(uiState.settings.immersiveBarsHidden)
            }

            // Dynamically apply FLAG_SECURE when user enables screenshot protection in Privacy Dashboard
            LaunchedEffect(uiState.settings.screenshotProtection) {
                if (uiState.settings.screenshotProtection) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            ExperimentOsTheme(
                palette = OsThemePalette.fromId(uiState.settings.paletteId),
                darkTheme = uiState.settings.darkTheme,
                cornerStyle = OsCornerStyle.fromId(uiState.settings.cornerStyleId)
            ) {
                ExperimentOsShell(viewModel = osViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SHADE, false)) {
            pendingOpenShadeNonce.value += 1
        }
    }

    override fun onResume() {
        super.onResume()
        ExperimentOsBackBarService.hide(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && keepBarsHidden) {
            applySystemBarsMode(true)
        }
    }

    private fun applySystemBarsMode(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
