package com.amdroid.qure

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.content.pm.ServiceInfo
import java.io.FileInputStream
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Local VPN sink for explicitly selected IPv4 CIDRs.
 * Only matching destinations are routed into this interface and dropped.
 * Other traffic stays on Android's normal network path.
 */
class NetworkFilterVpnService : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null
    private var packetWorker: ExecutorService? = null
    private val audit by lazy { InternalAuditLog(applicationContext) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopFiltering("User stopped VPN filtering")
            return START_NOT_STICKY
        }
        val cidrs = intent?.getStringArrayListExtra(EXTRA_CIDRS).orEmpty()
        startForegroundCompat()
        return try {
            establishFilter(cidrs)
            START_STICKY
        } catch (e: Exception) {
            audit.append("vpn_start_failed", e.message ?: "Could not establish VPN filter")
            stopFiltering("VPN setup failed")
            START_NOT_STICKY
        }
    }

    private fun establishFilter(cidrs: List<String>) {
        require(cidrs.isNotEmpty()) { "Add at least one IPv4 CIDR range to block." }
        val normalized = cidrs.map { normalizeIpv4Cidr(it) }.distinct()
        tunnel?.close()
        val builder = Builder()
            .setSession("Qure Network Filter")
            .setMtu(1500)
            .addAddress("10.255.255.1", 32)
        normalized.forEach { cidr ->
            val (network, prefix) = cidr.split("/")
            builder.addRoute(network, prefix.toInt())
        }
        tunnel = builder.establish() ?: error("Android did not establish the VPN interface.")
        isRunning = true
        audit.append("vpn_filter_started", "Blocked IPv4 destinations: ${normalized.joinToString(", ")}")
        packetWorker?.shutdownNow()
        packetWorker = Executors.newSingleThreadExecutor().also { executor ->
            val descriptor = tunnel ?: return@also
            executor.execute {
                try {
                    FileInputStream(descriptor.fileDescriptor).use { input ->
                        val packet = ByteArray(32767)
                        while (!Thread.currentThread().isInterrupted && input.read(packet) >= 0) {
                            // Intentionally discard packets routed here for blocked CIDRs.
                        }
                    }
                } catch (_: Exception) {
                    // Closing the VPN descriptor during stop/revoke ends the reader.
                }
            }
        }
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Qure network filtering", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Qure network filter")
            .setContentText("Blocking only the IPv4 ranges you selected")
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopFiltering(reason: String) {
        isRunning = false
        packetWorker?.shutdownNow()
        packetWorker = null
        runCatching { tunnel?.close() }
        tunnel = null
        audit.append("vpn_filter_stopped", reason)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopFiltering("Android revoked VPN authorization")
        super.onRevoke()
    }

    override fun onDestroy() {
        isRunning = false
        packetWorker?.shutdownNow()
        runCatching { tunnel?.close() }
        tunnel = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.amdroid.qure.vpn.START"
        const val ACTION_STOP = "com.amdroid.qure.vpn.STOP"
        const val EXTRA_CIDRS = "blocked_ipv4_cidrs"
        private const val CHANNEL_ID = "sentinel_vpn_filter"
        private const val NOTIFICATION_ID = 4201
        @Volatile var isRunning: Boolean = false
            private set

        private fun normalizeIpv4Cidr(value: String): String {
            val parts = value.trim().split("/")
            require(parts.size == 2) { "Use IPv4 CIDR notation, for example 198.51.100.0/24." }
            val octets = parts[0].split(".")
            require(octets.size == 4 && octets.all { it.isNotEmpty() && it.all(Char::isDigit) }) {
                "Only dotted-decimal IPv4 addresses are supported."
            }
            val bytes = octets.map { it.toIntOrNull()?.takeIf { n -> n in 0..255 }
                ?: throw IllegalArgumentException("Invalid IPv4 address.") }.toIntArray()
            val prefix = parts[1].toIntOrNull()?.takeIf { it in 8..32 }
                ?: throw IllegalArgumentException("Prefix must be between /8 and /32; /0 is not allowed.")
            val network = ByteArray(4)
            for (i in 0..3) {
                val bits = (prefix - i * 8).coerceIn(0, 8)
                val mask = if (bits == 0) 0 else (0xFF shl (8 - bits)) and 0xFF
                network[i] = (bytes[i] and mask).toByte()
            }
            val address = InetAddress.getByAddress(network).hostAddress
            return "$address/$prefix"
        }
    }
}
