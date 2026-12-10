package io.legado.app.core.a2.thumb2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * thumb2 三件（RasterPlanner / FallbackChooser / RasterStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：合法请求按幂二采样率出 assumed；超预算逐级提率落 clamped；
 * 尺寸与预算非法落 invalid 并带兜底档，不抛异常、不返 null；裁切框按目标比例居中；
 * 降级档按严重度与内存比选档，逐级下压不回绕；统计三态计数与均值逐项对账。
 */
class Thumb2BatchTest {

    /** 正常：原图远大于目标且预算充足，落 Assumed，采样率取盖住目标的最大 2 的幂。 */
    @Test
    fun ampleBudgetPlansAssumed() {
        val request = RasterRequest(
            sourceWidth = 1200,
            sourceHeight = 1600,
            targetWidth = 300,
            targetHeight = 400,
            memoryBudgetBytes = 50L * 1024 * 1024,
            sourceBytes = 240_000L,
        )
        val outcome = RasterPlanner.plan(request)
        assertTrue(outcome is RasterOutcome.Assumed)
        val assumed = outcome as RasterOutcome.Assumed
        assertEquals(4, assumed.rate)
        assertEquals(300, assumed.outWidth)
        assertEquals(400, assumed.outHeight)
        assertTrue(assumed.estBytes > 0L)
    }

    /** 正常：宽图裁切框左右收窄并居中，框内宽高比贴近目标比。 */
    @Test
    fun wideSourceCropsCentered() {
        val request = RasterRequest(
            sourceWidth = 1600,
            sourceHeight = 800,
            targetWidth = 400,
            targetHeight = 400,
            memoryBudgetBytes = 50L * 1024 * 1024,
            sourceBytes = 100_000L,
        )
        val outcome = RasterPlanner.plan(request)
        val frame = when (outcome) {
            is RasterOutcome.Assumed -> outcome.frame
            is RasterOutcome.Clamped -> outcome.frame
            is RasterOutcome.Invalid -> error("不应落 Invalid")
        }
        assertTrue(frame.centered)
        assertEquals(0, frame.top)
        assertEquals(800, frame.bottom)
        assertTrue(frame.left >= 0)
        assertTrue(frame.right <= 1600)
    }

    /** 正常：高图裁切框上下收窄并居中，左右保留全幅。 */
    @Test
    fun tallSourceCropsCentered() {
        val request = RasterRequest(
            sourceWidth = 800,
            sourceHeight = 1600,
            targetWidth = 400,
            targetHeight = 400,
            memoryBudgetBytes = 50L * 1024 * 1024,
            sourceBytes = 100_000L,
        )
        val outcome = RasterPlanner.plan(request)
        val frame = when (outcome) {
            is RasterOutcome.Assumed -> outcome.frame
            is RasterOutcome.Clamped -> outcome.frame
            is RasterOutcome.Invalid -> error("不应落 Invalid")
        }
        assertTrue(frame.centered)
        assertEquals(0, frame.left)
        assertEquals(800, frame.right)
        assertTrue(frame.top >= 0)
        assertTrue(frame.bottom <= 1600)
    }

    /** 边界：原图小于目标，采样率保持 1，规划层不放大像素。 */
    @Test
    fun smallerSourceKeepsRateOne() {
        val request = RasterRequest(
            sourceWidth = 120,
            sourceHeight = 160,
            targetWidth = 300,
            targetHeight = 400,
            memoryBudgetBytes = 50L * 1024 * 1024,
            sourceBytes = 20_000L,
        )
        val outcome = RasterPlanner.plan(request)
        val assumed = outcome as RasterOutcome.Assumed
        assertEquals(1, assumed.rate)
        assertEquals(120, assumed.outWidth)
        assertEquals(160, assumed.outHeight)
    }

    /** 非法：原图宽 ≤0 落 Invalid，带 EMPTY 兜底档，不抛异常。 */
    @Test
    fun nonPositiveSourceWidthIsInvalid() {
        val outcome = RasterPlanner.plan(
            RasterRequest(0, 800, 300, 400, 1_000_000L, 10_000L),
        )
        assertTrue(outcome is RasterOutcome.Invalid)
        val invalid = outcome as RasterOutcome.Invalid
        assertTrue(invalid.reason.isNotEmpty())
        assertEquals(DowngradeTier.EMPTY, invalid.fallback.tier)
    }

    /** 非法：原图高 ≤0 落 Invalid，兜底档非空。 */
    @Test
    fun nonPositiveSourceHeightIsInvalid() {
        val outcome = RasterPlanner.plan(
            RasterRequest(800, -1, 300, 400, 1_000_000L, 10_000L),
        )
        assertTrue(outcome is RasterOutcome.Invalid)
        assertTrue((outcome as RasterOutcome.Invalid).fallback.rate > 0)
    }

    /** 非法：目标宽 ≤0 落 Invalid，原因外露。 */
    @Test
    fun nonPositiveTargetWidthIsInvalid() {
        val outcome = RasterPlanner.plan(
            RasterRequest(800, 800, 0, 400, 1_000_000L, 10_000L),
        )
        assertTrue(outcome is RasterOutcome.Invalid)
        assertTrue((outcome as RasterOutcome.Invalid).reason.contains("目标"))
    }

    /** 非法：目标高 ≤0 落 Invalid。 */
    @Test
    fun nonPositiveTargetHeightIsInvalid() {
        val outcome = RasterPlanner.plan(
            RasterRequest(800, 800, 300, -5, 1_000_000L, 10_000L),
        )
        assertTrue(outcome is RasterOutcome.Invalid)
    }

    /** 非法：内存预算 ≤0 落 Invalid；没有预算参照时不猜档。 */
    @Test
    fun nonPositiveBudgetIsInvalid() {
        val outcome = RasterPlanner.plan(
            RasterRequest(800, 800, 300, 400, 0L, 10_000L),
        )
        assertTrue(outcome is RasterOutcome.Invalid)
        assertTrue((outcome as RasterOutcome.Invalid).fallback.tier == DowngradeTier.EMPTY)
    }

    /** 边界：预算紧到需要提率，落 Clamped，memoryClamped 与 rateClamped 同时置位。 */
    @Test
    fun tightBudgetClampsRate() {
        val request = RasterRequest(
            sourceWidth = 1600,
            sourceHeight = 1600,
            targetWidth = 400,
            targetHeight = 400,
            memoryBudgetBytes = 64L * 1024,
            sourceBytes = 300_000L,
        )
        val outcome = RasterPlanner.plan(request)
        assertTrue(outcome is RasterOutcome.Clamped)
        val clamped = outcome as RasterOutcome.Clamped
        assertTrue(clamped.memoryClamped)
        assertTrue(clamped.rateClamped)
        assertTrue(clamped.reason.isNotEmpty())
        assertTrue(clamped.rate > 1)
    }

    /** 边界：压到最大采样率仍超预算，落 Clamped 并留 memoryClamped 标记，不抛错。 */
    @Test
    fun overflowAtMaxRateStaysClamped() {
        val request = RasterRequest(
            sourceWidth = 4096,
            sourceHeight = 4096,
            targetWidth = 4096,
            targetHeight = 4096,
            memoryBudgetBytes = 1L,
            sourceBytes = 5_000_000L,
        )
        val outcome = RasterPlanner.plan(request)
        assertTrue(outcome is RasterOutcome.Clamped)
        val clamped = outcome as RasterOutcome.Clamped
        assertTrue(clamped.memoryClamped)
        assertTrue(clamped.rate <= RasterPlanner.MAX_RATE)
    }

    /** 辅助件：严重度 0/2/99 分别落 FULL / QUARTER / EMPTY，越界夹端点。 */
    @Test
    fun severitySelectsTier() {
        assertEquals(DowngradeTier.FULL, FallbackChooser.choose(0).tier)
        assertEquals(DowngradeTier.QUARTER, FallbackChooser.choose(2).tier)
        assertEquals(DowngradeTier.EMPTY, FallbackChooser.choose(99).tier)
        assertEquals(DowngradeTier.FULL, FallbackChooser.choose(-4).tier)
    }

    /** 辅助件：逐级下压一档；已在 EMPTY 停留，不回绕到 FULL。 */
    @Test
    fun downgradeStepsDownWithoutWrap() {
        var plan = FallbackChooser.choose(0)
        repeat(4) { plan = FallbackChooser.downgrade(plan) }
        assertEquals(DowngradeTier.EMPTY, plan.tier)
        val stuck = FallbackChooser.downgrade(plan)
        assertEquals(DowngradeTier.EMPTY, stuck.tier)
    }

    /** 辅助件：内存比值按阈值落档；预算非正直接 EMPTY。 */
    @Test
    fun memoryRatioPicksTier() {
        assertEquals(DowngradeTier.FULL, FallbackChooser.tierForMemory(400, 400))
        assertEquals(DowngradeTier.HALF, FallbackChooser.tierForMemory(700, 400))
        assertEquals(DowngradeTier.QUARTER, FallbackChooser.tierForMemory(1500, 400))
        assertEquals(DowngradeTier.TINY, FallbackChooser.tierForMemory(3000, 400))
        assertEquals(DowngradeTier.EMPTY, FallbackChooser.tierForMemory(10_000, 400))
        assertEquals(DowngradeTier.EMPTY, FallbackChooser.tierForMemory(100, 0))
    }

    /** 对账：assumed/clamped/invalid 三态计数与有效样本均值逐项对账，空基线归零不除零。 */
    @Test
    fun statsRecordThreeStatesAndAverage() {
        val recorder = RasterStatsRecorder()
        recorder.recordAssumed(400_000L)
        recorder.recordClamped(200_000L)
        recorder.recordInvalid()
        val stats = recorder.snapshot()
        assertEquals(3L, stats.totalCount)
        assertEquals(1L, stats.assumedCount)
        assertEquals(1L, stats.clampedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(300_000.0, stats.averageEstBytes, 1e-9)

        val empty = RasterStats.EMPTY
        assertEquals(0L, empty.totalCount)
        assertEquals(0.0, empty.averageEstBytes, 1e-9)

        val blank = RasterStatsRecorder().snapshot()
        assertEquals(0.0, blank.averageEstBytes, 1e-9)
    }
}
