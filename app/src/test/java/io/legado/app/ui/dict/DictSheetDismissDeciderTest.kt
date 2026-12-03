package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictSheetDismissDecider] 判决状态机单测：逐 sealed 分支与边界推演快甩关闭、慢推过线关闭、
 * 回弹到顶 / 回弹中间、阈值等值边界、方向冲突双低拒绝、五类非法输入拒绝、幂等、确定序、
 * 速度优先与大样本抽样。纯 JVM，不引平台 / 视图类型；断言都打到状态类型、判决类别、目标
 * 位置、原因码与快照度量，可失败。
 */
class DictSheetDismissDeciderTest {

    private val panelHeight = 800.0
    private val middleHeight = 400.0

    private fun gesture(
        displacementPx: Double,
        liftVelocityPxPerSec: Double,
        panelHeightPx: Double = panelHeight,
        pinnedAnchor: DictSheetDismissAnchor = DictSheetDismissAnchor.TOP,
        middleHeightPx: Double = middleHeight,
    ): DictSheetDismissGesture = DictSheetDismissGesture(
        displacementPx = displacementPx,
        liftVelocityPxPerSec = liftVelocityPxPerSec,
        panelHeightPx = panelHeightPx,
        pinnedAnchor = pinnedAnchor,
        middleHeightPx = middleHeightPx,
    )

    private fun decided(state: DictSheetDismissState): DictSheetDismissState.Decided =
        state as DictSheetDismissState.Decided

    private fun rejected(state: DictSheetDismissState): DictSheetDismissState.Rejected =
        state as DictSheetDismissState.Rejected

    @Test
    fun `fast flick with small displacement closes`() {
        val state = DictSheetDismissDecider.decide(gesture(displacementPx = 40.0, liftVelocityPxPerSec = 900.0))

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.CLOSE, decided(state).verdict)
        assertEquals(0.0, decided(state).targetPositionPx, 0.0)
    }

    @Test
    fun `slow push past ratio threshold closes`() {
        val state = DictSheetDismissDecider.decide(gesture(displacementPx = 200.0, liftVelocityPxPerSec = 100.0))

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.CLOSE, decided(state).verdict)
    }

    @Test
    fun `insufficient slow push pinned top snaps back to top`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = 100.0, pinnedAnchor = DictSheetDismissAnchor.TOP),
        )

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.SNAP_TOP, decided(state).verdict)
        assertEquals(panelHeight, decided(state).targetPositionPx, 0.0)
    }

    @Test
    fun `insufficient slow push pinned middle snaps back to middle`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = 100.0, pinnedAnchor = DictSheetDismissAnchor.MIDDLE),
        )

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.SNAP_MIDDLE, decided(state).verdict)
        assertEquals(middleHeight, decided(state).targetPositionPx, 0.0)
    }

    @Test
    fun `velocity exactly at lower bound does not fast close`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = DictSheetDismissPolicy.VELOCITY_LOWER_PX_PER_SEC),
        )

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.SNAP_TOP, decided(state).verdict)
    }

    @Test
    fun `displacement exactly at ratio threshold closes`() {
        val boundaryDisplacement = panelHeight * DictSheetDismissPolicy.DISMISS_RATIO
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = boundaryDisplacement, liftVelocityPxPerSec = 100.0),
        )

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.CLOSE, decided(state).verdict)
    }

    @Test
    fun `direction conflict both low rejected carrying both metrics`() {
        val state = DictSheetDismissDecider.decide(gesture(displacementPx = -20.0, liftVelocityPxPerSec = 100.0))

        assertTrue(state is DictSheetDismissState.Rejected)
        assertEquals(DictSheetDismissReasonCode.DIRECTION_CONFLICT_LOW_BOTH, rejected(state).reasonCode)
        assertEquals(-20.0, rejected(state).gesture.displacementPx, 0.0)
        assertEquals(100.0, rejected(state).gesture.liftVelocityPxPerSec, 0.0)
        assertTrue(rejected(state).reason.isNotBlank())
    }

    @Test
    fun `panel height zero rejected`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = 100.0, panelHeightPx = 0.0),
        )

        assertTrue(state is DictSheetDismissState.Rejected)
        assertEquals(DictSheetDismissReasonCode.HEIGHT_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `displacement over panel height rejected`() {
        val state = DictSheetDismissDecider.decide(gesture(displacementPx = 900.0, liftVelocityPxPerSec = 100.0))

        assertTrue(state is DictSheetDismissState.Rejected)
        assertEquals(DictSheetDismissReasonCode.DISPLACEMENT_OUT_OF_RANGE, rejected(state).reasonCode)
    }

    @Test
    fun `velocity over upper bound rejected`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = DictSheetDismissPolicy.VELOCITY_UPPER_PX_PER_SEC + 1.0),
        )

        assertTrue(state is DictSheetDismissState.Rejected)
        assertEquals(DictSheetDismissReasonCode.VELOCITY_OUT_OF_RANGE, rejected(state).reasonCode)
    }

    @Test
    fun `negative velocity rejected`() {
        val state = DictSheetDismissDecider.decide(gesture(displacementPx = 40.0, liftVelocityPxPerSec = -50.0))

        assertTrue(state is DictSheetDismissState.Rejected)
        assertEquals(DictSheetDismissReasonCode.VELOCITY_NEGATIVE, rejected(state).reasonCode)
        assertTrue(rejected(state).reason.contains("-50"))
    }

    @Test
    fun `middle height above panel rejected`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = 100.0, middleHeightPx = 900.0),
        )

        assertTrue(state is DictSheetDismissState.Rejected)
        assertEquals(DictSheetDismissReasonCode.MIDDLE_HEIGHT_OUT_OF_RANGE, rejected(state).reasonCode)
    }

    @Test
    fun `middle height below zero rejected`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = 100.0, middleHeightPx = -10.0),
        )

        assertTrue(state is DictSheetDismissState.Rejected)
        assertEquals(DictSheetDismissReasonCode.MIDDLE_HEIGHT_OUT_OF_RANGE, rejected(state).reasonCode)
    }

    @Test
    fun `repeated decide on same gesture is idempotent`() {
        val input = gesture(displacementPx = 200.0, liftVelocityPxPerSec = 100.0)
        val first = DictSheetDismissDecider.decide(input)
        val second = DictSheetDismissDecider.decide(input)

        assertEquals(first, second)
    }

    @Test
    fun `deterministic order across repeated batch evaluation`() {
        val inputs = listOf(
            gesture(40.0, 900.0),
            gesture(200.0, 100.0),
            gesture(40.0, 100.0, pinnedAnchor = DictSheetDismissAnchor.MIDDLE),
            gesture(-20.0, 100.0),
        )

        val firstPass = inputs.map { DictSheetDismissDecider.decide(it) }
        val secondPass = inputs.map { DictSheetDismissDecider.decide(it) }

        assertEquals(firstPass, secondPass)
        assertEquals(firstPass.size, secondPass.size)
    }

    @Test
    fun `velocity priority closes even when displacement below ratio`() {
        val state = DictSheetDismissDecider.decide(gesture(displacementPx = 10.0, liftVelocityPxPerSec = 1200.0))

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.CLOSE, decided(state).verdict)
    }

    @Test
    fun `close verdict ignores middle pinned anchor`() {
        val state = DictSheetDismissDecider.decide(
            gesture(displacementPx = 40.0, liftVelocityPxPerSec = 900.0, pinnedAnchor = DictSheetDismissAnchor.MIDDLE),
        )

        assertTrue(state is DictSheetDismissState.Decided)
        assertEquals(DictSheetDismissVerdict.CLOSE, decided(state).verdict)
        assertEquals(0.0, decided(state).targetPositionPx, 0.0)
    }

    @Test
    fun `reduce event mirrors decide result`() {
        val input = gesture(displacementPx = 200.0, liftVelocityPxPerSec = 100.0)
        val viaEvent = DictSheetDismissDecider.reduce(DictSheetDismissEvent.ReleaseGesture(input))

        assertEquals(DictSheetDismissDecider.decide(input), viaEvent)
    }

    @Test
    fun `large sample sampling lands in expected branch per fixture`() {
        val samples = listOf(
            gesture(40.0, 900.0) to DictSheetDismissVerdict.CLOSE,
            gesture(200.0, 100.0) to DictSheetDismissVerdict.CLOSE,
            gesture(40.0, 100.0, pinnedAnchor = DictSheetDismissAnchor.TOP) to DictSheetDismissVerdict.SNAP_TOP,
            gesture(40.0, 100.0, pinnedAnchor = DictSheetDismissAnchor.MIDDLE) to DictSheetDismissVerdict.SNAP_MIDDLE,
        )

        samples.forEach { (input, expected) ->
            val state = DictSheetDismissDecider.decide(input)
            assertTrue(state is DictSheetDismissState.Decided)
            assertEquals(expected, decided(state).verdict)
        }
    }

    @Test
    fun `rejected sample set covers every reject reason code`() {
        val rejectedSamples = listOf(
            gesture(40.0, 100.0, panelHeightPx = 0.0) to DictSheetDismissReasonCode.HEIGHT_NON_POSITIVE,
            gesture(900.0, 100.0) to DictSheetDismissReasonCode.DISPLACEMENT_OUT_OF_RANGE,
            gesture(40.0, -50.0) to DictSheetDismissReasonCode.VELOCITY_NEGATIVE,
            gesture(40.0, 7000.0) to DictSheetDismissReasonCode.VELOCITY_OUT_OF_RANGE,
            gesture(40.0, 100.0, middleHeightPx = 900.0) to DictSheetDismissReasonCode.MIDDLE_HEIGHT_OUT_OF_RANGE,
            gesture(-20.0, 100.0) to DictSheetDismissReasonCode.DIRECTION_CONFLICT_LOW_BOTH,
        )

        rejectedSamples.forEach { (input, expected) ->
            val state = DictSheetDismissDecider.decide(input)
            assertTrue(state is DictSheetDismissState.Rejected)
            assertEquals(expected, rejected(state).reasonCode)
        }
    }
}
