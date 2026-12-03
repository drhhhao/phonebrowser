package com.phonebrowser.app.proxy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.phonebrowser.app.MainActivity
import com.phonebrowser.app.PhoneBrowserApp

/**
 * Foreground service keeping local multi-port SOCKS5 proxy tunnels & dynamic IP rotation alive
 * while isolated :browser0/:browser1/:browser2 processes are running in foreground/background.
 */
class ProxyEngineService : Service() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                PhoneBrowserApp.instance.proxyManager.stopAllTunnels()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val activeCount = PhoneBrowserApp.instance.proxyManager.snapshot.value.activeTunnels.size
                val notif = buildNotification(activeCount)
                val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
                // Always satisfy Android's foreground-service contract first whenever started via
                // startForegroundService(), then self-stop using startId so a newer queued start
                // command is never cancelled or stripped of foreground status.
                ServiceCompat.startForeground(this, NOTIF_ID, notif, serviceType)
                if (activeCount == 0 && !PhoneBrowserApp.instance.slotManager.shouldKeepProxyServiceAlive()) {
                    if (stopSelfResult(startId)) {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(activeTunnels: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("PhoneBrowser 代理引擎运行中")
            .setContentText("已激活 $activeTunnels 个独立指纹代理隧道 · Kill Switch 保护中")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pending)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "本地动态代理引擎",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持指纹浏览器独立代理隧道与动态 IP 自动轮换在线"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "pb_proxy_engine"
        private const val NOTIF_ID = 4201
        const val ACTION_START = "com.phonebrowser.app.action.START_PROXY"
        const val ACTION_STOP_ALL = "com.phonebrowser.app.action.STOP_PROXY"

        fun ensureStarted(context: Context) {
            val intent = Intent(context, ProxyEngineService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, ProxyEngineService::class.java))
            }
        }

        fun stopAll(context: Context) {
            runCatching {
                PhoneBrowserApp.instance.proxyManager.stopAllTunnels()
            }
            stop(context)
        }
    }
}
