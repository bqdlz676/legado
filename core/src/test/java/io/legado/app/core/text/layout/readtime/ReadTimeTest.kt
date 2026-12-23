package io.legado.app.core.text.layout.readtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剩余阅读时长估算内核单测：速度样本剔除与取窗、默认兜底、剩余分钟折算、人话化文案、
 * 统计快照。纯 JVM 夹具，不读资产、不联网、不引用 core 任何兄弟包。
 */
class ReadTimeTest {

    /** ① 速度 ≤0 或非有限判 invalid 剔除，无有效样本时 speed 为 0。 */
    @Test
    fun `nonpositive and nonfinite speeds are invalid and dropped`() {
        val result = Speed.estimate(
            listOf(
                SpeedSample(-100.0, 1),
                SpeedSample(0.0, 2),
                SpeedSample(Double.NaN, 3),
                SpeedSample(Double.NEGATIVE_INFINITY, 4),
            ),
        )
        assertTrue(result.invalid)
        assertEquals(0.0, result.speed, 0.0)
        assertEquals(0, result.sampleCount)
        assertFalse(result.windowed)
    }

    /** ② 样本不足 3 条标 sparse，按中位数估并标 assumed。 */
    @Test
    fun `sparse sample below three uses median and assumed mark`() {
        val result = Speed.estimate(
            listOf(
                SpeedSample(300.0, 1),
                SpeedSample(500.0, 2),
            ),
        )
        assertTrue(result.sparse)
        assertTrue(result.assumed)
        assertFalse(result.windowed)
        assertEquals(400.0, result.speed, 1e-9)
    }

    /** ③ 样本够数时按序号降序取最近 5 条算中位数，标 windowed。 */
    @Test
    fun `windowed estimate takes five most recent samples median`() {
        val samples = (1L..7L).map { SpeedSample(it * 100.0, it) }
        val result = Speed.estimate(samples)
        assertFalse(result.sparse)
        assertFalse(result.assumed)
        assertTrue(result.windowed)
        assertEquals(500.0, result.speed, 1e-9)
    }

    /** ④ 速度 >3000 字/分判 outlier，钳到 3000 再参与中位数。 */
    @Test
    fun `outlier speed above cap is clamped to three thousand`() {
        val result = Speed.estimate(
            listOf(
                SpeedSample(4000.0, 1),
                SpeedSample(2000.0, 2),
                SpeedSample(1000.0, 3),
                SpeedSample(1500.0, 4),
                SpeedSample(2500.0, 5),
            ),
        )
        assertTrue(result.outlier)
        assertEquals(2000.0, result.speed, 1e-9)
    }

    /** ⑤ 默认值非法回落 400 标 assumed；走默认标 fallback；有效注入不算 fallback。 */
    @Test
    fun `illegal default falls back to four hundred with assumed and fallback marks`() {
        val bad = Default.resolve(-50.0)
        assertEquals(400.0, bad.speed, 1e-9)
        assertTrue(bad.invalid)
        assertTrue(bad.assumed)
        assertTrue(bad.fallback)

        val none = Default.resolve(null)
        assertEquals(400.0, none.speed, 1e-9)
        assertTrue(none.fallback)
        assertFalse(none.assumed)

        val ok = Default.resolve(320.0)
        assertEquals(320.0, ok.speed, 1e-9)
        assertFalse(ok.fallback)

        // 实测速度不可信时，剩余时长借用默认速度并标 fallback。
        val remain = Remain.remain(100L, 0.0)
        assertTrue(remain.fallback)
    }

    /** ⑥ remainingChars ≤0 标 done，返 0 分钟。 */
    @Test
    fun `zero or negative remaining chars mark done and return zero`() {
        val done = Remain.remain(0L, 400.0)
        assertTrue(done.done)
        assertEquals(0.0, done.minutes, 0.0)

        val negative = Remain.remain(-5L, 400.0)
        assertTrue(negative.done)
        assertEquals(0.0, negative.minutes, 0.0)
    }

    /** ⑦ 结果 <1 分钟标 underMinute，但落地返 1，数字不为 0。 */
    @Test
    fun `under minute result marks flag yet returns one minute`() {
        val result = Remain.remain(200L, 400.0)
        assertTrue(result.underMinute)
        assertEquals(1.0, result.minutes, 0.0)
        assertFalse(result.done)
    }

    /** ⑧ 估时 >600 分钟标 longHaul，照实返回不截顶。 */
    @Test
    fun `long haul estimate keeps raw minutes without capping`() {
        val result = Remain.remain(1_000_000L, 400.0)
        assertTrue(result.longHaul)
        assertEquals(2500.0, result.minutes, 1e-9)
    }

    /** ⑨ format 四档文案正确；分钟 <0 钳 0 标 clamped。 */
    @Test
    fun `format renders four tiers and clamps negative minutes`() {
        assertEquals("不足 1 分钟", Format.format(0.5).text)
        assertEquals("20 分钟", Format.format(20.0).text)
        assertEquals("1 小时 35 分", Format.format(95.0).text)
        assertEquals("1 天 1 小时", Format.format(1500.0).text)
        assertEquals("1 天", Format.format(1440.0).text)

        val clamped = Format.format(-3.0)
        assertTrue(clamped.clamped)
        assertEquals("0 分钟", clamped.text)

        val nonFinite = Format.format(Double.NaN)
        assertTrue(nonFinite.clamped)
        assertEquals("0 分钟", nonFinite.text)
    }

    /** ⑩ 文案超 12 字标 trimmed，落地截断到 12 字。 */
    @Test
    fun `overlong text is trimmed with flag`() {
        val minutes = 99999L * 1440L + 23L * 60L
        val result = Format.format(minutes.toDouble())
        assertTrue(result.trimmed)
        assertEquals(12, result.text.length)
    }

    /** ⑪ 统计计数与输入一致；空记账快照归零且 empty 为真。 */
    @Test
    fun `stats tally matches inputs and empty snapshot zeroes out`() {
        val stats = ReadTimeStats()

        val speedA = Speed.estimate(
            (1L..5L).map { SpeedSample(it * 100.0, it) },
        )
        val remainA = Remain.remain(1000L, 400.0)
        stats.recordEstimate(speedA, remainA, Format.format(remainA.minutes))

        val speedB = Speed.estimate(listOf(SpeedSample(100.0, 1)))
        val remainB = Remain.remain(200L, 0.0)
        stats.recordEstimate(speedB, remainB, Format.format(-1.0))
        stats.recordDefault(Default.resolve(null))

        val snapshot = stats.snapshot()
        assertEquals(2, snapshot.estimateCount)
        assertEquals(1, snapshot.windowedCount)
        assertEquals(1, snapshot.sparseCount)
        assertEquals(1, snapshot.assumedCount)
        assertEquals(2, snapshot.fallbackCount)
        assertEquals(1, snapshot.underMinuteCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(0, snapshot.invalidCount)
        assertEquals(0, snapshot.outlierCount)
        assertEquals(0, snapshot.doneCount)
        assertEquals(0, snapshot.longHaulCount)
        assertEquals(0, snapshot.trimmedCount)
        assertEquals(200.0, snapshot.averageSpeed, 1e-9)
        assertEquals(1.75, snapshot.averageMinutes, 1e-9)
        assertEquals(1.0, snapshot.minMinutes, 1e-9)
        assertEquals(2.5, snapshot.maxMinutes, 1e-9)
        assertFalse(snapshot.empty)

        val fresh = ReadTimeStats().snapshot()
        assertTrue(fresh.empty)
        assertEquals(0, fresh.estimateCount)
        assertEquals(0.0, fresh.averageSpeed, 0.0)
        assertEquals(0.0, fresh.averageMinutes, 0.0)
        assertEquals(0.0, fresh.minMinutes, 0.0)
        assertEquals(0.0, fresh.maxMinutes, 0.0)
        assertTrue(ReadTimeStats.EMPTY.empty)
        assertEquals(0, ReadTimeStats.EMPTY.estimateCount)
    }
}
