package com.amiral.monajat.scheduler

import android.content.Context
import android.media.AudioManager
import com.amiral.monajat.data.Repo

/**
 * Playback uses the ALARM stream so silent/vibrate mode and a low *media* volume do not matter. The alarm stream has its
 * own system volume, so for the duration of a playback it is raised to maximum and the app applies the user's chosen
 * level as player gain instead. The user's original alarm volume is remembered on disk and restored afterwards
 * (also at the next app start if the process was killed mid-playback), so their morning alarm clock is not left loud.
 */
object AlarmVolume {

    fun raise(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // Never overwrite an existing backup: after a crash the current value is our own maximum, not the user's.
        if (Repo.alarmVolumeBackup() == null) Repo.setAlarmVolumeBackup(am.getStreamVolume(AudioManager.STREAM_ALARM))
        runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
    }

    fun restore(context: Context) {
        val saved = Repo.alarmVolumeBackup() ?: return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0) }
        Repo.setAlarmVolumeBackup(null)
    }

    /** Percent (0..100) -> player gain (0..1). Quadratic so the slider feels roughly linear to the ear. */
    fun gain(percent: Int): Float {
        val x = percent.coerceIn(0, 100) / 100f
        return x * x
    }
}
