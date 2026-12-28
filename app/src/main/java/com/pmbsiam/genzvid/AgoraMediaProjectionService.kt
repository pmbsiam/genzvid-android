package com.pmbsiam.genzvid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

class AgoraMediaProjectionService:Service() {
    override fun onCreate() {
        super.onCreate()
        val manager=getSystemService(NotificationManager::class.java)
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID,"Screen sharing",NotificationManager.IMPORTANCE_LOW)
                    .apply { description="Shown while GEN Z VID shares your screen in a live room." }
            )
        }
    }

    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        val notification=if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) {
            Notification.Builder(this,CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("GEN Z VID screen sharing")
                .setContentText("Your screen is being shared with the active room.")
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("GEN Z VID screen sharing")
                .setContentText("Your screen is being shared with the active room.")
                .setOngoing(true)
                .build()
        }
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIFICATION_ID,notification)
        return START_NOT_STICKY
    }

    override fun onBind(intent:Intent?):IBinder?=null

    companion object {
        private const val CHANNEL_ID="genzvid_screen_share"
        private const val NOTIFICATION_ID=7312
    }
}
