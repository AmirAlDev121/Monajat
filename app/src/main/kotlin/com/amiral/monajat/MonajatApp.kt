package com.amiral.monajat

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.amiral.monajat.data.Repo
import com.amiral.monajat.scheduler.RefreshWorker

class MonajatApp : Application() {

    companion object {
        const val CHANNEL_PLAYBACK = "monajat_playback"
    }

    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PLAYBACK, "پخش مناجات", NotificationManager.IMPORTANCE_LOW).apply {
                description = "اعلان هنگام پخش مناجات پیش از اذان"
                setShowBadge(false)
            },
        )
        RefreshWorker.enqueuePeriodic(this)
    }
}
