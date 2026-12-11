package com.willneedthis.app.presentation.util

import com.willneedthis.app.R
import com.willneedthis.app.domain.model.ItemType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

object Formatters {

    // Patterns follow the phone's locale: "Dec 11, 2026" in en-US, "11 Dec 2026" in en-GB.
    private class Patterns(locale: Locale) {
        val monthDay: DateTimeFormatter = skeleton("MMMd", locale)
        val fullDate: DateTimeFormatter = skeleton("yMMMd", locale)
        val time: DateTimeFormatter = skeleton("jmm", locale)

        private fun skeleton(skeleton: String, locale: Locale): DateTimeFormatter =
            DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }

    @Volatile private var cached: Pair<Locale, Patterns>? = null

    private fun patterns(): Patterns {
        val locale = Locale.getDefault()
        cached?.let { (l, p) -> if (l == locale) return p }
        return Patterns(locale).also { cached = locale to it }
    }

    private val MONTH_DAY get() = patterns().monthDay
    private val FULL_DATE get() = patterns().fullDate
    private val TIME get() = patterns().time

    /** "Just now", "2m ago", "3h ago", "Yesterday", "Mon", "Nov 26", "Nov 26, 2025". */
    fun relative(epochMillis: Long, now: Long = System.currentTimeMillis()): String {
        val diff = now - epochMillis
        val zone = ZoneId.systemDefault()
        val then = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(then.toLocalDate(), today)
        val locale = Locale.getDefault()
        return when {
            diff < 60_000 -> "Just now"
            diff < 3_600_000 -> "${diff / 60_000}m ago"
            days == 0L -> "${diff / 3_600_000}h ago"
            days == 1L -> "Yesterday"
            days < 7 -> then.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, locale)
            then.year == today.year -> MONTH_DAY.withLocale(locale).format(then)
            else -> FULL_DATE.withLocale(locale).format(then)
        }
    }

    fun date(epochMillis: Long): String =
        FULL_DATE.withLocale(Locale.getDefault()).format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

    fun shortDate(epochMillis: Long): String {
        val then = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
        val formatter = if (then.year == LocalDate.now().year) MONTH_DAY else FULL_DATE
        return formatter.withLocale(Locale.getDefault()).format(then)
    }

    /** "Today, 2:40 PM" / "Yesterday, 9:05 AM" / "Nov 26, 2:40 PM". */
    fun dayAndTime(epochMillis: Long): String {
        val then = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
        val days = ChronoUnit.DAYS.between(then.toLocalDate(), LocalDate.now())
        val day = when (days) {
            0L -> "Today"
            1L -> "Yesterday"
            -1L -> "Tomorrow"
            else -> shortDate(epochMillis)
        }
        return "$day, ${TIME.withLocale(Locale.getDefault()).format(then)}"
    }

    /** "0:34", "12:05", "1:02:03". */
    fun duration(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
    }

    /** "00:08" style for the live recording timer. */
    fun timer(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
    }

    /** "38.4 MB", "912 KB", "1.2 GB" - trailing zeros trimmed. */
    fun bytes(size: Long): String {
        if (size < 1024) return "$size B"
        val units = listOf("KB", "MB", "GB", "TB")
        var value = size / 1024.0
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        val rounded = if (value >= 100) value.roundToInt().toString() else "%.1f".format(Locale.US, value).removeSuffix(".0")
        return "$rounded ${units[unit]}"
    }

    fun count(n: Int, singular: String, plural: String = singular + "s"): String = "$n ${if (n == 1) singular else plural}"

    fun host(url: String?): String? = url?.let {
        runCatching { java.net.URI(it).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
    }

    /** "claude-opus-5-5" -> "Claude Opus 5.5", "gemini-2.5-flash" -> "Gemini 2.5 Flash", "gpt-5-mini" -> "GPT-5 mini". */
    fun modelName(model: String): String {
        val id = model.substringAfterLast('/').trim()
        CLAUDE_MODEL.find(id)?.let { m ->
            val family = m.groupValues[1].replaceFirstChar { it.uppercase() }
            val minor = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
            return "Claude $family ${m.groupValues[2]}$minor"
        }
        return when {
            id.startsWith("gemini-") -> id.split('-').joinToString(" ") { part ->
                if (part.firstOrNull()?.isDigit() == true) part else part.replaceFirstChar { it.uppercase() }
            }
            id.startsWith("gpt-") -> "GPT-" + id.removePrefix("gpt-").replaceFirst('-', ' ').replace('-', ' ')
            else -> id
        }
    }

    private val CLAUDE_MODEL = Regex("""^claude-(opus|sonnet|haiku|fable|mythos)-(\d+)(?:-(\d{1,2}))?(?:-\d{8})?$""")

    /** "instagram.com/reel/C8xK" - readable, short. */
    fun shortUrl(url: String?): String? {
        val uri = url?.let { runCatching { java.net.URI(it) }.getOrNull() } ?: return null
        val host = uri.host?.removePrefix("www.")?.removePrefix("m.") ?: return url
        val path = uri.rawPath.orEmpty().trimEnd('/')
        // youtube.com/watch?v=ID: the id is the only part that tells two videos apart.
        if (host == "youtube.com" && path == "/watch") {
            val id = uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
            if (!id.isNullOrBlank()) return "youtu.be/$id"
        }
        val shown = if (path.length > 22) path.take(22) + "…" else path
        return host + shown
    }
}

/** Icon for each item type, matching the mockups' badges. */
val ItemType.iconRes: Int
    get() = when (this) {
        ItemType.INSTAGRAM_REEL, ItemType.INSTAGRAM_POST -> R.drawable.ic_reel
        ItemType.INSTAGRAM_PROFILE -> R.drawable.ic_person
        ItemType.YOUTUBE_VIDEO, ItemType.YOUTUBE_SHORT, ItemType.YOUTUBE_CHANNEL -> R.drawable.ic_youtube
        ItemType.X_POST -> R.drawable.ic_x_post
        ItemType.LINK -> R.drawable.ic_link
        ItemType.IMAGE -> R.drawable.ic_image
        ItemType.VIDEO -> R.drawable.ic_video
        ItemType.AUDIO -> R.drawable.ic_audio
        ItemType.DOCUMENT -> R.drawable.ic_document
        ItemType.NOTE -> R.drawable.ic_note
        ItemType.VOICE_MEMO -> R.drawable.ic_voice_memo
    }
