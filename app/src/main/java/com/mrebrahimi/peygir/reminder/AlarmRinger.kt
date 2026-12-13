package com.mrebrahimi.peygir.reminder

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object AlarmRinger {
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var modeChangedListener: Any? = null
    private var sessionId: Long = 0L

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> stop()
        }
    }

    fun isCallOrRingtoneActive(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        return isCallOrRingtoneMode(manager.mode)
    }

    private fun isCallOrRingtoneMode(mode: Int): Boolean {
        if (mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
        ) {
            return true
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            mode == AudioManager.MODE_CALL_SCREENING
    }

    @Synchronized
    fun start(context: Context) {
        stop()
        val appCtx = context.applicationContext
        val manager = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (manager != null && isCallOrRingtoneMode(manager.mode)) {
            return
        }

        val currentSession = sessionId
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (manager != null) {
            audioManager = manager
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(alarmAttrs)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            val focusResult = runCatching { manager.requestAudioFocus(request) }
                .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
            if (focusResult == AudioManager.AUDIOFOCUS_REQUEST_FAILED) {
                audioManager = null
                return
            }
            focusRequest = request

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val listener = AudioManager.OnModeChangedListener { mode ->
                    if (isCallOrRingtoneMode(mode)) {
                        stop()
                    }
                }
                modeChangedListener = listener
                runCatching { manager.addOnModeChangedListener(appCtx.mainExecutor, listener) }
            }
        }

        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(alarmAttrs)
                    setDataSource(appCtx, uri)
                    isLooping = true
                    setOnPreparedListener { mp ->
                        synchronized(this@AlarmRinger) {
                            if (sessionId == currentSession && mediaPlayer === mp) {
                                runCatching { mp.start() }
                            } else {
                                runCatching { mp.release() }
                            }
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        stop()
                        true
                    }
                    prepareAsync()
                }
            }
        }

        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0L, 700L, 400L, 700L, 400L)
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    @Synchronized
    fun stop() {
        sessionId++

        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        mediaPlayer = null

        runCatching {
            vibrator?.cancel()
        }
        vibrator = null

        val manager = audioManager
        if (manager != null) {
            focusRequest?.let { req ->
                runCatching { manager.abandonAudioFocusRequest(req) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (modeChangedListener as? AudioManager.OnModeChangedListener)?.let { listener ->
                    runCatching { manager.removeOnModeChangedListener(listener) }
                }
            }
        }
        focusRequest = null
        modeChangedListener = null
        audioManager = null
    }
}