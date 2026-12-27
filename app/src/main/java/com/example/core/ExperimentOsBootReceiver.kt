package com.example.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Starts configured Experiment OS background shield services on device boot.
 * Direct-boot aware and respects user's "Start at Boot" preference.
 * When Experiment OS is set as the Default Home Launcher, Android natively boots directly into it.
 */
class ExperimentOsBootReceiver : BroadcastReceiver() {
    companion object {
        const val PREFS_NAME = "experiment_os_boot_prefs"
        const val KEY_START_AT_BOOT = "start_at_boot"
        const val KEY_VPN_AUTOSTART = "vpn_autostart"
        const val KEY_DNS_IP = "dns_ip"
        private const val CHANNEL_ID = "experiment_os_boot"
        private const val NOTIF_ID = 4409

        fun syncPrefs(context: Context, startAtBoot: Boolean, vpnAutostart: Boolean, dnsIp: String) {
            val storageCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context.createDeviceProtectedStorageContext()
            } else context
            storageCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_START_AT_BOOT, startAtBoot)
                .putBoolean(KEY_VPN_AUTOSTART, vpnAutostart)
                .putString(KEY_DNS_IP, dnsIp)
                .apply()
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) return

        val storageCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else context
        val prefs = storageCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_START_AT_BOOT, true)) return

        // On unlocked boot, auto-restore Shield VPN if user consented earlier
        if (action == Intent.ACTION_BOOT_COMPLETED && prefs.getBoolean(KEY_VPN_AUTOSTART, true)) {
            val alreadyGranted = try { VpnService.prepare(context) == null } catch (_: Exception) { false }
            if (alreadyGranted) {
                try {
                    val vpnIntent = Intent(context, ExperimentOsVpnService::class.java).apply {
                        this.action = ExperimentOsVpnService.ACTION_START
                        putExtra(ExperimentOsVpnService.EXTRA_DNS_IP, prefs.getString(KEY_DNS_IP, "1.1.1.1"))
                    }
                    ContextCompat.startForegroundService(context, vpnIntent)
                } catch (_: Exception) {
                }
            }
        }

        // Post ready notification with instant tap-to-open action (safe under Android 10+ BAL rules)
        try {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.boot_notification_channel),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val openIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = PendingIntent.getActivity(
                context,
                4409,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(context.getString(R.string.boot_notification_title))
                .setContentText("Privacy shields restored after boot. Tap to enter Experiment OS.")
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(NOTIF_ID, notif)
        } catch (_: Exception) {
        }
    }
}
