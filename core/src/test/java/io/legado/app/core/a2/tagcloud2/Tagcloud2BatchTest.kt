package io.legado.app.core.a2.tagcloud2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tagcloud2 三件（CloudPlanner / CloudPacker / CloudLayoutStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：权重降序分三档、行优先装箱；空集合与行列参数非法落
 * invalid 空槽位表；脏权重钳零；空名跳过；超容量溢出降档并以 -1 坐标留痕；
 * 档带边界、降档下限与坐标换算逐项对账；统计装箱、溢出、非法计数与平均权重。
 */
class Tagcloud2BatchTest {

    /** 正常：标签装入容量内，落 Assumed，槽位按行优先排列。 */
    @Test
    fun tagsFitCapacityAreAssumed() {
        val outcome = CloudPlanner.plan(
            tags = listOf(CloudTag("甲", 80), CloudTag("乙", 50), CloudTag("丙", 20)),
            columns = 2,
            maxRows = 2,
        )
        assertTrue(outcome is CloudOutcome.Assumed)
        val assumed = outcome as CloudOutcome.Assumed
        assertEquals(3, assumed.slots.size)
        assertEquals(0, assumed.slots[0].row)
        assertEquals(0, assumed.slots[0].col)
        assertEquals(0, assumed.slots[1].row)
        assertEquals(1, assumed.slots[1].col)
    }

    /** 正常：行优先坐标换算，第二行首列序号落在行 1 列 0。 */
    @Test
    fun rowMajorCoordinates() {
        val outcome = CloudPlanner.plan(
            tags = listOf(
                CloudTag("甲", 80), CloudTag("乙", 50),
                CloudTag("丙", 20), CloudTag("丁", 10),
            ),
            columns = 2,
            maxRows = 2,
        )
        val slots = (outcome as CloudOutcome.Assumed).slots
        assertEquals(1, slots[2].row)
        assertEquals(0, slots[2].col)
        assertEquals(1, slots[3].row)
        assertEquals(1, slots[3].col)
    }

    /** 正常：重头标签进高档，轻量标签进低档。 */
    @Test
    fun weightMapsToTier() {
        val outcome = CloudPlanner.plan(
            tags = listOf(CloudTag("重", 90), CloudTag("轻", 5)),
            columns = 2,
            maxRows = 1,
        )
        val slots = (outcome as CloudOutcome.Assumed).slots
        assertEquals(0, slots[0].tier)
        assertEquals(2, slots[1].tier)
    }

    /** 非法：空标签集合落 Invalid，回退槽位表为空，不抛异常。 */
    @Test
    fun emptyTagSetIsInvalid() {
        val outcome = CloudPlanner.plan(emptyList(), columns = 3, maxRows = 2)
        assertTrue(outcome is CloudOutcome.Invalid)
        assertTrue((outcome as CloudOutcome.Invalid).fallbackSlots.isEmpty())
    }

    /** 非法：列数 ≤0 落 Invalid，原因外露。 */
    @Test
    fun nonPositiveColumnsIsInvalid() {
        val outcome = CloudPlanner.plan(listOf(CloudTag("甲", 10)), columns = 0, maxRows = 2)
        assertTrue(outcome is CloudOutcome.Invalid)
        assertTrue((outcome as CloudOutcome.Invalid).reason.contains("列数"))
    }

    /** 非法：行数上限 ≤0 落 Invalid。 */
    @Test
    fun nonPositiveRowsIsInvalid() {
        val outcome = CloudPlanner.plan(listOf(CloudTag("甲", 10)), columns = 3, maxRows = -1)
        assertTrue(outcome is CloudOutcome.Invalid)
    }

    /** 边界：负权重钳零并落 Clamped，标签仍装箱。 */
    @Test
    fun negativeWeightClampedToZero() {
        val outcome = CloudPlanner.plan(
            tags = listOf(CloudTag("甲", -30), CloudTag("乙", 40)),
            columns = 2,
            maxRows = 1,
        )
        assertTrue(outcome is CloudOutcome.Clamped)
        val clamped = outcome as CloudOutcome.Clamped
        assertTrue(clamped.reason.contains("权重"))
        assertEquals(0, clamped.slots.first { it.name == "甲" }.weight)
    }

    /** 边界：纯空白名标签全部跳过后，落 Invalid 空槽位表。 */
    @Test
    fun blankNamesLeaveInvalid() {
        val outcome = CloudPlanner.plan(
            tags = listOf(CloudTag("   ", 10), CloudTag("", 5)),
            columns = 2,
            maxRows = 1,
        )
        assertTrue(outcome is CloudOutcome.Invalid)
    }

    /** 溢出：标签数超容量，多余条目降档，坐标记 -1 留痕，落 Clamped。 */
    @Test
    fun overflowTagsAreDowngraded() {
        val outcome = CloudPlanner.plan(
            tags = listOf(
                CloudTag("甲", 80), CloudTag("乙", 70),
                CloudTag("丙", 60), CloudTag("丁", 50),
                CloudTag("戊", 40),
            ),
            columns = 2,
            maxRows = 2,
        )
        assertTrue(outcome is CloudOutcome.Clamped)
        val clamped = outcome as CloudOutcome.Clamped
        assertTrue(clamped.downgraded)
        val overflow = clamped.slots.filter { it.row == -1 }
        assertEquals(1, overflow.size)
        assertEquals(-1, overflow.first().col)
        assertTrue(overflow.first().tier >= 1)
    }

    /** 对账：容量内装箱数与溢出数之和等于标签总数。 */
    @Test
    fun placedAndOverflowSumToTotal() {
        val outcome = CloudPlanner.plan(
            tags = listOf(
                CloudTag("甲", 80), CloudTag("乙", 70),
                CloudTag("丙", 60), CloudTag("丁", 50),
                CloudTag("戊", 40), CloudTag("己", 30),
            ),
            columns = 2,
            maxRows = 2,
        )
        val slots = when (outcome) {
            is CloudOutcome.Assumed -> outcome.slots
            is CloudOutcome.Clamped -> outcome.slots
            is CloudOutcome.Invalid -> error("不应落 Invalid")
        }
        assertEquals(6, slots.size)
        assertEquals(4, slots.count { it.row >= 0 })
        assertEquals(2, slots.count { it.row == -1 })
    }

    /** 辅助件：最大权重 ≤0 时三档带都收在 0 权重，不除零。 */
    @Test
    fun zeroMaxWeightBandsStayZero() {
        val bands = CloudPacker.bands(0)
        assertEquals(3, bands.size)
        bands.forEach { assertEquals(0, it.minWeight) }
    }

    /** 辅助件：权重落在档带外回低档，不抛错。 */
    @Test
    fun tierOutsideBandFallsBackLow() {
        val bands = CloudPacker.bands(90)
        assertEquals(2, CloudPacker.tierOf(-7, bands))
    }

    /** 辅助件：低档下压停留，不回绕到高档。 */
    @Test
    fun downgradeStaysAtLow() {
        assertEquals(1, CloudPacker.downgrade(0))
        assertEquals(2, CloudPacker.downgrade(1))
        assertEquals(2, CloudPacker.downgrade(2))
    }

    /** 辅助件：行列坐标换算；列数非正回 0 不崩。 */
    @Test
    fun cellHelpersComputeRowCol() {
        assertEquals(2, CloudPacker.rowOf(5, 2))
        assertEquals(1, CloudPacker.colOf(5, 2))
        assertEquals(0, CloudPacker.rowOf(3, 0))
        assertEquals(0, CloudPacker.colOf(3, 0))
    }

    /** 对账：装箱、溢出、非法计数与平均权重逐项对账，空基线归零不除零。 */
    @Test
    fun statsRecordPlacedOverflowInvalidAndAverage() {
        val recorder = CloudLayoutStatsRecorder()
        recorder.recordPlaced(80)
        recorder.recordPlaced(40)
        recorder.recordOverflow()
        recorder.recordInvalid()
        val stats = recorder.snapshot()
        assertEquals(3L, stats.tagCount)
        assertEquals(2L, stats.placedCount)
        assertEquals(1L, stats.overflowCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(60.0, stats.averageWeight, 1e-9)

        assertEquals(0L, CloudLayoutStats.EMPTY.tagCount)
        assertEquals(0.0, CloudLayoutStats.EMPTY.averageWeight, 1e-9)
        assertEquals(0.0, CloudLayoutStatsRecorder().snapshot().averageWeight, 1e-9)
    }
}
