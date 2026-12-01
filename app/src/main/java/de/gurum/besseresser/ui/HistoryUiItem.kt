package de.gurum.besseresser.ui

import androidx.compose.runtime.Immutable
import de.gurum.besseresser.model.DayFazit
import de.gurum.besseresser.model.DayGroup
import de.gurum.besseresser.model.HistoryEntry
import de.gurum.besseresser.model.calendarWeekOfKey
import de.gurum.besseresser.model.dayKeyOf
import de.gurum.besseresser.model.groupByDay
import de.gurum.besseresser.model.isFazitOutdated
import de.gurum.besseresser.model.isWeekFazitDue
import de.gurum.besseresser.model.weekKeyOf
import java.time.LocalDate
import java.time.LocalTime

/** Flaches UI-Item-Modell für die funktionale und nebeneffektfreie Darstellung in LazyColumn. */
@Immutable
sealed interface HistoryUiItem {
    val key: Any

    data class WeekFazitItem(
        val weekKey: String,
        val calendarWeek: Int
    ) : HistoryUiItem {
        override val key: String get() = "week-$weekKey"
    }

    data class DayHeaderItem(
        val day: LocalDate,
        val dayKey: String,
        val entries: List<HistoryEntry>,
        val hasEntries: Boolean,
        val staleFazit: Boolean = false
    ) : HistoryUiItem {
        override val key: String get() = "day-$dayKey"
    }

    data class MealEntryItem(
        val entry: HistoryEntry,
        val day: LocalDate,
        val indexOnDay: Int,
        val totalCountOnDay: Int
    ) : HistoryUiItem {
        override val key: Long get() = entry.id
    }
}

/** Erstellt eine flache, nebeneffektfreie Liste von UI-Elementen für die Historienliste mit vorberechneten Zuständen. */
fun buildHistoryUiItems(
    entries: List<HistoryEntry>,
    today: LocalDate = LocalDate.now(),
    nowHour: Int = LocalTime.now().hour,
    fazitMap: Map<String, DayFazit> = emptyMap()
): List<HistoryUiItem> {
    val weeksWithRatedEntries = entries.filter { it.isRated }.map { weekKeyOf(it.dateMillis) }.toSet()
    val rawGroups = groupByDay(entries)
    val displayGroups = if (rawGroups.any { it.day == today }) {
        rawGroups
    } else {
        (listOf(DayGroup(day = today, entries = emptyList())) + rawGroups)
            .sortedByDescending { it.day }
    }

    val items = mutableListOf<HistoryUiItem>()
    val seenWeeks = mutableSetOf<String>()

    displayGroups.forEach { group ->
        val weekKey = weekKeyOf(group.day)
        if (weekKey !in seenWeeks &&
            weekKey in weeksWithRatedEntries &&
            isWeekFazitDue(weekKey, today, nowHour)
        ) {
            seenWeeks.add(weekKey)
            items.add(
                HistoryUiItem.WeekFazitItem(
                    weekKey = weekKey,
                    calendarWeek = calendarWeekOfKey(weekKey)
                )
            )
        }

        val dayKey = dayKeyOf(group.day)
        val ratedEntries = group.entries.filter { it.isRated }
        val hasRatedEntries = ratedEntries.isNotEmpty()
        val fazit = if (hasRatedEntries) fazitMap[dayKey] else null
        val staleFazit = hasRatedEntries && fazit != null && isFazitOutdated(fazit, ratedEntries)

        items.add(
            HistoryUiItem.DayHeaderItem(
                day = group.day,
                dayKey = dayKey,
                entries = ratedEntries,
                hasEntries = hasRatedEntries,
                staleFazit = staleFazit
            )
        )

        group.entries.forEachIndexed { indexOnDay, entry ->
            items.add(
                HistoryUiItem.MealEntryItem(
                    entry = entry,
                    day = group.day,
                    indexOnDay = indexOnDay,
                    totalCountOnDay = group.entries.size
                )
            )
        }
    }

    return items
}
