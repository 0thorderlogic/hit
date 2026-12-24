package com.local.habitgrid

import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.local.habitgrid.art.Sfx
import com.local.habitgrid.data.Repo
import com.local.habitgrid.reminders.ReminderScheduler
import com.local.habitgrid.ui.HabitGridApp
import com.local.habitgrid.ui.motionAwareComposer
import com.local.habitgrid.widgets.Widgets
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

/** A widget tap that needs the app: which habit, and the day to carry on with ("" means the main screen). */
data class OpenTarget(val habitId: String, val date: LocalDate? = null)

object PendingOpen {
    val target = MutableStateFlow<OpenTarget?>(null)
}

/** Keyboard shortcuts, handled by whatever is on screen. */
object Keys {
    var handler: ((code: Int, ctrl: Boolean) -> Boolean)? = null
}

/** A sync file waiting for the user to choose Merge or Replace. */
object PendingImport {
    val text = MutableStateFlow<String?>(null)
}

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_OPEN_HABIT = "com.local.habitgrid.OPEN_HABIT"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(this)
        Sfx.init(this)
        volumeControlStream = AudioManager.STREAM_SYSTEM
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.rescheduleAll(this, Repo.state.value)
        if (savedInstanceState == null) handleIntent(intent)
        setContent(window.decorView.motionAwareComposer(lifecycle)) { HabitGridApp() }
    }

    override fun onStart() {
        super.onStart()
        // Keeps widgets in step with the system light/dark theme and the current day.
        val app = applicationContext
        Thread { runCatching { Widgets.refreshAll(app) } }.start()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        Keys.handler?.invoke(keyCode, event.isCtrlPressed || event.isMetaPressed) == true || super.onKeyDown(keyCode, event)

    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        val c = KeyEvent.META_CTRL_ON
        data += KeyboardShortcutGroup("hit", listOf(
            KeyboardShortcutInfo("New habit", KeyEvent.KEYCODE_N, c), KeyboardShortcutInfo("Search habits", KeyEvent.KEYCODE_F, c),
            KeyboardShortcutInfo("Profile", KeyEvent.KEYCODE_COMMA, c), KeyboardShortcutInfo("Switch view", KeyEvent.KEYCODE_1, c),
            KeyboardShortcutInfo("Close", KeyEvent.KEYCODE_ESCAPE, 0),
        ))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.action == ACTION_OPEN_HABIT) {
            PendingOpen.target.value = OpenTarget(
                intent.getStringExtra(Widgets.EXTRA_HABIT) ?: "",
                intent.getStringExtra(Widgets.EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            )
            return
        }
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> streamUri(intent)
            else -> null
        }
        uri ?: return
        val text = runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        PendingImport.text.value = text ?: ""
    }

    @Suppress("DEPRECATION")
    private fun streamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
}
