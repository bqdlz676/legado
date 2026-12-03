package io.legado.app.ui.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 表头吸顶判定器单测：吸顶 / 回弹主路径，六类拒绝边界，滞回带与快甩阈值严格比较，
 * 偏移换算值与常数锚点。纯 JVM，不引平台 / 视图类型；断言既断状态类型也断原因码与偏移取值。
 */
class StickyHeaderJudgerTest {

    private fun geometry(
        headerHeightPx: Float = 100f,
        contentHeightPx: Float = 1000f,
        releaseBackFraction: Float = StickyHeaderTokens.RELEASE_BACK_FRACTION,
        flickVelocityPxPerSec: Float = StickyHeaderTokens.FLICK_VELOCITY_PX_PER_SEC,
    ) = StickyHeaderGeometry(
        headerHeightPx = headerHeightPx,
        contentHeightPx = contentHeightPx,
        releaseBackFraction = releaseBackFraction,
        flickVelocityPxPerSec = flickVelocityPxPerSec,
    )

    private fun frame(token: Long, scroll: Float, velocity: Float = 0f) =
        StickyFrame(frameToken = token, scrollOffsetPx = scroll, velocityPxPerSec = velocity)

    private fun rejected(result: StickyHeaderDecision): StickyHeaderDecision.Rejected =
        result as StickyHeaderDecision.Rejected

    private fun stuck(result: StickyHeaderDecision): StickyHeaderDecision.Stuck =
        result as StickyHeaderDecision.Stuck

    private fun unstuck(result: StickyHeaderDecision): StickyHeaderDecision.Unstuck =
        result as StickyHeaderDecision.Unstuck

    /** 表头高度非正：几何非法，拒绝态保留未吸顶相位。 */
    @Test
    fun `header height non positive rejects`() {
        val judger = StickyHeaderJudger(geometry(headerHeightPx = 0f))
        val result = rejected(judger.judge(frame(1, 40f)))
        assertEquals(StickyHeaderRejectReason.HEADER_HEIGHT_NOT_POSITIVE, result.reason)
        assertEquals(StickyHeaderPhase.UNSTUCK, result.retainedPhase)
    }

    /** 滞回比例为 0：阈值越界拒绝。 */
    @Test
    fun `release fraction zero rejects`() {
        val judger = StickyHeaderJudger(geometry(releaseBackFraction = 0f))
        val result = rejected(judger.judge(frame(1, 40f)))
        assertEquals(StickyHeaderRejectReason.RELEASE_THRESHOLD_OUT_OF_RANGE, result.reason)
    }

    /** 滞回比例为 1：阈值越界拒绝。 */
    @Test
    fun `release fraction one rejects`() {
        val judger = StickyHeaderJudger(geometry(releaseBackFraction = 1f))
        val result = rejected(judger.judge(frame(1, 40f)))
        assertEquals(StickyHeaderRejectReason.RELEASE_THRESHOLD_OUT_OF_RANGE, result.reason)
    }

    /** 快甩速度阈值为负：阈值越界拒绝。 */
    @Test
    fun `negative flick velocity rejects`() {
        val judger = StickyHeaderJudger(geometry(flickVelocityPxPerSec = -1f))
        val result = rejected(judger.judge(frame(1, 40f)))
        assertEquals(StickyHeaderRejectReason.RELEASE_THRESHOLD_OUT_OF_RANGE, result.reason)
    }

    /** 内容总高为空：拒绝出偏移。 */
    @Test
    fun `empty content rejects`() {
        val judger = StickyHeaderJudger(geometry(contentHeightPx = 0f))
        val result = rejected(judger.judge(frame(1, 40f)))
        assertEquals(StickyHeaderRejectReason.EMPTY_CONTENT_WHEN_STUCK, result.reason)
    }

    /** 滚动量为负：非法帧，相位保留未吸顶。 */
    @Test
    fun `negative scroll rejects`() {
        val judger = StickyHeaderJudger(geometry())
        val result = rejected(judger.judge(frame(1, -5f)))
        assertEquals(StickyHeaderRejectReason.SCROLL_OFFSET_NEGATIVE, result.reason)
        assertEquals(StickyHeaderPhase.UNSTUCK, result.retainedPhase)
    }

    /** 滚动量超过内容总高：非法帧。 */
    @Test
    fun `scroll beyond content rejects`() {
        val judger = StickyHeaderJudger(geometry(contentHeightPx = 1000f))
        val result = rejected(judger.judge(frame(1, 1001f)))
        assertEquals(StickyHeaderRejectReason.SCROLL_OFFSET_EXCEEDS_CONTENT, result.reason)
    }

    /** 同帧重复判定：重复帧标识拒绝，不二次迁移。 */
    @Test
    fun `duplicate frame token rejects`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 40f))
        val result = rejected(judger.judge(frame(1, 60f)))
        assertEquals(StickyHeaderRejectReason.DUPLICATE_FRAME, result.reason)
    }

    /** 拒绝帧不推进帧标识：同一标识改正后重发可判合法。 */
    @Test
    fun `rejected frame does not advance token`() {
        val judger = StickyHeaderJudger(geometry())
        rejected(judger.judge(frame(7, -5f)))
        val result = judger.judge(frame(7, 40f))
        assertTrue(result is StickyHeaderDecision.Unstuck)
    }

    /** 表头高度以内：未吸顶，偏移随滚动上滑。 */
    @Test
    fun `below header stays unstuck`() {
        val judger = StickyHeaderJudger(geometry())
        val result = unstuck(judger.judge(frame(1, 40f)))
        assertEquals(-40f, result.slidingHeaderOffsetPx, 1e-6f)
    }

    /** 恰好滚到表头底部：吸顶。 */
    @Test
    fun `at header bottom sticks`() {
        val judger = StickyHeaderJudger(geometry())
        val result = stuck(judger.judge(frame(1, 100f)))
        assertEquals(0f, result.pinnedHeaderOffsetPx, 1e-6f)
    }

    /** 差一点未到表头底部：仍未吸顶。 */
    @Test
    fun `just below header bottom stays unstuck`() {
        val judger = StickyHeaderJudger(geometry())
        val result = unstuck(judger.judge(frame(1, 99.9f)))
        assertEquals(-99.9f, result.slidingHeaderOffsetPx, 1e-6f)
    }

    /** 吸顶后表头固定顶部，内容偏移按表头高度回算。 */
    @Test
    fun `stuck offset conversion`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 100f))
        val result = stuck(judger.judge(frame(2, 200f)))
        assertEquals(0f, result.pinnedHeaderOffsetPx, 1e-6f)
        assertEquals(-100f, result.contentOffsetPx, 1e-6f)
    }

    /** 滞回带内（回落限 15px 与表头高 100px 之间）：保持吸顶不回弹。 */
    @Test
    fun `inside hysteresis band stays stuck`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 100f))
        val result = judger.judge(frame(2, 50f))
        assertTrue(result is StickyHeaderDecision.Stuck)
    }

    /** 回落到滞回限以下：解除吸顶回弹。 */
    @Test
    fun `release back below limit unsticks`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 100f))
        val result = unstuck(judger.judge(frame(2, 10f)))
        assertEquals(-10f, result.slidingHeaderOffsetPx, 1e-6f)
    }

    /** 快速上甩超过速度阈值：吸顶态提前回弹。 */
    @Test
    fun `fast upward flick unsticks`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 100f))
        val result = judger.judge(frame(2, 200f, velocity = -700f))
        assertTrue(result is StickyHeaderDecision.Unstuck)
    }

    /** 速度恰等于阈值不算快甩：保持吸顶（严格比较，与契约同口径）。 */
    @Test
    fun `flick at threshold stays stuck`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 100f))
        val result = judger.judge(frame(2, 200f, velocity = -600f))
        assertTrue(result is StickyHeaderDecision.Stuck)
    }

    /** 向下快甩不解除吸顶。 */
    @Test
    fun `downward flick stays stuck`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 100f))
        val result = judger.judge(frame(2, 200f, velocity = 700f))
        assertTrue(result is StickyHeaderDecision.Stuck)
    }

    /** 滚动量恰等于内容总高：合法帧，越表头底部吸顶。 */
    @Test
    fun `scroll at content height accepted`() {
        val judger = StickyHeaderJudger(geometry(contentHeightPx = 1000f))
        val result = judger.judge(frame(1, 1000f))
        assertTrue(result is StickyHeaderDecision.Stuck)
    }

    /** 吸顶后收到非法帧：拒绝态保留已吸顶相位。 */
    @Test
    fun `reject keeps stuck phase`() {
        val judger = StickyHeaderJudger(geometry())
        judger.judge(frame(1, 100f))
        val result = rejected(judger.judge(frame(2, -5f)))
        assertEquals(StickyHeaderRejectReason.SCROLL_OFFSET_NEGATIVE, result.reason)
        assertEquals(StickyHeaderPhase.STUCK, result.retainedPhase)
    }

    /** 常数锚点取值：滞回比例 0.15f、速度阈值 600f、容差 1e-6f。 */
    @Test
    fun `token constants match anchors`() {
        assertEquals(0.15f, StickyHeaderTokens.RELEASE_BACK_FRACTION, 1e-9f)
        assertEquals(600f, StickyHeaderTokens.FLICK_VELOCITY_PX_PER_SEC, 1e-9f)
        assertEquals(1e-6f, StickyHeaderTokens.GEOMETRY_EPSILON, 1e-12f)
        assertFalse(StickyHeaderTokens.RELEASE_BACK_FRACTION > 1f)
    }
}
