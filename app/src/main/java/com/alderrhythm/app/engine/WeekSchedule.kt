package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.Profile
import com.alderrhythm.app.domain.SessionPlan
import java.time.LocalDate

/** One calendar day of the coming week: its sessions in order, or none for a rest day. */
data class ScheduledDay(val date: LocalDate, val sessions: List<SessionPlan>) {
    val isRest: Boolean get() = sessions.isEmpty()
}

object WeekSchedule {
    const val MAX_SESSIONS = MAX_SESSIONS_PER_WEEK

    /** Sessions a person can reasonably fit in: up to two a day on seven days. */
    fun clampSessions(requested: Int): Int = requested.coerceIn(1, MAX_SESSIONS)

    /** Fewest training days that still holds [sessions] at two sessions a day. */
    fun minDaysFor(sessions: Int): Int = (clampSessions(sessions) + 1) / 2

    /** Day-of-week numbers (1 Monday .. 7 Sunday) that suit [sessions] when the user has not picked. */
    fun defaultDays(sessions: Int): Set<Int> = when (clampSessions(sessions).coerceAtMost(7)) {
        1 -> setOf(3)
        2 -> setOf(2, 5)
        3 -> setOf(1, 3, 5)
        4 -> setOf(1, 2, 4, 6)
        5 -> setOf(1, 2, 4, 5, 6)
        6 -> setOf(1, 2, 3, 4, 5, 6)
        else -> (1..7).toSet()
    }

    /** The days actually trained: the user's choice, trimmed or topped up so it fits [Profile.daysPerWeek]. */
    fun effectiveDays(profile: Profile): List<Int> {
        val sessions = clampSessions(profile.daysPerWeek)
        val chosen = profile.trainingDays.filter { it in 1..7 }.sorted()
        if (chosen.isEmpty()) return defaultDays(sessions).sorted()
        val most = minOf(sessions, 7)
        if (chosen.size > most) {
            // More days picked than sessions: keep an evenly spread subset.
            return List(most) { chosen[it * chosen.size / most] }
        }
        val needed = minDaysFor(sessions)
        if (chosen.size >= needed) return chosen
        val extra = (1..7).filter { it !in chosen }.take(needed - chosen.size)
        return (chosen + extra).sorted()
    }

    /** Spreads [plans] over the seven days starting at [start]; days without a session are rest days. */
    fun week(profile: Profile, plans: List<SessionPlan>, start: LocalDate): List<ScheduledDay> {
        val days = effectiveDays(profile)
        val perDay = IntArray(days.size)
        val total = plans.size.coerceAtMost(MAX_SESSIONS)
        var remaining = total
        var round = 0
        while (remaining > 0) {
            for (i in days.indices) {
                if (remaining == 0) break
                if (perDay[i] == round) { perDay[i]++; remaining-- }
            }
            round++
            if (round > 2) break
        }
        val byWeekday = HashMap<Int, List<SessionPlan>>()
        var next = 0
        for (i in days.indices) {
            byWeekday[days[i]] = plans.subList(next, next + perDay[i])
            next += perDay[i]
        }
        return (0 until 7).map { offset ->
            val date = start.plusDays(offset.toLong())
            ScheduledDay(date, byWeekday[date.dayOfWeek.value].orEmpty())
        }
    }
}
