package com.local.habitgrid.art

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.local.habitgrid.R
import com.local.habitgrid.data.Repo

/** Short UI sounds by Kenney (CC0). They follow the phone's silent mode. */
enum class Sound(val res: Int) {
    CHECK(R.raw.sfx_check), UNCHECK(R.raw.sfx_uncheck), TAP(R.raw.sfx_tap), OPEN(R.raw.sfx_open),
    CLOSE(R.raw.sfx_close), ON(R.raw.sfx_on), OFF(R.raw.sfx_off), DONE(R.raw.sfx_done)
}

object Sfx {
    private var pool: SoundPool? = null
    private val ids = HashMap<Sound, Int>()

    @Synchronized
    fun init(c: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).build()
        Sound.entries.forEach { ids[it] = p.load(c.applicationContext, it.res, 1) }
        pool = p
    }

    fun play(s: Sound) {
        if (!Repo.state.value.settings.sound) return
        val id = ids[s] ?: return
        pool?.play(id, 1f, 1f, 1, 0, 1f)
    }

    fun flip(on: Boolean) = play(if (on) Sound.ON else Sound.OFF)

    /**
     * Drives the motor directly: Android's own touch feedback is switched off on many phones,
     * and here the app's Vibration switch should decide.
     */
    fun buzz(c: Context, strong: Boolean) {
        if (!Repo.state.value.settings.haptics) return
        val v = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
        if (v?.hasVibrator() != true) return
        val level = if (v.hasAmplitudeControl()) (if (strong) 200 else 90) else VibrationEffect.DEFAULT_AMPLITUDE
        val effect = VibrationEffect.createOneShot(if (strong) 32L else 14L, level)
        if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA)) else v.vibrate(effect)
    }
}
