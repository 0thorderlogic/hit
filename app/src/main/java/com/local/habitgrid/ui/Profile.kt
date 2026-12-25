package com.local.habitgrid.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.local.habitgrid.PendingImport
import com.local.habitgrid.art.Sfx
import com.local.habitgrid.art.Sound
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.AppFont
import com.local.habitgrid.data.Category
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.Settings
import com.local.habitgrid.data.ThemeMode
import com.local.habitgrid.reminders.ReminderScheduler
import com.local.habitgrid.widgets.WidgetBack
import com.local.habitgrid.widgets.WidgetPrefs
import com.local.habitgrid.widgets.WidgetTheme
import com.local.habitgrid.widgets.Widgets
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private fun openLink(c: Context, acts: Acts, url: String) = try {
    c.startActivity(Intent(if (url.startsWith("mailto:")) Intent.ACTION_SENDTO else Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
} catch (_: ActivityNotFoundException) { acts.say(url.removePrefix("mailto:").removePrefix("https://")) }

/** A full screen with a back arrow, a scrolling middle and an optional bar at the bottom. */
@Composable
fun Page(title: String, onBack: () -> Unit = LocalActs.current.let { { it.close() } }, bottom: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundTap("Back", onClick = onBack) { G(Glyphs.Left, 24.dp, LocalLook.current.muted) }
            Text(title, Modifier.padding(start = 2.dp), style = T.title)
        }
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).then(if (bottom == null) Modifier.navigationBarsPadding() else Modifier)) { content() }
        if (bottom != null) Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) { bottom() }
    }
}

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(top = 20.dp, bottom = 6.dp), style = T.small, color = LocalLook.current.accent)

@Composable
private fun Line(label: String, value: String = "", onClick: () -> Unit) {
    val look = LocalLook.current
    Rule()
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), maxLines = 1)
        Text(value, color = look.muted, maxLines = 1)
        G(Glyphs.Right, 18.dp, look.muted, modifier = Modifier.offset(x = 5.dp))
    }
}

@Composable
private fun Toggle(label: String, sub: String, on: Boolean, extra: @Composable () -> Unit = {}, change: (Settings, Boolean) -> Settings) {
    val context = LocalContext.current
    Rule()
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = T.name, maxLines = 1)
            Text(sub, style = T.small, color = LocalLook.current.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        extra()
        HgSwitch(on, label) { v ->
            if (!v) Sfx.flip(false) // before "sound" itself goes quiet
            Repo.updateSettings { change(it, v) }
            if (v) Sfx.flip(true)
            Sfx.buzz(context, v)
        }
    }
}

@Composable
fun ProfilePage(data: AppData) {
    val look = LocalLook.current
    val acts = LocalActs.current
    val context = LocalContext.current
    val s = data.settings
    var dialog by remember { mutableStateOf<String?>(null) }
    var widgetTheme by remember { mutableStateOf(WidgetPrefs.theme(context)) }
    var widgetBack by remember { mutableStateOf(WidgetPrefs.back(context)) }
    fun redrawWidgets() { val app = context.applicationContext; Thread { runCatching { Widgets.refreshAll(app) } }.start() }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching { context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(Repo.exportJson().toByteArray()) } ?: error("no stream") }.isSuccess
        acts.say(if (ok) "Export saved" else "Couldn't save the file")
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) PendingImport.text.value = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull() ?: ""
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) { Repo.updateSettings { it.copy(checkInAt = null) }; acts.say("Allow notifications in your phone's settings") }
    }
    val fileName = "hit-sync-${LocalDate.now()}.json"
    fun share() = runCatching {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName).apply { writeText(Repo.exportJson()) }
        val send = Intent(Intent.ACTION_SEND).setType("application/json")
            .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, context.packageName + ".files", file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Send sync file"))
    }.onFailure { acts.say("Couldn't share the file") }

    Page("Profile") {
        Text("Look", Modifier.padding(top = 4.dp, bottom = 6.dp), style = T.small, color = look.accent)
        Toggle("Tinted emoji", "All habits and widgets", s.tintedIcons) { x, v -> x.copy(tintedIcons = v) }
        val sample = data.activeHabits().take(6)
        if (sample.isNotEmpty()) Row(Modifier.padding(top = 2.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) { sample.take(5).forEach { IconTile(it.emoji, it.color, 44.dp) } }
        Rule()
        Text("Font", Modifier.padding(top = 12.dp, bottom = 8.dp))
        Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            listOf(AppFont.NUNITO to "Nunito", AppFont.INTER to "Inter", AppFont.FIRA_SANS to "Fira Sans", AppFont.PHONE to "Phone").forEach { (f, name) ->
                val on = s.font == f
                Column(
                    Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(12.dp)).background(if (on) look.pillOn else look.control).then(if (on) Modifier.border(2.dp, look.accent, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { Repo.updateSettings { it.copy(font = f) }; Sfx.play(Sound.TAP) }.semantics(mergeDescendants = true) { stateDescription = if (on) "Selected" else "Not selected" },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Text("Aa", style = type(22, 26, 800).copy(fontFamily = f.family()))
                    Text(name, style = type(12, 16, 700).copy(fontFamily = f.family()), color = if (on) look.accent else look.muted, maxLines = 1)
                }
            }
        }
        Line("Theme", mapOf(ThemeMode.SYSTEM to "Same as phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark").getValue(s.themeMode)) { dialog = "theme" }
        Line("Widget theme", WidgetNames.getValue(widgetTheme)) { dialog = "widget" }
        Line("Widget background", BackNames.getValue(widgetBack)) { dialog = "back" }
        Line("Week starts on", s.weekStart.getDisplayName(TextStyle.FULL, Locale.getDefault())) { dialog = "week" }

        Head("Feel")
        Toggle("Sound effects", "Taps, check-ins and streaks", s.sound) { x, v -> x.copy(sound = v) }
        if (s.sound) Toggle("Animal sounds", "Dogs woof, cats meow. Widgets too", s.animalSounds) { x, v -> x.copy(animalSounds = v) }
        Toggle("Vibration", "A short buzz when you check in", s.haptics) { x, v -> x.copy(haptics = v) }
        Toggle("Animations", "Turn off to stop all movement", s.animations) { x, v -> x.copy(animations = v) }

        Head("Habits")
        Toggle(
            "Daily check-in", if (s.checkInAt == null) "A nudge if any habits are left" else "If any are left",
            s.checkInAt != null, extra = { s.checkInAt?.let { HgChip(clock(context, it), true, Modifier.padding(end = 10.dp)) { dialog = "checkin" } } },
        ) { x, v ->
            if (v && Build.VERSION.SDK_INT >= 33 && !ReminderScheduler.canNotify(context)) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            x.copy(checkInAt = if (v) 20 * 60 else null)
        }
        Toggle("Hide finished habits", "In Grid and Today", s.hideCompleted) { x, v -> x.copy(hideCompleted = v) }
        Line("Reorder habits") { dialog = "order" }
        Line("Categories", if (data.categories.isEmpty()) "" else "${data.categories.size}") { dialog = "categories" }
        Line("Archived habits", data.archivedHabits().size.let { if (it == 0) "" else "$it" }) { acts.open(Overlay.Archive) }

        Head("Phone to phone sync")
        Line("Send sync file") { share() }
        Line("Import a file") { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        Line("Export a file") { exporter.launch(fileName) }
        Hint("Send the file to your other phone, open it there with hit and choose Merge. Do it both ways to match them up. Nothing leaves this phone by itself.")

        Column(Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val dull = look.muted.copy(alpha = 0.8f)
            @Composable fun small(t: String, url: String? = null) = Text(
                t, Modifier.clip(RoundedCornerShape(8.dp)).then(if (url != null) Modifier.clickable { if (url == "licenses") acts.open(Overlay.Licenses) else openLink(context, acts, url) } else Modifier).padding(horizontal = 12.dp, vertical = 4.dp),
                style = type(12, 16), color = dull, textAlign = TextAlign.Center,
            )
            small("hit.a115.xyz", "https://hit.a115.xyz")
            Box(Modifier.padding(vertical = 8.dp).size(width = 32.dp, height = 1.dp).background(look.line))
            small("Sounds by Kenney", "https://kenney.nl")
            small("Privacy and terms", "https://hit.a115.xyz/legal")
            small("Licenses", "licenses")
        }
    }

    when (dialog) {
        "theme" -> Pick("Theme", listOf(ThemeMode.SYSTEM to "Same as phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), s.themeMode, { v -> Repo.updateSettings { it.copy(themeMode = v) } }) { dialog = null }
        "widget" -> Pick("Widget theme", WidgetNames.toList(), widgetTheme, { v ->
            widgetTheme = v; WidgetPrefs.setTheme(context, v); redrawWidgets()
        }) { dialog = null }
        "back" -> Pick("Widget background", BackNames.toList(), widgetBack, { v -> widgetBack = v; WidgetPrefs.setBack(context, v); redrawWidgets() }) { dialog = null }
        "week" -> Pick("Week starts on", DayOfWeek.entries.map { it to it.getDisplayName(TextStyle.FULL, Locale.getDefault()) }, s.weekStart, { v -> Repo.updateSettings { it.copy(weekStart = v) } }) { dialog = null }
        "checkin" -> TimeDialog("Check in at", s.checkInAt ?: (20 * 60), { v -> Repo.updateSettings { it.copy(checkInAt = v) } }) { dialog = null }
        "order" -> OrderDialog(data) { dialog = null }
        "categories" -> CategoriesDialog(data) { dialog = null }
    }
}

private val BackNames = mapOf(WidgetBack.SOLID to "Solid", WidgetBack.SEE_THROUGH to "See-through", WidgetBack.CLEAR to "Clear")
private val WidgetNames = mapOf(WidgetTheme.SYSTEM to "Same as phone", WidgetTheme.LIGHT to "Light", WidgetTheme.DARK to "Dark", WidgetTheme.BLACK to "Black")

@Composable
private fun <X> Pick(title: String, options: List<Pair<X, String>>, selected: X, onPick: (X) -> Unit, onDismiss: () -> Unit) {
    val look = LocalLook.current
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title, style = type(20, 26, 800)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (v, label) ->
                    val on = v == selected
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) look.pillOn else Color.Transparent)
                            .clickable { onPick(v); Sfx.play(Sound.TAP); onDismiss() }.semantics { stateDescription = if (on) "Selected" else "Not selected" }.height(48.dp).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Text(label, Modifier.weight(1f), style = if (on) T.bold else T.body, color = if (on) look.accent else look.text); if (on) G(Glyphs.Check, 20.dp, look.accent) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun OrderDialog(data: AppData, onDismiss: () -> Unit) {
    val look = LocalLook.current
    val habits = data.activeHabits()
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Reorder habits", style = type(20, 26, 800)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                if (habits.isEmpty()) Text("Add a habit first.")
                habits.forEachIndexed { i, h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(h.emoji, h.color, 36.dp)
                        Text(h.name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RoundTap("Move ${h.name} up", onClick = { Repo.moveHabit(h.id, -1) }) { G(Glyphs.Up, 22.dp, if (i > 0) look.text else look.line) }
                        RoundTap("Move ${h.name} down", onClick = { Repo.moveHabit(h.id, 1) }) { G(Glyphs.Down, 22.dp, if (i < habits.lastIndex) look.text else look.line) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun CategoriesDialog(data: AppData, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<Category?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Categories", style = type(20, 26, 800)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (data.categories.isEmpty()) Text("Group your habits, then filter by group on the main screens.")
                data.sortedCategories().forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${c.emoji}  ${c.name}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RoundTap("Edit ${c.name}", onClick = { editing = c }) { G(Glyphs.Pencil, 20.dp) }
                        RoundTap("Delete ${c.name}", onClick = { deleting = c }) { G(Glyphs.Trash, 20.dp) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = { creating = true }) { Text("New category") } },
    )
    editing?.let { c -> CategoryDialog(c, { n, e -> Repo.saveCategory(c.copy(name = n, emoji = e)) }) { editing = null } }
    if (creating) CategoryDialog(null, { n, e -> Repo.saveCategory(Category(Repo.newId(), n, e, updatedAt = 0L)) }) { creating = false }
    deleting?.let { c -> ConfirmDialog("Delete “${c.name}”?", "Your habits and their history are kept.", "Delete", { Repo.deleteCategory(c.id) }) { deleting = null } }
}

@Composable
fun ArchivePage(data: AppData) {
    val look = LocalLook.current
    var deleting by remember { mutableStateOf<Habit?>(null) }
    Page("Archived habits") {
        val list = data.archivedHabits()
        if (list.isEmpty()) Text("Habits you archive wait here with all their history.", Modifier.padding(top = 8.dp), color = look.muted)
        list.forEach { h ->
            Rule()
            Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(h.emoji, h.color, 44.dp)
                Text(h.name, Modifier.weight(1f).padding(horizontal = 12.dp), style = T.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                HgChip("Restore", false) { Repo.setArchived(h.id, false); Sfx.play(Sound.CHECK) }
                RoundTap("Delete ${h.name}", onClick = { deleting = h }) { G(Glyphs.Trash, 20.dp, look.muted) }
            }
        }
    }
    deleting?.let { h -> ConfirmDialog("Delete “${h.name}”?", "It goes for good, with all its history. This can't be undone.", "Delete", { Repo.deleteHabit(h.id) }) { deleting = null } }
}

@Composable
fun LicensesPage() {
    val context = LocalContext.current
    val files = listOf("Nunito" to "nunito", "Inter" to "inter", "Fira Sans" to "firasans", "Interface sounds" to "kenney", "Dog and cat sounds" to "freesound", "Emoji names, from Emojibase" to "emojibase", "Colors, from Tailwind CSS" to "tailwind")
    var open by remember { mutableStateOf<String?>(null) }
    Page("Licenses") {
        Text("hit bundles these free fonts, sounds and lists.", Modifier.padding(bottom = 12.dp), color = LocalLook.current.muted)
        files.forEach { (name, file) ->
            Line(name) { open = if (open == file) null else file }
            if (open == file) Text(remember(file) { runCatching { context.assets.open("licenses/$file.txt").bufferedReader().readText().trim() }.getOrDefault("") }, Modifier.padding(bottom = 16.dp), style = type(12, 17), color = LocalLook.current.muted)
        }
        Spacer(Modifier.height(24.dp))
    }
}
