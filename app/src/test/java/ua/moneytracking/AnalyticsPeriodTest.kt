package ua.moneytracking

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AnalyticsPeriodTest {
    private val zone = ZoneId.of("Europe/Kyiv")

    @Test fun weekStartsMondayAndCanCrossNewYear() {
        val anchor = LocalDate.of(2026, 1, 1)
        assertEquals(AnalyticsPeriod(LocalDate.of(2025, 12, 29), LocalDate.of(2026, 1, 4)), AnalyticsPreset.WEEK.period(anchor))
        assertEquals(LocalDate.of(2025, 12, 25), AnalyticsPreset.WEEK.move(anchor, -1))
        assertEquals(AnalyticsPeriod(anchor.minusDays(2), anchor), AnalyticsPreset.THREE_DAYS.period(anchor))
    }

    @Test fun rangeIncludesLastMillisecondAcrossDaylightSavingChange() {
        val from = LocalDate.of(2026, 3, 28)
        val through = from.plusDays(1)
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = through.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val entries = listOf(expense(start - 1), expense(start), expense(end - 1), expense(end))
        assertEquals(47 * 3_600_000L, end - start)
        assertEquals(entries.subList(1, 3), AnalyticsPeriod(from, through).entries(entries, zone))
        assertEquals(entries.subList(2, 3), AnalyticsPeriod(through, through).entries(entries, zone))
    }

    @Test fun trendBucketsCoverOnlySelectedDatesAndKeepLastDay() {
        val from = LocalDate.of(2026, 1, 30)
        val through = from.plusDays(29)
        val entries = listOf(from.minusDays(1), from, through, through.plusDays(1)).map { day ->
            expense(day.atStartOfDay(zone).toInstant().toEpochMilli())
        }
        val trend = expenseTrend(entries, AnalyticsPeriod(from, through), zone)
        assertEquals(from, trend.first().first.from)
        assertEquals(through, trend.last().first.through)
        assertEquals(100L, trend.first().second)
        assertEquals(100L, trend.last().second)
        assertEquals(200L, trend.sumOf { it.second })
        assertEquals(trend.dropLast(1).map { it.first.through.plusDays(1) }, trend.drop(1).map { it.first.from })
    }

    private fun expense(time: Long) = Entry(kind = "expense", amount = 100, accountId = 1, time = time)
}
