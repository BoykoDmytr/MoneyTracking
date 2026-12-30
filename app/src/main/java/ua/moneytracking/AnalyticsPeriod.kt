package ua.moneytracking

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters.previousOrSame

internal enum class AnalyticsPreset(val label: String, private val days: Long = 1) {
    MONTH("Місяць"),
    WEEK("Тиждень", 7),
    TODAY("Один день"),
    THREE_DAYS("3 дні", 3),
    SEVEN_DAYS("7 днів", 7),
    SIX_MONTHS("6 місяців"),
    CUSTOM("Власні дати");

    fun period(anchor: LocalDate): AnalyticsPeriod = when (this) {
        MONTH -> YearMonth.from(anchor).let { AnalyticsPeriod(it.atDay(1), it.atEndOfMonth()) }
        SIX_MONTHS -> YearMonth.from(anchor).let { AnalyticsPeriod(it.minusMonths(5).atDay(1), it.atEndOfMonth()) }
        WEEK -> anchor.with(previousOrSame(DayOfWeek.MONDAY)).let { AnalyticsPeriod(it, it.plusDays(6)) }
        else -> AnalyticsPeriod(anchor.minusDays(days - 1), anchor)
    }

    fun move(anchor: LocalDate, step: Long): LocalDate = when (this) {
        MONTH -> anchor.plusMonths(step)
        SIX_MONTHS -> anchor.plusMonths(step * 6)
        else -> anchor.plusDays(step * days)
    }
}

/** Use daily bars for short ranges and bounded groups of dates for longer ones. */
internal fun expenseTrend(expenses: List<Entry>, period: AnalyticsPeriod, zone: ZoneId): List<Pair<AnalyticsPeriod, Long>> {
    val start = period.from.toEpochDay()
    val end = period.through.toEpochDay()
    val days = end - start + 1
    val groupSize = (days + 6) / 7
    val amounts = LongArray(((days + groupSize - 1) / groupSize).toInt())
    expenses.forEach { entry ->
        val day = Instant.ofEpochMilli(entry.time).atZone(zone).toLocalDate().toEpochDay()
        if (day in start..end) {
            val index = ((day - start) / groupSize).toInt()
            amounts[index] += entry.amount
        }
    }
    return amounts.mapIndexed { index, amount ->
        val from = start + index * groupSize
        val through = minOf(from + groupSize - 1, end)
        AnalyticsPeriod(LocalDate.ofEpochDay(from), LocalDate.ofEpochDay(through)) to amount
    }
}

internal data class AnalyticsPeriod(val from: LocalDate, val through: LocalDate) {
    init { require(from <= through) }

    fun entries(entries: List<Entry>, zone: ZoneId): List<Entry> {
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = through.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return entries.filter { it.time in start until end }
    }
}
