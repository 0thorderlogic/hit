package com.local.habitgrid.ui

import android.content.Context
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.View
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.local.habitgrid.art.Sfx
import com.local.habitgrid.art.Sound
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.entryKey
import com.local.habitgrid.logic.Logic
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

sealed interface Overlay {
    data class HabitSheet(val id: String) : Overlay
    data class Edit(val id: String?) : Overlay
    /** [onPick] gets the chosen icon. */
    class Icon(val icon: String, val color: String, val onPick: (String) -> Unit) : Overlay
    /** A missed past day waiting for the typed phrase. */
    data class Ask(val id: String, val date: LocalDate, val amount: Double, val note: String) : Overlay
    data object Profile : Overlay
    data object Archive : Overlay
    data object Licenses : Overlay

    val page get() = this is Profile || this is Archive || this is Licenses
}

class Layer(val overlay: Overlay) {
    val state = MutableTransitionState(false).apply { targetState = true }
    /** Return false to stay open, e.g. to ask about unsaved changes first. */
    var guard: (() -> Boolean)? = null
}

const val FED_UP = 5
private const val SULK_MS = 10_000L

/** What's on screen above the home views, plus every action that changes a day. */
class Acts {
    val layers = mutableStateListOf<Layer>()
    var view: View? = null
    var editing by mutableStateOf<Pair<String, LocalDate>?>(null)
    var toast by mutableStateOf<String?>(null)
    var toastId by mutableIntStateOf(0)
    /** Set when the last habit of the day is done. */
    var partyDue by mutableIntStateOf(0)
    var refused by mutableStateOf<String?>(null)
    var refusedId by mutableIntStateOf(0)

    fun top(): Layer? = layers.lastOrNull { it.state.targetState }
    /** On wide windows the habit shows in a side pane instead of a sheet. */
    var paned by mutableStateOf(false)
    var picked by mutableStateOf<String?>(null)
    var searchAsked by mutableIntStateOf(0)
    var tabAsked by mutableStateOf<Int?>(null)

    fun open(o: Overlay) {
        if (paned && o is Overlay.HabitSheet) { picked = o.id; Sfx.play(Sound.TAP, iconOf(o)); return }
        layers += Layer(o)
        Sfx.play(Sound.OPEN, iconOf(o))
    }

    /** The habit icon that was tapped to open [o], if that's how it opened. */
    private fun iconOf(o: Overlay): String = when (o) {
        is Overlay.HabitSheet -> Repo.state.value.habits[o.id]?.emoji ?: ""
        is Overlay.Icon -> o.icon
        else -> ""
    }

    fun close(quiet: Boolean = false, force: Boolean = false) {
        val l = top() ?: return
        if (!force && l.guard?.invoke() == false) return
        l.state.targetState = false
        if (!quiet) Sfx.play(Sound.CLOSE)
    }

    /** Keyboard shortcuts. Runs only when nothing on screen used the key itself. */
    fun key(code: Int, ctrl: Boolean): Boolean {
        val home = top() == null
        when {
            code == KeyEvent.KEYCODE_ESCAPE -> if (home) return false else close()
            ctrl && code == KeyEvent.KEYCODE_N -> if (home) open(Overlay.Edit(null)) else return false
            ctrl && code == KeyEvent.KEYCODE_F -> if (home) searchAsked++ else return false
            ctrl && code == KeyEvent.KEYCODE_COMMA -> if (home) open(Overlay.Profile) else return false
            ctrl && code in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_4 -> if (home) tabAsked = code - KeyEvent.KEYCODE_1 else return false
            else -> return false
        }
        return true
    }

    fun say(text: String) { toast = text; toastId++ }
    fun shakeOf(id: String) = if (refused == id) refusedId else 0

    /** A tap on a day: checks it off, undoes it, or opens whatever is needed first. */
    fun tap(id: String, date: LocalDate) {
        val h = Repo.state.value.habits[id] ?: return
        val e = Repo.state.value.entries[entryKey(id, date)]
        val amount = e?.amount ?: 0.0
        if (refuseIfLocked(h, date, amount)) return
        val next = Logic.nextAmount(h, amount)
        if (next == null) { editing = id to date; Sfx.play(Sound.TAP); return }
        record(id, date, next, e?.note ?: "")
    }

    fun longPress(id: String, date: LocalDate) {
        val h = Repo.state.value.habits[id] ?: return
        if (refuseIfLocked(h, date, Repo.state.value.entries[entryKey(id, date)]?.amount ?: 0.0)) return
        editing = id to date
        Sfx.play(Sound.TAP)
    }

    /** How annoyed each locked button is, 0..[FED_UP]. Redder with every tap; at the top it ignores you for a while. */
    val temper = mutableStateMapOf<String, Int>()
    private val calm = HashMap<String, Runnable>()

    /** Returns true while the button is sulking and the tap should be ignored. */
    private fun annoy(id: String): Boolean {
        val t = temper[id] ?: 0
        if (t >= FED_UP) return true
        temper[id] = t + 1
        val v = view ?: return false
        calm.remove(id)?.let { v.removeCallbacks(it) }
        val r = Runnable { temper.remove(id); calm.remove(id) }
        calm[id] = r
        v.postDelayed(r, if (t + 1 >= FED_UP) SULK_MS else 2_500L)
        return false
    }

    private fun refuseIfLocked(h: Habit, date: LocalDate, amount: Double): Boolean {
        val today = LocalDate.now()
        if (date.isAfter(today)) return true
        if (date != today || !Logic.isLocked(h, amount, LocalTime.now())) return false
        if (annoy(h.id)) return true
        refused = h.id
        refusedId++
        view?.let { say((if (temper[h.id] == FED_UP) "Enough! It opens at " else "Opens at ") + clock(it.context, h.opensAt ?: 0)); Sfx.buzz(it.context, false) }
        Sfx.play(Sound.UNCHECK)
        return true
    }

    fun record(id: String, date: LocalDate, amount: Double, note: String, confirmed: Boolean = false) {
        val before = Repo.state.value
        val h = before.habits[id] ?: return
        val today = LocalDate.now()
        val old = before.entries[entryKey(id, date)]?.amount ?: 0.0
        if (!confirmed && Logic.needsPhrase(h, date, today, old, amount)) {
            open(Overlay.Ask(id, date, amount, note))
            return
        }
        val was = Logic.todayProgress(before.activeHabits(), before.entriesByHabit(), today)
        Repo.setEntry(id, date, amount, note)
        if (amount == old) return
        val better = if (h.type == HabitType.BUILD) amount > old else amount < old
        if (better) Sfx.play(Sound.CHECK, h.emoji) else Sfx.play(Sound.UNCHECK)
        view?.let { Sfx.buzz(it.context, better) }
        val after = Repo.state.value
        val now = Logic.todayProgress(after.activeHabits(), after.entriesByHabit(), today)
        if (date == today && better && now.second > 0 && now.first == now.second && now.first > was.first) partyDue++
    }
}

val LocalActs = staticCompositionLocalOf<Acts> { error("no Acts") }
/** Ticks every minute, so time locks open and midnight passes while the app is on screen. */
val LocalNow = compositionLocalOf { LocalTime.now() }

fun clock(c: Context, minutes: Int): String = LocalTime.of(minutes / 60, minutes % 60)
    .format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(c)) "H:mm" else "h:mm a", Locale.getDefault()))

fun longDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()))
fun mediumDate(d: LocalDate): String = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
