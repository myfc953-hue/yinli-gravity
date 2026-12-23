package com.shuangxingguidao.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import com.shuangxingguidao.game.R
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.data.AppSettings

/** Original synthesized audio; no network, no vibration. */
class OrbitAudio(context: Context) {
    private val app = context.applicationContext
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private var music: MediaPlayer? = null
    private var appActive = false
    private var musicOn = true
    private var sfxOn = true
    private var musicVolume = 0.38f
    private var sfxVolume = 0.75f
    private val soundIds = HashMap<String, Int>()
    private val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var hasFocus = false
    private var focusRequest: AudioFocusRequest? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasFocus = false
                music?.let { if (it.isPlaying) it.pause() }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (appActive && musicOn) startMusic()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> music?.setVolume(musicVolume * 0.35f, musicVolume * 0.35f)
        }
    }

    init {
        soundIds["click"] = soundPool.load(app, R.raw.sfx_click, 1)
        soundIds["place"] = soundPool.load(app, R.raw.sfx_place, 1)
        soundIds["move"] = soundPool.load(app, R.raw.sfx_move, 1)
        soundIds["launch"] = soundPool.load(app, R.raw.sfx_launch, 1)
        soundIds["recycle"] = soundPool.load(app, R.raw.sfx_recycle, 1)
        soundIds["win"] = soundPool.load(app, R.raw.sfx_win, 1)
        soundIds["invalid"] = soundPool.load(app, R.raw.sfx_invalid, 1)
        try {
            music = MediaPlayer.create(
                app, R.raw.ambient_loop,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                0,
            )?.apply {
                isLooping = true
                setVolume(musicVolume, musicVolume)
                setOnErrorListener { _, _, _ -> true }
            }
        } catch (e: Exception) {
            music = null
        }
    }

    fun update(settings: AppSettings, dev: DevConfig) {
        musicOn = settings.musicOn
        sfxOn = settings.sfxOn
        musicVolume = dev.musicVolume.toFloat().coerceIn(0f, 1f)
        sfxVolume = dev.sfxVolume.toFloat().coerceIn(0f, 1f)
        music?.setVolume(musicVolume, musicVolume)
        if (appActive && musicOn) {
            ensureFocus()
            startMusic()
        } else {
            music?.let { if (it.isPlaying) it.pause() }
        }
    }

    fun onResume() {
        appActive = true
        if (musicOn) {
            ensureFocus()
            startMusic()
        }
    }

    fun onPause() {
        appActive = false
        music?.let { if (it.isPlaying) it.pause() }
    }

    fun onDestroy() {
        soundPool.release()
        music?.release()
        music = null
        abortFocus()
    }

    fun play(name: String) {
        if (!appActive || !sfxOn) return
        val id = soundIds[name] ?: return
        try {
            soundPool.play(id, sfxVolume, sfxVolume, 1, 0, 1f)
        } catch (_: Exception) {}
    }

    private fun ensureFocus() {
        if (hasFocus) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            hasFocus = audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            hasFocus = audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abortFocus() {
        if (!hasFocus) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusListener)
        }
        hasFocus = false
    }

    private fun startMusic() {
        val player = music ?: return
        if (!appActive || !musicOn) return
        try {
            player.setVolume(musicVolume, musicVolume)
            if (!player.isPlaying) player.start()
        } catch (_: Exception) {}
    }
}

object AudioHub {
    private var engine: OrbitAudio? = null
    fun init(context: Context) { if (engine == null) engine = OrbitAudio(context) }
    fun update(settings: AppSettings, dev: DevConfig) { engine?.update(settings, dev) }
    fun onResume() { engine?.onResume() }
    fun onPause() { engine?.onPause() }
    fun onDestroy() { engine?.onDestroy(); engine = null }
    fun play(name: String) { engine?.play(name) }
}
