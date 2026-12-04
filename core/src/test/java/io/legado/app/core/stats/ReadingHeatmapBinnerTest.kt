package io.legado.app.core.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import io.legado.app.core.stats.HeatmapOutcome.Binned

/**
 * 热力图分箱单测：网格坐标、相对最大值分档、五色名、跨年 / 闰日 / 补零、脏痕、档数 1/0、
 * 非法日期、十万天、并列最大值稳定序与确定性。纯 JVM；单测只写不跑，编译留待云端 CI。
 */
class ReadingHeatmapBinnerTest {

    private fun entry(date: String, seconds: Long) = DailyReading(date, seconds)

    private fun asBinned(outcome: HeatmapOutcome): HeatmapOutcome.Binned = when (outcome) {
        is HeatmapOutcome.Binned -> outcome
        else -> error("期望 Binned，实际：${outcome::class.simpleName}")
    }

    private fun asInvalidRange(outcome: HeatmapOutcome): HeatmapOutcome.InvalidRange = when (outcome) {
        is HeatmapOutcome.InvalidRange -> outcome
        else -> error("期望 InvalidRange，实际：${outcome::class.simpleName}")
    }

    private fun asInvalidConfig(outcome: HeatmapOutcome): HeatmapOutcome.InvalidConfig = when (outcome) {
        is HeatmapOutcome.InvalidConfig -> outcome
        else -> error("期望 InvalidConfig，实际：${outcome::class.simpleName}")
    }

    private fun Binned.cellOn(date: String): HeatCell =
        cells.firstOrNull { it.date == date } ?: error("区间内缺格：$date")

    private fun bin(
        entries: List<DailyReading>,
        start: String,
        end: String,
        tierCount: Int = 4,
        anchor: WeekAnchor = WeekAnchor.MONDAY,
        cellEdge: Int = ReadingHeatmapBinner.DEFAULT_CELL_EDGE,
        gap: Int = ReadingHeatmapBinner.DEFAULT_GAP,
    ) = ReadingHeatmapBinner.bin(entries, start, end, anchor, tierCount, cellEdge, gap)

    @Test
    fun emptyEntriesReturnsNoData() {
        val outcome = bin(emptyList(), "2026-03-02", "2026-03-08")
        assertTrue(outcome is HeatmapOutcome.NoData)
    }

    @Test
    fun reversedRangeReturnsInvalidRange() {
        val invalid = asInvalidRange(bin(listOf(entry("2026-03-03", 600)), "2026-03-08", "2026-03-02"))
        assertEquals(ReadingHeatmapBinner.REASON_RANGE_REVERSED, invalid.reason)
        assertEquals("2026-03-08", invalid.rawStart)
        assertEquals("2026-03-02", invalid.rawEnd)
    }

    @Test
    fun malformedRangeDateReturnsInvalidRange() {
        val invalid = asInvalidRange(bin(listOf(entry("2026-03-03", 600)), "2026/03/02", "2026-03-08"))
        assertEquals(ReadingHeatmapBinner.REASON_RANGE_BAD_DATE, invalid.reason)
    }

    @Test
    fun tierCountZeroReturnsInvalidConfig() {
        val invalid = asInvalidConfig(bin(listOf(entry("2026-03-03", 600)), "2026-03-02", "2026-03-08", 0))
        assertEquals(ReadingHeatmapBinner.REASON_TIER_TOO_LOW, invalid.reason)
        assertEquals(0, invalid.requestedTierCount)
    }

    @Test
    fun tierCountOneMapsAllPositiveToGold() {
        val binned = asBinned(bin(listOf(entry("2026-03-03", 600)), "2026-03-02", "2026-03-03", 1))
        assertEquals(1, binned.tierCount)
        val cell = binned.cellOn("2026-03-03")
        assertEquals(0, cell.tier)
        assertEquals(HeatColor.GOLD.label, cell.color)
    }

    @Test
    fun singleDayRangeProducesOneCell() {
        val binned = asBinned(bin(listOf(entry("2026-03-04", 1200)), "2026-03-04", "2026-03-04"))
        assertEquals(1, binned.cells.size)
        val cell = binned.cells.first()
        // 2026-03-04 为周三；MONDAY 锚点行序周一=0…周日=6，周三落第 2 行（枚举 KDoc 明文）。
        assertEquals(2, cell.row)
        assertEquals(0, cell.col)
        assertEquals(1200L, cell.seconds)
        assertEquals(1200L, binned.totalSeconds)
        assertEquals("2026-03-04", binned.maxDay?.date)
        assertEquals(1200L, binned.maxDay?.seconds)
    }

    @Test
    fun crossYearRangeWalksBothYears() {
        val binned = asBinned(bin(
            listOf(entry("2025-12-30", 600), entry("2026-01-01", 1200)),
            "2025-12-29", "2026-01-02",
        ))
        assertEquals(5, binned.cells.size)
        assertEquals(1800L, binned.totalSeconds)
        assertEquals("2026-01-01", binned.maxDay?.date)
        assertEquals(0, binned.cellOn("2025-12-29").row)
        assertEquals(3, binned.cellOn("2026-01-01").row)
        assertEquals(0, binned.cellOn("2026-01-01").col)
    }

    @Test
    fun leapDayPresentIn2024AbsentIn2023() {
        val leap = asBinned(bin(listOf(entry("2024-02-29", 300)), "2024-02-28", "2024-03-01"))
        assertEquals(3, leap.cells.size)
        assertEquals(300L, leap.cellOn("2024-02-29").seconds)
        val common = asBinned(bin(listOf(entry("2023-02-28", 300)), "2023-02-28", "2023-03-01"))
        assertEquals(2, common.cells.size)
        assertFalse(common.cells.any { it.date == "2023-02-29" })
    }

    @Test
    fun missingDayIsBackfilledWithSilk() {
        val binned = asBinned(bin(listOf(entry("2026-03-03", 900)), "2026-03-02", "2026-03-08"))
        assertEquals(7, binned.cells.size)
        val missing = binned.cellOn("2026-03-08")
        assertTrue(missing.backfilled)
        assertEquals(0L, missing.seconds)
        assertEquals(HeatColor.SILK.label, missing.color)
        assertEquals(6, binned.emptyDays.size)
    }

    @Test
    fun negativeDurationTracedAndZeroed() {
        val binned = asBinned(bin(listOf(entry("2026-03-02", -5)), "2026-03-02", "2026-03-02"))
        val cell = binned.cells.first()
        assertFalse(cell.backfilled)
        assertEquals(0L, cell.seconds)
        assertEquals(HeatColor.PAPER.label, cell.color)
        assertEquals(1, binned.dirtyTraces.size)
        assertEquals(ReadingHeatmapBinner.REASON_NEGATIVE, binned.dirtyTraces.first().reason)
        assertEquals(-5L, binned.dirtyTraces.first().reportedSeconds)
    }

    @Test
    fun overflowDurationClampedAndTraced() {
        val binned = asBinned(bin(listOf(entry("2026-03-02", 864_000L)), "2026-03-02", "2026-03-02"))
        assertEquals(ReadingHeatmapBinner.MAX_DURATION_SECONDS, binned.cells.first().seconds)
        assertEquals(1, binned.dirtyTraces.size)
        assertEquals(ReadingHeatmapBinner.REASON_OVERFLOW, binned.dirtyTraces.first().reason)
        assertEquals(864_000L, binned.dirtyTraces.first().reportedSeconds)
    }

    @Test
    fun allZeroRecordedDaysReturnPaperWhiteAndNullMaxDay() {
        val binned = asBinned(bin(
            listOf(entry("2026-03-02", 0), entry("2026-03-03", 0)),
            "2026-03-02", "2026-03-03",
        ))
        assertNull(binned.maxDay)
        assertEquals(0L, binned.totalSeconds)
        assertTrue(binned.cells.all { it.color == HeatColor.PAPER.label && it.tier == 0 })
        assertEquals(listOf("2026-03-02", "2026-03-03"), binned.emptyDays)
    }

    @Test
    fun relativeBinningLowerTierAzuriteTopGold() {
        val binned = asBinned(bin(
            listOf(entry("2026-03-02", 3600), entry("2026-03-03", 1800)),
            "2026-03-02", "2026-03-03",
        ))
        val top = binned.cellOn("2026-03-02")
        val lower = binned.cellOn("2026-03-03")
        assertEquals(3, top.tier)
        assertEquals(HeatColor.GOLD.label, top.color)
        assertEquals(2, lower.tier)
        assertEquals(HeatColor.AZURITE.label, lower.color)
    }

    @Test
    fun sundayAnchorRowMapping() {
        val binned = asBinned(bin(
            listOf(entry("2026-03-08", 600), entry("2026-03-09", 300)),
            "2026-03-08", "2026-03-09", anchor = WeekAnchor.SUNDAY,
        ))
        assertEquals(0, binned.cellOn("2026-03-08").row)
        // SUNDAY 锚点行序周日=0…周六=6，周一落第 1 行（枚举 KDoc 明文）。
        assertEquals(1, binned.cellOn("2026-03-09").row)
        assertEquals(0, binned.cellOn("2026-03-09").col)
    }

    @Test
    fun tiedMaxPicksEarlierDate() {
        val binned = asBinned(bin(
            listOf(entry("2026-03-04", 700), entry("2026-03-02", 700)),
            "2026-03-02", "2026-03-04",
        ))
        assertEquals("2026-03-02", binned.maxDay?.date)
        assertEquals(700L, binned.maxDay?.seconds)
    }

    @Test
    fun malformedEntryDateTracedAndSkipped() {
        val binned = asBinned(bin(listOf(entry("2026/03/02", 600)), "2026-03-02", "2026-03-02"))
        assertTrue(binned.cells.first().backfilled)
        assertEquals(1, binned.dirtyTraces.size)
        assertEquals(ReadingHeatmapBinner.REASON_BAD_DATE, binned.dirtyTraces.first().reason)
    }

    @Test
    fun sameInputProducesDeterministicOutcome() {
        val entries = listOf(entry("2026-03-02", 600), entry("2026-03-05", 120))
        val first = asBinned(bin(entries, "2026-03-02", "2026-03-08"))
        val second = asBinned(bin(entries, "2026-03-02", "2026-03-08"))
        assertEquals(first.cells, second.cells)
        assertEquals(first.totalSeconds, second.totalSeconds)
        assertEquals(first.maxDay, second.maxDay)
    }

    @Test
    fun geometryPassedThrough() {
        val binned = asBinned(bin(
            listOf(entry("2026-03-02", 600)), "2026-03-02", "2026-03-02",
            cellEdge = 16, gap = 5,
        ))
        assertEquals(16, binned.geometry.cellEdge)
        assertEquals(5, binned.geometry.gap)
        assertEquals(WeekAnchor.MONDAY, binned.geometry.anchor)
    }

    @Test
    fun duplicateSameDateKeepsLarger() {
        val binned = asBinned(bin(
            listOf(entry("2026-03-02", 300), entry("2026-03-02", 900)),
            "2026-03-02", "2026-03-02",
        ))
        assertEquals(900L, binned.cells.first().seconds)
        assertEquals(900L, binned.totalSeconds)
    }

    @Test
    fun hundredThousandDayRangeCompletesWithoutCrash() {
        val start = "2026-01-01"
        val end = LocalDate.parse(start).plusDays(99_999).toString()
        val binned = asBinned(bin(listOf(entry(start, 600)), start, end))
        assertEquals(100_000, binned.cells.size)
        assertEquals(start, binned.cells.first().date)
        assertEquals(end, binned.cells.last().date)
    }
}
