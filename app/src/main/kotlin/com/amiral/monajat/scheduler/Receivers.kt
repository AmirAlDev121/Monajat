package com.amiral.monajat.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.Repo
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Fires at the computed start time and starts the foreground playback service. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Scheduler.ACTION_PLAY) return
        val prayer = Prayer.fromKey(intent.getStringExtra(Scheduler.EXTRA_PRAYER)) ?: return
        val epochDay = intent.getLongExtra(Scheduler.EXTRA_EPOCH_DAY, LocalDate.now().toEpochDay())
        val app = context.applicationContext
        Repo.init(app)

        // Mark first so the reschedule below arms the *next* day instead of this same plan again.
        Repo.markPlayed(prayer, epochDay)

        val svc = Intent(app, PlaybackService::class.java).apply {
            action = PlaybackService.ACTION_PLAY
            putExtra(Scheduler.EXTRA_PRAYER, prayer.key)
            putExtra(Scheduler.EXTRA_EPOCH_DAY, epochDay)
        }
        try {
            ContextCompat.startForegroundService(app, svc)
        } catch (e: Exception) {
            Log.e("MonajatAlarm", "Could not start playback service", e)
        }

        val pending = goAsync()
        Repo.scope.launch {
            try {
                Scheduler.rescheduleAll(app)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Re-arms alarms after reboot, app update, clock/timezone change or exact-alarm permission change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        Repo.init(app)
        val pending = goAsync()
        Repo.scope.launch {
            try {
                Scheduler.rescheduleAll(app)
                RefreshWorker.enqueueNow(app)
            } finally {
                pending.finish()
            }
        }
    }
}
