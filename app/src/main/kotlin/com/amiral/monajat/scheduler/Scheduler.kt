package com.amiral.monajat.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.Repo
import com.amiral.monajat.domain.Jalali
import com.amiral.monajat.domain.Plan
import com.amiral.monajat.domain.Planner
import java.time.ZoneId

object Scheduler {

    private const val TAG = "MonajatScheduler"
    const val ACTION_PLAY = "com.amiral.monajat.action.PLAY"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_EPOCH_DAY = "epochDay"

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    private fun pendingIntent(context: Context, prayer: Prayer, epochDay: Long?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_PLAY
            putExtra(EXTRA_PRAYER, prayer.key)
            if (epochDay != null) putExtra(EXTRA_EPOCH_DAY, epochDay)
        }
        return PendingIntent.getBroadcast(
            context,
            100 + prayer.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * Recomputes the next playback for every prayer and (re)arms one alarm per prayer.
     * Cheap and idempotent: call it after any change, on boot, on time change and after each playback.
     */
    @Synchronized
    fun rescheduleAll(context: Context) {
        val ctx = context.applicationContext
        Repo.init(ctx)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val settings = Repo.settings.value
        val sections = Repo.sections.value
        val cityId = settings.activeCityId
        val exact = canScheduleExact(ctx)
        val plans = ArrayList<Plan>()

        for (prayer in Prayer.entries) {
            // Cancel with the same (action, component, requestCode) identity; extras do not matter for matching.
            am.cancel(pendingIntent(ctx, prayer, null))

            val cfg = sections[prayer] ?: continue
            val plan = Planner.nextPlan(
                prayer = prayer,
                cfg = cfg,
                defaultGapSec = settings.defaultGapSec,
                nowMillis = now,
                zone = zone,
                alreadyPlayedEpochDay = Repo.lastPlayed(prayer),
            ) { date -> Repo.timesFor(cityId, Jalali.fromGregorian(date)) } ?: continue

            val trigger = maxOf(plan.startMillis(zone), now + 500L)
            val pi = pendingIntent(ctx, prayer, plan.date.toEpochDay())
            try {
                if (exact) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm denied, falling back to inexact", e)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
            plans.add(plan)
        }
        Repo.publishUpcoming(plans.sortedBy { it.startMillis(zone) })
    }
}
