package io.legado.app.ui.screenshot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ScreenshotStitchPlanner] 纯函数单测：逐 sealed 分支与六类边界推演空段表、负重叠、
 * 非正段高、跳号 / 重号、段高不齐、重叠吃光段高与合计溢出，另验拼接顺序与有效高度
 * 合计口径。纯 JVM，不引平台 / 视图类型；断言都打到状态类型、原因码、顺序序列与合计
 * 高度，可失败；无 `@Ignore`、无空断言。
 */
class ScreenshotStitchPlannerTest {

    private fun plan(
        segments: List<ScreenshotSegment>,
        overlap: Int = 20,
    ): ScreenshotStitchDecision = ScreenshotStitchPlanner.plan(segments, overlap)

    private fun accepted(decision: ScreenshotStitchDecision): ScreenshotStitchDecision.Accepted =
        decision as ScreenshotStitchDecision.Accepted

    private fun rejected(decision: ScreenshotStitchDecision): ScreenshotStitchDecision.Rejected =
        decision as ScreenshotStitchDecision.Rejected

    private fun segment(order: Int, height: Int = 300): ScreenshotSegment =
        ScreenshotSegment(order = order, height = height)

    @Test
    fun `single segment accepts with full height`() {
        val decision = accepted(plan(listOf(segment(0))))

        assertEquals(1, decision.segmentCount)
        assertEquals(300, decision.segmentHeight)
        assertEquals(300L, decision.totalEffectiveHeight)
        assertEquals(listOf(0), decision.orderedOrders)
    }

    @Test
    fun `two segments accept and deduct overlap once`() {
        val decision = accepted(plan(listOf(segment(0), segment(1))))

        assertEquals(2, decision.segmentCount)
        assertEquals(580L, decision.totalEffectiveHeight)
    }

    @Test
    fun `three segments accept with ascending stitch order`() {
        val decision = accepted(
            plan(listOf(segment(0), segment(1), segment(2))),
        )

        assertEquals(3, decision.segmentCount)
        assertEquals(listOf(0, 1, 2), decision.orderedOrders)
        assertEquals(860L, decision.totalEffectiveHeight)
    }

    @Test
    fun `unsorted input plans ascending by order`() {
        val decision = accepted(
            plan(listOf(segment(2), segment(0), segment(1))),
        )

        assertEquals(listOf(0, 1, 2), decision.orderedOrders)
        assertEquals(860L, decision.totalEffectiveHeight)
    }

    @Test
    fun `zero overlap sums every full segment height`() {
        val decision = accepted(
            plan(listOf(segment(0), segment(1), segment(2)), overlap = 0),
        )

        assertEquals(900L, decision.totalEffectiveHeight)
    }

    @Test
    fun `empty segment list rejects as zero segment count`() {
        val decision = rejected(plan(emptyList()))

        assertEquals(StitchRejectReason.EMPTY_SEGMENTS, decision.reason)
    }

    @Test
    fun `negative overlap rejects`() {
        val decision = rejected(plan(listOf(segment(0), segment(1)), overlap = -5))

        assertEquals(StitchRejectReason.NEGATIVE_OVERLAP, decision.reason)
    }

    @Test
    fun `overlap equal to segment height rejects`() {
        val decision = rejected(plan(listOf(segment(0), segment(1)), overlap = 300))

        assertEquals(StitchRejectReason.OVERLAP_EXCEEDS_HEIGHT, decision.reason)
    }

    @Test
    fun `overlap greater than segment height rejects`() {
        val decision = rejected(plan(listOf(segment(0), segment(1)), overlap = 420))

        assertEquals(StitchRejectReason.OVERLAP_EXCEEDS_HEIGHT, decision.reason)
    }

    @Test
    fun `gapped sequence rejects missing middle segment`() {
        val decision = rejected(plan(listOf(segment(0), segment(2))))

        assertEquals(StitchRejectReason.GAPPED_SEQUENCE, decision.reason)
    }

    @Test
    fun `duplicate order rejects as repeated index`() {
        val decision = rejected(plan(listOf(segment(0), segment(0))))

        assertEquals(StitchRejectReason.GAPPED_SEQUENCE, decision.reason)
    }

    @Test
    fun `sequence starting away from zero rejects`() {
        val decision = rejected(plan(listOf(segment(1), segment(2))))

        assertEquals(StitchRejectReason.GAPPED_SEQUENCE, decision.reason)
    }

    @Test
    fun `mismatched segment height rejects`() {
        val decision = rejected(
            plan(listOf(segment(0, height = 300), segment(1, height = 320))),
        )

        assertEquals(StitchRejectReason.UNIFORM_HEIGHT_MISMATCH, decision.reason)
    }

    @Test
    fun `zero segment height rejects`() {
        val decision = rejected(plan(listOf(segment(0, height = 0))))

        assertEquals(StitchRejectReason.INVALID_SEGMENT_HEIGHT, decision.reason)
    }

    @Test
    fun `negative segment height rejects`() {
        val decision = rejected(plan(listOf(segment(0, height = -12))))

        assertEquals(StitchRejectReason.INVALID_SEGMENT_HEIGHT, decision.reason)
    }

    @Test
    fun `total height over budget rejects as overflow`() {
        val decision = rejected(
            plan(listOf(segment(0, height = 600_000), segment(1, height = 600_000)), overlap = 0),
        )

        assertEquals(StitchRejectReason.TOTAL_HEIGHT_OVERFLOW, decision.reason)
    }

    @Test
    fun `empty list gate precedes negative overlap gate`() {
        val decision = rejected(plan(emptyList(), overlap = -1))

        assertEquals(StitchRejectReason.EMPTY_SEGMENTS, decision.reason)
    }

    @Test
    fun `negative overlap gate precedes invalid height gate`() {
        val decision = rejected(
            plan(listOf(segment(0, height = -8), segment(1, height = -8)), overlap = -3),
        )

        assertEquals(StitchRejectReason.NEGATIVE_OVERLAP, decision.reason)
    }

    @Test
    fun `accepted carries overlap and uniform height`() {
        val decision = accepted(plan(listOf(segment(0), segment(1)), overlap = 40))

        assertEquals(40, decision.overlap)
        assertEquals(300, decision.segmentHeight)
        assertEquals(560L, decision.totalEffectiveHeight)
    }

    @Test
    fun `rejected message is non blank for every reject reason`() {
        val cases = listOf(
            { plan(emptyList()) },
            { plan(listOf(segment(0), segment(1)), overlap = -1) },
            { plan(listOf(segment(0, height = 0))) },
            { plan(listOf(segment(0), segment(2))) },
            { plan(listOf(segment(0, 300), segment(1, 320))) },
            { plan(listOf(segment(0), segment(1)), overlap = 300) },
            { plan(listOf(segment(0, 600_000), segment(1, 600_000)), overlap = 0) },
        )

        cases.forEach { factory ->
            val rejected = rejected(factory())
            assertTrue(rejected.message.isNotBlank())
        }
    }
}
