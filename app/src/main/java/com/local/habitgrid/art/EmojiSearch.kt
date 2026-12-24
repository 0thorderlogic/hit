package com.local.habitgrid.art

import android.content.Context
import android.graphics.Paint
import com.local.habitgrid.R
import java.util.Locale

class EmojiEntry(val emoji: String, val name: List<String>, val tags: List<String>)

/** Offline emoji search. Data from Emojibase (MIT). */
object EmojiSearch {
    val Starter: List<String> = ("🏃 📚 🎸 🌙 💧 🧘 🥗 💊 🎨 💻 🧹 🌱 🐕 💰 📵 🦷 🎯 🔥 🧠 🎹 🏊 🍎 📷 🚴 🛏️ 🚭 🎧 🧺 🚿 🥦 " +
        "🚶 ⚽ 🎮 🍵 🍳 🧴 💤 📝 🎤 🧩 🚗 🐈 💪 🏋️ ✍️ ❤️ 🙏 ☕ 🍺 🍬 📈 🌞 🗣️ ✅").split(" ")

    @Volatile private var all: List<EmojiEntry>? = null

    fun load(c: Context): List<EmojiEntry> = all ?: synchronized(this) {
        all ?: run {
            val paint = Paint()
            c.resources.openRawResource(R.raw.emoji).bufferedReader().useLines { parse(it) }
                .filter { paint.hasGlyph(it.emoji) } // leave out what this phone can't draw
                .also { all = it }
        }
    }

    fun parse(lines: Sequence<String>): List<EmojiEntry> = lines.mapNotNull { line ->
        val p = line.split('|')
        if (p.size < 3) null else EmojiEntry(p[0], p[1].split(' ', ':', ',', '-').filter { it.isNotEmpty() }, p[2].split(' '))
    }.toList()

    /** Best matches first. One typed letter or digit is offered as an icon itself. */
    fun find(entries: List<EmojiEntry>, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return Starter
        val words = q.lowercase(Locale.ROOT).split(Regex("\\s+"))
        val hits = entries.mapNotNull { e ->
            var score = 0
            for (w in words) {
                score += when {
                    w in e.name -> 4
                    w in e.tags -> 3
                    e.name.any { it.startsWith(w) } -> 2
                    e.tags.any { it.startsWith(w) } -> 1
                    e.emoji == q || e.emoji.trimEnd('\uFE0F') == q.trimEnd('\uFE0F') -> 5
                    else -> return@mapNotNull null
                }
            }
            score to e.emoji
        }.sortedByDescending { it.first }.map { it.second }
        return if (isLetterIcon(q)) listOf(q.uppercase(Locale.getDefault())) + hits else hits
    }
}
