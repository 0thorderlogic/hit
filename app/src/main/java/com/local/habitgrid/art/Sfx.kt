package com.local.habitgrid.art

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.local.habitgrid.R
import com.local.habitgrid.data.Repo
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Short UI sounds by Kenney, and a dog and a cat from Freesound (all CC0). They follow the phone's silent mode. */
enum class Sound(val res: Int) {
    CHECK(R.raw.sfx_check), UNCHECK(R.raw.sfx_uncheck), TAP(R.raw.sfx_tap), OPEN(R.raw.sfx_open),
    CLOSE(R.raw.sfx_close), ON(R.raw.sfx_on), OFF(R.raw.sfx_off), DONE(R.raw.sfx_done),
    WOOF(R.raw.sfx_woof), MEOW(R.raw.sfx_meow)
}

private val Dogs = setOf("🐶", "🐕", "🦮", "🐕‍🦺", "🐩")
private val Cats = setOf("🐱", "🐈", "🐈‍⬛", "😺", "😸", "😹", "😻", "😼", "😽", "🙀", "😿", "😾")

/** What the animal in a habit's icon says, if it is a dog or a cat. */
fun animalSound(icon: String): Sound? = when (icon.replace("\uFE0F", "")) { in Dogs -> Sound.WOOF; in Cats -> Sound.MEOW; else -> null }

object Sfx {
    private var pool: SoundPool? = null
    private val ids = HashMap<Sound, Int>()
    private val quietable = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    @Synchronized
    fun init(c: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(quietable).build()
        Sound.entries.forEach { ids[it] = p.load(c.applicationContext, it.res, 1) }
        pool = p
    }

    fun play(s: Sound) {
        if (!Repo.state.value.settings.sound) return
        val id = ids[s] ?: return
        pool?.play(id, 1f, 1f, 1, 0, 1f)
    }

    private fun voice(icon: String): Sound? = if (Repo.state.value.settings.animalSounds) animalSound(icon) else null

    /** Lets a dog or cat habit answer for itself; every other icon gets [s]. */
    fun play(s: Sound, icon: String) = play(voice(icon) ?: s)

    /**
     * For widgets, where the app isn't open: plays the animal by itself, then calls [done], once, whatever happens.
     * Loading can take seconds on a busy phone, so it runs on its own thread, and a sound that would come too late is dropped.
     */
    fun playFromWidget(c: Context, icon: String, done: () -> Unit) {
        val s = (if (Repo.state.value.settings.sound) voice(icon) else null) ?: return done()
        val finished = AtomicBoolean()
        val finish = { if (finished.compareAndSet(false, true)) done() }
        val tapped = SystemClock.elapsedRealtime()
        Handler(Looper.getMainLooper()).postDelayed(finish, 4_000)
        thread {
            val player = runCatching { MediaPlayer.create(c, s.res, quietable, AudioManager.AUDIO_SESSION_ID_GENERATE) }.getOrNull()
            if (player == null || SystemClock.elapsedRealtime() - tapped > 2_000) { player?.release(); return@thread finish() }
            player.setOnCompletionListener { it.release(); finish() }
            player.setOnErrorListener { p, _, _ -> p.release(); finish(); true }
            player.start()
        }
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
