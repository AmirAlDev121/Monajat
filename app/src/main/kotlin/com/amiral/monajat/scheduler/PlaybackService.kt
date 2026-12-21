package com.amiral.monajat.scheduler

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.amiral.monajat.MainActivity
import com.amiral.monajat.MonajatApp
import com.amiral.monajat.data.AudioItem
import com.amiral.monajat.data.Prayer
import com.amiral.monajat.data.Repo
import com.amiral.monajat.domain.Planner
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Foreground service that plays the chosen monajat file and stops itself when it ends. */
class PlaybackService : Service() {

    companion object {
        const val ACTION_PLAY = "com.amiral.monajat.action.SERVICE_PLAY"
        const val ACTION_STOP = "com.amiral.monajat.action.SERVICE_STOP"
        private const val NOTIFICATION_ID = 42
        private const val TAG = "MonajatPlayback"
    }

    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var volumeJob: Job? = null
    private var raisedAlarm = false
    private val audioManager: AudioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> stopPlayback()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> runCatching { player?.pause() }
            AudioManager.AUDIOFOCUS_GAIN -> runCatching { player?.start() }
            else -> Unit
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopPlayback()
            return START_NOT_STICKY
        }

        // A foreground service must call startForeground quickly after being started.
        showForeground(buildNotification("در حال آماده‌سازی…"))

        val prayer = Prayer.fromKey(intent?.getStringExtra(Scheduler.EXTRA_PRAYER))
        if (prayer == null) {
            stopPlayback()
            return START_NOT_STICKY
        }
        Repo.init(applicationContext)
        val epochDay = intent?.getLongExtra(Scheduler.EXTRA_EPOCH_DAY, LocalDate.now().toEpochDay())
            ?: LocalDate.now().toEpochDay()
        val cfg = Repo.sections.value[prayer]
        val file = cfg?.let { Planner.pickFile(prayer, it, LocalDate.ofEpochDay(epochDay)) }
        if (file == null) {
            stopPlayback()
            return START_NOT_STICKY
        }
        startPlayback(prayer, file)
        return START_NOT_STICKY
    }

    private fun playbackAttributes(useAlarm: Boolean): AudioAttributes = AudioAttributes.Builder()
        // ALARM: not muted by silent/vibrate mode, own volume stream. MEDIA: follows the media volume and silent mode.
        .setUsage(if (useAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private fun startPlayback(prayer: Prayer, file: AudioItem) {
        releasePlayer()
        val settings = Repo.settings.value
        val attrs = playbackAttributes(settings.useAlarmStream)
        if (settings.useAlarmStream) {
            AlarmVolume.raise(applicationContext)
            raisedAlarm = true
        }
        requestFocus(attrs)
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(attrs)
            mp.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setDataSource(applicationContext, Uri.parse(file.uri))
            applyVolume(mp, settings.volumePercent)
            mp.setOnPreparedListener { prepared ->
                applyVolume(prepared, Repo.settings.value.volumePercent)
                prepared.start()
                showForeground(buildNotification("${prayer.shortTitle}: ${file.name}"))
            }
            mp.setOnCompletionListener { stopPlayback() }
            mp.setOnErrorListener { _, what, extra ->
                Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                stopPlayback()
                true
            }
            player = mp
            mp.prepareAsync()
            // Follow the volume slider live while playing.
            volumeJob?.cancel()
            volumeJob = Repo.scope.launch {
                Repo.settings.collect { st -> player?.let { applyVolume(it, st.volumePercent) } }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not play ${file.name}", e)
            runCatching { mp.release() }
            player = null
            stopPlayback()
        }
    }

    private fun applyVolume(mp: MediaPlayer, percent: Int) {
        val g = AlarmVolume.gain(percent)
        runCatching { mp.setVolume(g, g) }
    }

    private fun requestFocus(attrs: AudioAttributes) {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        audioManager.requestAudioFocus(req)
        focusRequest = req
    }

    private fun releasePlayer() {
        player?.let { p ->
            runCatching { p.setOnCompletionListener(null) }
            runCatching { p.setOnErrorListener(null) }
            runCatching { if (p.isPlaying) p.stop() }
            runCatching { p.release() }
        }
        player = null
    }

    private fun restoreSystemVolume() {
        volumeJob?.cancel()
        volumeJob = null
        if (raisedAlarm) {
            AlarmVolume.restore(applicationContext)
            raisedAlarm = false
        }
    }

    private fun stopPlayback() {
        releasePlayer()
        restoreSystemVolume()
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        focusRequest = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        // Arm the next day's alarm (idempotent; the receiver already did it, this covers manual stops).
        val app = applicationContext
        Repo.scope.launch { Scheduler.rescheduleAll(app) }
    }

    private fun showForeground(notification: Notification) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    private fun buildNotification(text: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, PlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, MonajatApp.CHANNEL_PLAYBACK)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("مناجات")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setContentIntent(openIntent)
            .addAction(0, "توقف", stopIntent)
            .build()
    }

    override fun onDestroy() {
        releasePlayer()
        restoreSystemVolume()
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        super.onDestroy()
    }
}
