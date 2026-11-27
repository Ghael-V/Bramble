// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import java.util.Calendar

/** One stretch of play, from Bramble launching the game to coming back to Bramble. */
data class Session(
    val gameId: String,
    val platformId: String,
    val emulatorId: String,
    val start: Long,
    val end: Long,
    /** Time the emulator was on screen (usage access), or the wall-clock span when [approximate]. */
    val durationMs: Long,
    /** No usage access: measured with the clock, so time away from the emulator is counted too. */
    val approximate: Boolean,
)

/** The launch still running: written before the emulator starts, so a killed Bramble can close it later. */
data class PendingSession(val gameId: String, val platformId: String, val emulatorId: String, val pkg: String, val start: Long)

/**
 * Measures how long an emulator really was in front, from Android's usage events. Needs the
 * "usage access" the user grants in Android's settings; without it, sessions use the clock.
 */
class PlayClock(private val context: Context) {

    fun hasUsageAccess(): Boolean = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun usageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Foreground time of [pkg] between [start] and [end], or null without usage access. */
    fun foregroundTime(pkg: String, start: Long, end: Long): Long? {
        if (!hasUsageAccess()) return null
        return runCatching {
            val usm = context.getSystemService(UsageStatsManager::class.java)
            val events = usm.queryEvents(start, end)
            val e = UsageEvents.Event()
            var total = 0L
            // Activities of the package in front right now (an emulator may stack several).
            val resumed = mutableSetOf<String>()
            var since = -1L
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.packageName != pkg) continue
                val key = e.className ?: ""
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        if (resumed.isEmpty()) since = e.timeStamp
                        resumed += key
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                        if (resumed.remove(key) && resumed.isEmpty() && since >= 0) {
                            total += e.timeStamp - since
                            since = -1
                        }
                    }
                }
            }
            if (resumed.isNotEmpty() && since >= 0) total += end - since
            total
        }.getOrNull()
    }
}

// --- Summaries for the statistics screen -------------------------------------------------------

enum class StatsPeriod(@androidx.annotation.StringRes val labelRes: Int, val days: Int?) {
    Week(dev.bramble.frontend.R.string.period_week, 7),
    Month(dev.bramble.frontend.R.string.period_month, 30),
    All(dev.bramble.frontend.R.string.period_all, null),
    ;

    val label: String get() = Txt.get(labelRes)
}

data class Bucket(val start: Long, val label: String, val longLabel: String, val ms: Long)

data class Share(val id: String, val ms: Long, val sessions: Int)

data class StatsSummary(
    val totalMs: Long,
    val sessions: Int,
    val games: Int,
    val averageMs: Long,
    /** Days in a row, up to today (or yesterday), with some play. */
    val streak: Int,
    val buckets: List<Bucket>,
    val byPlatform: List<Share>,
    val byEmulator: List<Share>,
    val byGame: List<Share>,
    val approximate: Boolean,
    /** Part of [totalMs] that only the emulators counted (before Bramble, or played from them). */
    val outsideMs: Long = 0,
)

object Stats {
    // Day and month names in the user's language ("X" for miércoles, "W" for Wednesday).
    private fun dayShort(c: Calendar) = c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.NARROW_FORMAT, Txt.locale)?.uppercase(Txt.locale) ?: ""

    private fun pattern(skeleton: String, c: Calendar) =
        java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Txt.locale, skeleton), Txt.locale).format(c.time)

    /** "Lunes, 3 nov" / "Monday, Nov 3". */
    private fun dayLong(c: Calendar) = pattern("EEEEdMMM", c).replaceFirstChar { it.titlecase(Txt.locale) }

    /** "3/11" / "11/3". */
    private fun dayMonth(c: Calendar) = pattern("dM", c)

    private fun startOfDay(t: Long) = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    fun summarize(all: List<Session>, period: StatsPeriod, now: Long = System.currentTimeMillis()): StatsSummary {
        val today = startOfDay(now)
        val from = period.days?.let { (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -(it - 1)) }.timeInMillis } ?: 0L
        val list = all.filter { it.start >= from }
        val total = list.sumOf { it.durationMs }

        val buckets = if (period.days != null) {
            (0 until period.days).map { i ->
                val c = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -(period.days - 1 - i)) }
                val s = c.timeInMillis
                val e = (c.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
                val short = if (period.days <= 7) dayShort(c) else c.get(Calendar.DAY_OF_MONTH).toString()
                Bucket(s, short, dayLong(c), list.filter { it.start in s until e }.sumOf { it.durationMs })
            }
        } else {
            // Whole history: the last 12 weeks, Monday to Sunday.
            val monday = (today.clone() as Calendar).apply {
                firstDayOfWeek = Calendar.MONDAY
                val back = (get(Calendar.DAY_OF_WEEK) + 5) % 7
                add(Calendar.DAY_OF_YEAR, -back)
            }
            (0 until 12).map { i ->
                val c = (monday.clone() as Calendar).apply { add(Calendar.WEEK_OF_YEAR, -(11 - i)) }
                val s = c.timeInMillis
                val e = (c.clone() as Calendar).apply { add(Calendar.WEEK_OF_YEAR, 1) }.timeInMillis
                Bucket(
                    s, dayMonth(c), Txt.get(dev.bramble.frontend.R.string.stats_week_of, pattern("dMMM", c)),
                    all.filter { it.start in s until e }.sumOf { it.durationMs },
                )
            }
        }

        fun shares(key: (Session) -> String) = list.groupBy(key)
            .map { (k, v) -> Share(k, v.sumOf { it.durationMs }, v.size) }
            .sortedByDescending { it.ms }

        return StatsSummary(
            totalMs = total,
            sessions = list.size,
            games = list.map { it.gameId }.distinct().size,
            averageMs = if (list.isEmpty()) 0 else total / list.size,
            streak = streak(all, today),
            buckets = buckets,
            byPlatform = shares { it.platformId },
            byEmulator = shares { it.emulatorId },
            byGame = shares { it.gameId },
            approximate = list.any { it.approximate },
        )
    }

    private fun streak(all: List<Session>, today: Calendar): Int {
        val days = all.map { startOfDay(it.start).timeInMillis }.toSet()
        val c = today.clone() as Calendar
        // A streak still counts if today has no play yet.
        if (c.timeInMillis !in days) c.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while (c.timeInMillis in days) { n++; c.add(Calendar.DAY_OF_YEAR, -1) }
        return n
    }

    /** "3 h 20 min", "45 min", "menos de 1 min" / "less than 1 min". */
    fun duration(ms: Long): String {
        val min = ms / 60_000
        return when {
            ms <= 0 -> "0 min"
            min < 1 -> Txt.get(dev.bramble.frontend.R.string.duration_under_minute)
            min < 60 -> "$min min"
            min % 60 == 0L -> "${min / 60} h"
            else -> "${min / 60} h ${min % 60} min"
        }
    }

    /** Compact, for tiles and axes: "3,4 h", "45 min". */
    fun short(ms: Long): String {
        val min = ms / 60_000.0
        return when {
            ms in 1 until 60_000 -> "<1 min"
            min < 60 -> "${min.toInt()} min"
            // The user's decimal separator: "3,4 h" in Spanish, "3.4 h" in English.
            else -> String.format(Txt.locale, "%.1f h", min / 60)
        }
    }
}
