package io.legado.app.core.text.layout.chronicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节气定气求解单测（纯 JVM，只用 org.junit 与 Kotlin 标准库）。
 *
 * 覆盖派单十一条：①日序越界钳界标 clamped；②年份越界标 assumed；③黄经归一标
 * normalized；④非法黄经归 0 标 assumed 且 invalid；⑤termAt 左闭右开、越界 invalid；
 * ⑥立春 315° 且每节递进 15°；⑦solve 残差收敛；⑧迭代超限标 notConverged 返近似；
 * ⑨年界外侧标 yearCross；⑩每节气三候、末候偏移、缺名占位标 unnamed；⑪统计与输入一致、
 * Empty 归零。
 */
class ChronicleKernelTest {

    // ① 日序 <1 或 >366 钳到边界并标 clamped，不抛异常。
    @Test
    fun dayOfYearOutOfRange_clampedToBoundary() {
        val low = solarLongitude(2024, 0)
        assertTrue(low.clamped)
        assertEquals(1, low.dayOfYear)

        val high = solarLongitude(2024, 400)
        assertTrue(high.clamped)
        assertEquals(366, high.dayOfYear)

        assertFalse(low.assumed)
    }

    // ② 年份越出 1900–2100 标 assumed，区间内不标。
    @Test
    fun yearOutOfRange_markedAssumed() {
        assertTrue(solarLongitude(1800, 100).assumed)
        assertTrue(solarLongitude(2200, 100).assumed)
        assertFalse(solarLongitude(2024, 100).assumed)
    }

    // ③ 黄经回卷归一到 [0, 360) 标 normalized；原值已在区间内不标。
    @Test
    fun longitudeNormalizedToCircle_markedNormalized() {
        val wrappedUp = normalizeLongitude(370.0)
        assertTrue(wrappedUp.normalized)
        assertEquals(10.0, wrappedUp.value, 0.001)

        val wrappedDown = normalizeLongitude(-20.0)
        assertTrue(wrappedDown.normalized)
        assertEquals(340.0, wrappedDown.value, 0.001)

        val inside = normalizeLongitude(45.0)
        assertFalse(inside.normalized)
        assertEquals(45.0, inside.value, 0.001)
    }

    // ④ 非法黄经（NaN / ±Infinity）判 invalid，归 0 并标 assumed。
    @Test
    fun invalidLongitude_fallsBackToZero_markedAssumed() {
        val nan = normalizeLongitude(Double.NaN)
        assertTrue(nan.invalid)
        assertEquals(0.0, nan.value, 0.0)
        assertTrue(nan.assumed)

        val inf = normalizeLongitude(Double.POSITIVE_INFINITY)
        assertTrue(inf.invalid)
        assertTrue(inf.assumed)
    }

    // ⑤ termAt 区间左闭右开：边界归右节，非法输入标 invalid。
    @Test
    fun termAt_isHalfOpenAndInvalidOutOfRange() {
        assertEquals("立春", termAt(315.0).term?.name)
        assertEquals("雨水", termAt(330.0).term?.name)
        assertEquals("春分", termAt(0.0).term?.name)
        assertEquals("雨水", termAt(344.99).term?.name)
        assertTrue(termAt(Double.NaN).invalid)
    }

    // ⑥ 立春锚 315°，二十四节每节黄经递进 15°，春夏秋冬各六。
    @Test
    fun termsAnchoredAt315_stepByFifteen() {
        assertEquals(315.0, Terms.first().longitude, 0.001)
        assertEquals(24, Terms.size)
        for (i in 1 until Terms.size) {
            val step = (Terms[i].longitude - Terms[i - 1].longitude + 360.0) % 360.0
            assertEquals(15.0, step, 0.001)
        }
        Season.values().forEach { season ->
            assertEquals(6, Terms.count { it.season == season })
        }
    }

    // ⑦ 定气求解收敛：残差绝对值小于 0.01°，且落到合理日序区间。
    @Test
    fun solveConvergesWithinResidualTolerance() {
        val vernal = Terms.first { it.name == "春分" }
        val result = solve(2024, vernal)
        assertTrue(result.converged)
        assertTrue(result.residual < 0.01)

        val solstice = Terms.first { it.name == "冬至" }
        val winter = solve(2024, solstice)
        assertTrue(winter.converged)
        assertTrue(winter.residual < 0.01)
    }

    // ⑧ 迭代上限耗尽：标 notConverged，返回有限最佳近似，不死循环。
    @Test
    fun solveExhaustingIteration_markedNotConverged_returnsApproximation() {
        val term = Terms[3]
        val result = solve(2024, term, maxIterations = 0)
        assertTrue(result.notConverged)
        assertFalse(result.converged)
        assertTrue(result.dayOfYear.isFinite())
        assertTrue(result.dayOfYear in 1.0..366.0)
    }

    // ⑨ 日序落到年界外侧：反解年份与请求年份不符，标 yearCross。
    @Test
    fun dateOutsideYearBoundary_markedYearCross() {
        val cross = dateFor(2024, 367.0)
        assertTrue(cross.yearCross)
        val inYear = dateFor(2024, 100.0)
        assertFalse(inYear.yearCross)
    }

    // ⑩ 每节气三候；末候偏移 10–15；候名缺失用「第 N 候」占位标 unnamed；越界 invalid。
    @Test
    fun houThreePerTerm_lastHouOffsetAndUnnamedPlaceholder() {
        for (termIndex in 0 until Terms.size) {
            for (houIndex in 0..2) {
                assertFalse(houOf(termIndex, houIndex).invalid)
            }
        }
        val last = assertNotNull(houOf(0, 2).hou)
        assertEquals(10, last.startOffset)
        assertEquals(15, last.endOffset)

        assertTrue(houOf(Terms.size, 0).invalid)
        assertTrue(houOf(0, 3).invalid)

        val (label, unnamed) = resolveLabel(null, 2)
        assertTrue(unnamed)
        assertEquals("第 3 候", label)
    }

    // ⑪ 统计与入账输入一致；Empty 全零。
    @Test
    fun statsMatchInputs_andEmptyIsZero() {
        val collector = ChronicleCollector()
        val first = solve(2024, Terms[3])
        val second = solve(1700, Terms[9], maxIterations = 0)
        collector.recordSolve(first)
        collector.recordSolve(second)
        collector.markClamped()
        collector.markNormalized()
        collector.markUnnamed()
        collector.markInvalid()

        val stats = collector.snapshot()
        assertEquals(2, stats.solveCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.notConvergedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.normalizedCount)
        assertEquals(1, stats.unnamedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.coveredTermCount)
        assertTrue(stats.avgIterations >= 0.0)
        assertTrue(stats.maxResidual >= 0.0)

        val empty = ChronicleStats.Empty
        assertEquals(0, empty.solveCount)
        assertEquals(0, empty.invalidCount)
        assertEquals(0, empty.assumedCount)
        assertEquals(0, empty.clampedCount)
        assertEquals(0, empty.normalizedCount)
        assertEquals(0, empty.notConvergedCount)
        assertEquals(0, empty.yearCrossCount)
        assertEquals(0, empty.unnamedCount)
        assertEquals(0.0, empty.avgIterations, 0.0)
        assertEquals(0.0, empty.maxResidual, 0.0)
        assertEquals(0, empty.coveredTermCount)
    }
}
