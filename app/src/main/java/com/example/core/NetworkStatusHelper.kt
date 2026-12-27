package com.example.core

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings

data class NetworkSnapshot(
    val wifiEnabled: Boolean = false,
    val wifiConnected: Boolean = false,
    val cellularConnected: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val airplaneModeOn: Boolean = false,
    val vpnConnected: Boolean = false
)

object NetworkStatusHelper {
    fun readSnapshot(context: Context): NetworkSnapshot {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellularConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val vpnConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

        val wifiEnabled = try {
            val wm = context.applicationContext.getSystemService(WifiManager::class.java)
            wm?.isWifiEnabled == true
        } catch (_: Exception) {
            wifiConnected
        }

        val bluetoothEnabled = try {
            val bm = context.getSystemService(BluetoothManager::class.java)
            bm?.adapter?.isEnabled == true
        } catch (_: Exception) {
            false
        }

        val airplane = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        } catch (_: Exception) {
            false
        }

        return NetworkSnapshot(
            wifiEnabled = wifiEnabled,
            wifiConnected = wifiConnected,
            cellularConnected = cellularConnected,
            bluetoothEnabled = bluetoothEnabled,
            airplaneModeOn = airplane,
            vpnConnected = vpnConnected
        )
    }

    fun openInternetPanel(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
        launchSafe(context, intent, Intent(Settings.ACTION_SETTINGS))
    }

    fun openWifiPanel(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
        launchSafe(context, intent, Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    fun openBluetoothSettings(context: Context) {
        launchSafe(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    }

    fun openAirplaneSettings(context: Context) {
        launchSafe(context, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    }

    fun openVolumePanel(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_VOLUME)
        } else {
            Intent(Settings.ACTION_SOUND_SETTINGS)
        }
        launchSafe(context, intent, Intent(Settings.ACTION_SOUND_SETTINGS))
    }

    private fun launchSafe(context: Context, primary: Intent, fallback: Intent) {
        try {
            primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(primary)
        } catch (_: Exception) {
            try {
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallback)
            } catch (_: Exception) {
            }
        }
    }
}
