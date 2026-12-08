package io.legado.app.core.host.claystampblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底场景测试：覆盖空体、零肩宽、负泥料、全 NaN、极巨、极微，
 * 校验返回确定对象、钳制边界、幂等与空态统计。
 */
class ClaystampBlankHostTest {

    private val host = ClaystampBlankHost()

    @Test
    fun `空俑体回落缺省高度并标记补值`() {
        val result = host.emptyBody()
        assertEquals(BlankCode.BLANK_EMPTY, result.errorCode)
        assertEquals(BlankBounds.DEFAULT_HEIGHT, result.heightCm, 1e-9)
        assertTrue(result.filled)
    }

    @Test
    fun `零肩宽回落缺省肩宽`() {
        val result = host.zeroShoulder()
        assertEquals(BlankCode.BLANK_ZERO_SHOULDER, result.errorCode)
        assertEquals(BlankBounds.DEFAULT_SHOULDER, result.shoulderCm, 1e-9)
    }

    @Test
    fun `负泥料量钳制到泥料下限`() {
        val result = host.negativeClay()
        assertEquals(BlankCode.BLANK_NEG_CLAY, result.errorCode)
        assertEquals(BlankBounds.CLAY_MIN, result.clayKg, 1e-9)
        assertTrue(result.clamped)
    }

    @Test
    fun `参数全 NaN 整体回落缺省规格`() {
        val result = host.allNaN()
        assertEquals(BlankCode.BLANK_ALL_NAN, result.errorCode)
        assertTrue(result.heightCm.isFinite())
        assertTrue(result.shoulderCm.isFinite())
        assertTrue(result.clayKg.isFinite())
    }

    @Test
    fun `极巨输入钳制到上限`() {
        val result = host.oversized()
        assertEquals(BlankCode.BLANK_OVERSIZE, result.errorCode)
        assertTrue(result.heightCm <= BlankBounds.HEIGHT_MAX)
        assertTrue(result.shoulderCm <= BlankBounds.SHOULDER_MAX)
        assertTrue(result.clayKg <= BlankBounds.CLAY_MAX)
    }

    @Test
    fun `极微输入钳制到下限`() {
        val result = host.undersized()
        assertEquals(BlankCode.BLANK_UNDERSIZE, result.errorCode)
        assertTrue(result.heightCm >= BlankBounds.HEIGHT_MIN)
        assertTrue(result.shoulderCm >= BlankBounds.SHOULDER_MIN)
        assertTrue(result.clayKg >= BlankBounds.CLAY_MIN)
    }

    @Test
    fun `六种场景返回对象均不为空`() {
        val cases = listOf(
            host.emptyBody(),
            host.zeroShoulder(),
            host.negativeClay(),
            host.allNaN(),
            host.oversized(),
            host.undersized()
        )
        assertEquals(6, cases.size)
        for (result in cases) {
            assertFalse(result.caseLabel.isEmpty())
        }
    }

    @Test
    fun `合法输入直通不补值不钳制`() {
        val result = host.safeOf(24.0, 8.0, 6.0)
        assertEquals(BlankCode.OK_SAFE, result.errorCode)
        assertFalse(result.clamped)
        assertFalse(result.filled)
    }

    @Test
    fun `单项 NaN 其余合法按分项补缺处理`() {
        val result = host.safeOf(Double.NaN, 8.0, 6.0)
        assertEquals(BlankCode.BLANK_EMPTY, result.errorCode)
        assertEquals(BlankBounds.DEFAULT_HEIGHT, result.heightCm, 1e-9)
    }

    @Test
    fun `兜底结果数值全部有限`() {
        val cases = listOf(
            host.emptyBody(),
            host.zeroShoulder(),
            host.negativeClay(),
            host.allNaN(),
            host.oversized(),
            host.undersized()
        )
        for (result in cases) {
            assertTrue(result.heightCm.isFinite())
            assertTrue(result.shoulderCm.isFinite())
            assertTrue(result.clayKg.isFinite())
        }
    }

    @Test
    fun `同一场景两次结果一致具备幂等性`() {
        val first = host.oversized()
        val second = host.oversized()
        assertEquals(first.errorCode, second.errorCode)
        assertEquals(first.heightCm, second.heightCm, 1e-9)
        assertEquals(first.shoulderCm, second.shoulderCm, 1e-9)
        assertEquals(first.clayKg, second.clayKg, 1e-9)
    }

    @Test
    fun `空批统计返回零值不抛异常`() {
        val stats = ClaystampBlankStats()
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.clampedCount)
    }

    @Test
    fun `六场景批内计数归集正确`() {
        val stats = ClaystampBlankStats()
        val snapshots = listOf(
            BlankSnapshot(host.emptyBody()),
            BlankSnapshot(host.zeroShoulder()),
            BlankSnapshot(host.negativeClay()),
            BlankSnapshot(host.allNaN()),
            BlankSnapshot(host.oversized()),
            BlankSnapshot(host.undersized())
        )
        val summary = stats.summarize(snapshots)
        assertEquals(6, summary.total)
        assertEquals(6, summary.caseDistribution.size)
    }

    @Test
    fun `场景齐全性自检六种均命中`() {
        val stats = ClaystampBlankStats()
        val snapshots = listOf(
            BlankSnapshot(host.emptyBody()),
            BlankSnapshot(host.zeroShoulder()),
            BlankSnapshot(host.negativeClay()),
            BlankSnapshot(host.allNaN()),
            BlankSnapshot(host.oversized()),
            BlankSnapshot(host.undersized())
        )
        val presence = stats.casePresence(snapshots)
        for (hit in presence.values) {
            assertTrue(hit)
        }
    }

    @Test
    fun `直通批计入安全数量`() {
        val stats = ClaystampBlankStats()
        val snapshots = listOf(
            BlankSnapshot(host.safeOf(20.0, 6.0, 2.0)),
            BlankSnapshot(host.safeOf(30.0, 9.0, 5.0))
        )
        val summary = stats.summarize(snapshots)
        assertEquals(2, summary.safeCount)
    }

    @Test
    fun `reason lookup default note safe flag processed and triple`() {
        assertTrue(host.reasonOf(BlankCode.BLANK_EMPTY).isNotEmpty())
        assertEquals("", host.reasonOf(999))
        assertTrue(host.defaultSpecNote().contains("20"))
        assertTrue(host.isSafe(host.safeOf(20.0, 6.0, 2.0)))
        assertFalse(host.isSafe(host.emptyBody()))
        assertTrue(host.processed(host.emptyBody()))
        val triple = host.safeTriple(host.emptyBody())
        assertEquals(BlankBounds.DEFAULT_HEIGHT, triple.first, 1e-9)
        assertEquals(BlankBounds.DEFAULT_SHOULDER, triple.second, 1e-9)
        assertEquals(BlankBounds.DEFAULT_CLAY, triple.third, 1e-9)
    }

    @Test
    fun `case labels and codes fixed six`() {
        assertEquals(6, host.caseLabels().size)
        assertEquals(6, host.caseCodes().size)
    }

    @Test
    fun `stats ratios count labels codes safe list dominant fallback`() {
        val stats = ClaystampBlankStats()
        val snapshots = listOf(
            BlankSnapshot(host.safeOf(20.0, 6.0, 2.0)),
            BlankSnapshot(host.emptyBody()),
            BlankSnapshot(host.negativeClay())
        )
        val summary = stats.summarize(snapshots)
        assertEquals(3, summary.total)
        assertEquals(1, summary.safeCount)
        assertEquals(1, summary.clampedCount)
        assertEquals(1, summary.filledCount)
        assertEquals(1.0 / 3.0, stats.safeRate(snapshots), 1e-9)
        assertEquals(1.0 / 3.0, stats.clampedRate(snapshots), 1e-9)
        assertEquals(1.0 / 3.0, stats.filledRate(snapshots), 1e-9)
        assertEquals(1.0 / 3.0, stats.caseRatio(snapshots)[BlankCode.OK_SAFE]!!, 1e-9)
        assertEquals(1, stats.countOfCase(snapshots, BlankCode.BLANK_EMPTY))
        assertEquals(2, stats.fallbackCount(snapshots))
        // 三码各 1 条并列，maxByOrNull 取插入顺序首条 400（ClaystampBlankStats:128-135）
        assertEquals(BlankCode.OK_SAFE, stats.dominantCode(snapshots))
        assertTrue(stats.presentLabels(snapshots).contains("空俑体"))
        assertEquals(3, stats.presentCodes(snapshots).size)
        assertEquals(1, stats.safeList(snapshots).size)
    }

    @Test
    fun `range boundaries equality pass through`() {
        val lower = host.safeOf(BlankBounds.HEIGHT_MIN, BlankBounds.SHOULDER_MIN, BlankBounds.CLAY_MIN)
        assertEquals(BlankCode.OK_SAFE, lower.errorCode)
        val upper = host.safeOf(BlankBounds.HEIGHT_MAX, BlankBounds.SHOULDER_MAX, BlankBounds.CLAY_MAX)
        assertEquals(BlankCode.OK_SAFE, upper.errorCode)
    }

    @Test
    fun `oversize clamps to exact upper bounds`() {
        val result = host.oversized()
        assertEquals(BlankBounds.HEIGHT_MAX, result.heightCm, 1e-9)
        assertEquals(BlankBounds.SHOULDER_MAX, result.shoulderCm, 1e-9)
        assertEquals(BlankBounds.CLAY_MAX, result.clayKg, 1e-9)
    }

    @Test
    fun `undersize clamps to exact lower bounds`() {
        val result = host.undersized()
        assertEquals(BlankBounds.HEIGHT_MIN, result.heightCm, 1e-9)
        assertEquals(BlankBounds.SHOULDER_MIN, result.shoulderCm, 1e-9)
        assertEquals(BlankBounds.CLAY_MIN, result.clayKg, 1e-9)
    }

    @Test
    fun `negative shoulder closes as zero shoulder`() {
        val result = host.safeOf(20.0, -1.0, 2.0)
        assertEquals(BlankCode.BLANK_ZERO_SHOULDER, result.errorCode)
        assertEquals(BlankBounds.DEFAULT_SHOULDER, result.shoulderCm, 1e-9)
    }

    @Test
    fun `stats empty batch ratios fall back to zero`() {
        val stats = ClaystampBlankStats()
        assertEquals(0.0, stats.safeRate(emptyList()), 1e-9)
        assertEquals(0.0, stats.clampedRate(emptyList()), 1e-9)
        assertEquals(0.0, stats.filledRate(emptyList()), 1e-9)
    }
}
