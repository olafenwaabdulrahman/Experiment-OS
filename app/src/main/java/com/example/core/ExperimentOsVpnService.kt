package com.example.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

data class VpnRuntimeState(
    val running: Boolean = false,
    val upstreamDnsIp: String = "1.1.1.1",
    val dnsQueriesInspected: Int = 0,
    val trackersBlocked: Int = 0,
    val lastBlockedDomain: String? = null
)

class ExperimentOsVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.example.vpn.START"
        const val ACTION_STOP = "com.example.vpn.STOP"
        const val EXTRA_DNS_IP = "extra_dns_ip"
        private const val TAG = "ShieldVpn"
        private const val NOTIFICATION_ID = 4401
        private const val CHANNEL_ID = "experiment_os_vpn"
        private const val TUN_ADDRESS = "10.8.0.2"
        private const val VIRTUAL_DNS = "10.8.0.1"

        private val _vpnState = MutableStateFlow(VpnRuntimeState())
        val vpnState: StateFlow<VpnRuntimeState> = _vpnState.asStateFlow()
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var workerThread: Thread? = null
    private val isRunning = AtomicBoolean(false)
    private var upstreamDnsIp = "1.1.1.1"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            stopSelf()
            return START_NOT_STICKY
        }
        val requestedDns = intent?.getStringExtra(EXTRA_DNS_IP)
        if (!requestedDns.isNullOrBlank()) {
            upstreamDnsIp = requestedDns
        }
        if (!isRunning.get()) {
            startVpn()
        }
        return START_STICKY
    }

    private fun startVpn() {
        try {
            ensureNotificationChannel()
            val openIntent = Intent(this, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(getString(R.string.vpn_notification_title))
                .setContentText("Filtering DNS trackers locally • Upstream $upstreamDnsIp")
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            val builder = Builder()
                .setSession("Experiment OS Shield VPN")
                .setMtu(1500)
                .addAddress(TUN_ADDRESS, 32)
                .addDnsServer(VIRTUAL_DNS)
                .addRoute(VIRTUAL_DNS, 32)
                .setBlocking(true)

            vpnInterface = builder.establish() ?: run {
                Log.e(TAG, "VpnService.Builder.establish() returned null")
                stopSelf()
                return
            }

            isRunning.set(true)
            _vpnState.update {
                it.copy(running = true, upstreamDnsIp = upstreamDnsIp)
            }

            workerThread = Thread(::runDnsLoop, "ShieldVpnWorker").apply { start() }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start local DNS VPN", e)
            stopVpn()
            stopSelf()
        }
    }

    private fun runDnsLoop() {
        val pfd = vpnInterface ?: return
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val packetBuf = ByteArray(32767)

        try {
            while (isRunning.get()) {
                val len = input.read(packetBuf)
                if (len <= 0) continue
                if (len < 28) continue
                // Only handle IPv4 UDP packets to port 53
                val version = (packetBuf[0].toInt() shr 4) and 0x0F
                if (version != 4) continue
                val ihl = (packetBuf[0].toInt() and 0x0F) * 4
                val protocol = packetBuf[9].toInt() and 0xFF
                if (protocol != 17 || len < ihl + 8) continue

                val dstPort = ((packetBuf[ihl + 2].toInt() and 0xFF) shl 8) or
                    (packetBuf[ihl + 3].toInt() and 0xFF)
                if (dstPort != 53) continue

                val srcPort = ((packetBuf[ihl].toInt() and 0xFF) shl 8) or
                    (packetBuf[ihl + 1].toInt() and 0xFF)
                val dnsOffset = ihl + 8
                val dnsLen = len - dnsOffset
                if (dnsLen < 12) continue

                val dnsPayload = packetBuf.copyOfRange(dnsOffset, dnsOffset + dnsLen)
                val queriedDomain = parseDnsQueryDomain(dnsPayload)

                val blockedHost = if (queriedDomain != null) {
                    TrackerBlocklist.matchedTrackerHost("https://$queriedDomain")
                } else null

                val dnsResponse: ByteArray = if (blockedHost != null) {
                    _vpnState.update {
                        it.copy(
                            dnsQueriesInspected = it.dnsQueriesInspected + 1,
                            trackersBlocked = it.trackersBlocked + 1,
                            lastBlockedDomain = blockedHost
                        )
                    }
                    buildNxDomainResponse(dnsPayload)
                } else {
                    _vpnState.update { it.copy(dnsQueriesInspected = it.dnsQueriesInspected + 1) }
                    forwardDnsUpstream(dnsPayload) ?: continue
                }

                // Swap source/dest IPv4 addresses and ports for reply
                val srcIp = packetBuf.copyOfRange(12, 16)
                val dstIp = packetBuf.copyOfRange(16, 20)
                val replyPacket = buildIpv4UdpPacket(dstIp, srcIp, 53, srcPort, dnsResponse)
                output.write(replyPacket)
            }
        } catch (e: Exception) {
            if (isRunning.get()) {
                Log.w(TAG, "VPN loop exited: ${e.message}")
            }
        } finally {
            try { input.close() } catch (_: Exception) {}
            try { output.close() } catch (_: Exception) {}
        }
    }

    private fun forwardDnsUpstream(query: ByteArray): ByteArray? {
        return try {
            DatagramSocket().use { socket ->
                protect(socket)
                socket.soTimeout = 3000
                val upstreamAddr = InetAddress.getByName(upstreamDnsIp)
                socket.send(DatagramPacket(query, query.size, upstreamAddr, 53))
                val respBuf = ByteArray(4096)
                val respPacket = DatagramPacket(respBuf, respBuf.size)
                socket.receive(respPacket)
                respBuf.copyOfRange(0, respPacket.length)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Upstream DNS forward failed: ${e.message}")
            null
        }
    }

    private fun parseDnsQueryDomain(dns: ByteArray): String? {
        return try {
            var idx = 12
            val labels = mutableListOf<String>()
            while (idx < dns.size) {
                val labelLen = dns[idx].toInt() and 0xFF
                if (labelLen == 0) break
                if (idx + 1 + labelLen > dns.size) return null
                labels.add(String(dns, idx + 1, labelLen, Charsets.US_ASCII))
                idx += 1 + labelLen
            }
            if (labels.isEmpty()) null else labels.joinToString(".")
        } catch (_: Exception) {
            null
        }
    }

    private fun buildNxDomainResponse(query: ByteArray): ByteArray {
        val resp = query.copyOf()
        if (resp.size >= 12) {
            // QR=1 (response), RD preserved, RA=1, RCODE=3 (NXDOMAIN)
            resp[2] = ((resp[2].toInt() or 0x80) and 0xFF).toByte()
            resp[3] = 0x83.toByte()
            resp[6] = 0; resp[7] = 0 // ANCOUNT = 0
        }
        return resp
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val buf = ByteBuffer.allocate(totalLen)
        // IPv4 header
        buf.put(0x45.toByte())
        buf.put(0)
        buf.putShort(totalLen.toShort())
        buf.putShort(0)
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(17.toByte()) // UDP
        buf.putShort(0) // checksum placeholder
        buf.put(srcIp)
        buf.put(dstIp)
        // Compute IPv4 header checksum
        val arr = buf.array()
        var sum = 0
        for (i in 0 until 20 step 2) {
            sum += ((arr[i].toInt() and 0xFF) shl 8) or (arr[i + 1].toInt() and 0xFF)
        }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        val csum = sum.inv() and 0xFFFF
        arr[10] = (csum shr 8).toByte()
        arr[11] = (csum and 0xFF).toByte()

        // UDP header
        buf.position(20)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort((8 + payload.size).toShort())
        buf.putShort(0) // UDP checksum optional on IPv4
        buf.put(payload)
        return arr
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            nm?.createNotificationChannel(ch)
        }
    }

    private fun stopVpn() {
        isRunning.set(false)
        try { vpnInterface?.close() } catch (_: Exception) {}
        vpnInterface = null
        workerThread?.interrupt()
        workerThread = null
        _vpnState.update { it.copy(running = false) }
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }
}
