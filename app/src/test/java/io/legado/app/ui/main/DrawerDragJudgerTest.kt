package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB252 抽屉拖拽开合判定状态机单测（纯 JVM，只用 org.junit，不触
 * Android / Compose 运行时）。
 *
 * 覆盖口径：按下进拖拽态、抽屉宽非正 / 为负 / 非有限拒绝、阈值比例越界拒绝、速度
 * 下限为负拒绝、同手势重复提交、并发手势抢占、无在拖手势提交、位移为零拒绝、速度
 * 与位移双向反向拒绝、收起态拉开过阈值展开、低速未过阈值回弹、低速占比不足高速甩动
 * 展开、展开态推回过阈值收起、低速未过阈值回弹、高速反向甩动收起、越界位移双向夹取
 * 回报、阈值临界相等放行、速度临界相等不放行、同输入两次一致、取消保留相位、非有限
 * 速度拒绝、滑动更新刷新快照、收口后新手势接续。
 */
class DrawerDragJudgerTest {

    private companion object {
        const val WIDTH: Float = 300f
        const val GESTURE: String = "g1"
    }

    private fun start(
        state: DrawerDragState = DrawerDragState.Initial,
        id: String = GESTURE,
        width: Float = WIDTH,
    ): DrawerDragState = DrawerDragJudger.reduce(
        state,
        DrawerDragEvent.DragStart(id, width),
    )

    private fun release(
        state: DrawerDragState,
        id: String = GESTURE,
        displacement: Float,
        velocity: Float,
    ): DrawerDragState = DrawerDragJudger.reduce(
        state,
        DrawerDragEvent.DragRelease(id, displacement, velocity),
    )

    private fun resolved(state: DrawerDragState): DrawerDragState.Resolved {
        assertTrue("应处于已判定：$state", state is DrawerDragState.Resolved)
        return state as DrawerDragState.Resolved
    }

    private fun rejected(
        state: DrawerDragState,
        reason: DrawerRejectReason,
    ): DrawerDragState.Rejected {
        assertTrue("应被拒绝：$state", state is DrawerDragState.Rejected)
        val rejected = state as DrawerDragState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    private fun openDragging(): DrawerDragState.Dragging =
        DrawerDragState.Dragging(
            phase = DrawerPhase.OPEN,
            gestureId = GESTURE,
            drawerWidthPx = WIDTH,
            displacementPx = 0f,
            velocityPxPerSec = 0f,
        )

    // ─────────────────────────── 按下主路径 ───────────────────────────

    @Test
    fun `start valid enters dragging with closed phase and zero displacement`() {
        val state = start()

        assertTrue("应处于拖拽中：$state", state is DrawerDragState.Dragging)
        val dragging = state as DrawerDragState.Dragging
        assertEquals(DrawerPhase.CLOSED, dragging.phase)
        assertEquals(WIDTH, dragging.drawerWidthPx, 1e-6f)
        assertEquals(0f, dragging.displacementPx, 1e-6f)
        assertEquals(0f, dragging.velocityPxPerSec, 1e-6f)
    }

    @Test
    fun `start with zero width rejects width not positive`() {
        val state = start(width = 0f)

        rejected(state, DrawerRejectReason.WIDTH_NOT_POSITIVE)
    }

    @Test
    fun `start with negative width rejects width not positive`() {
        val state = start(width = -50f)

        rejected(state, DrawerRejectReason.WIDTH_NOT_POSITIVE)
    }

    @Test
    fun `start with non finite width rejects value not finite`() {
        val state = start(width = Float.NaN)

        rejected(state, DrawerRejectReason.VALUE_NOT_FINITE)
    }

    // ─────────────────────────── 标量阈值闸 ───────────────────────────

    @Test
    fun `release with threshold ratio zero rejects out of range`() {
        val started = start()

        val state = DrawerDragJudger.reduce(
            started,
            DrawerDragEvent.DragRelease(GESTURE, 100f, 0f),
            thresholdRatio = 0f,
        )

        rejected(state, DrawerRejectReason.THRESHOLD_RATIO_OUT_OF_RANGE)
    }

    @Test
    fun `release with threshold ratio one rejects out of range`() {
        val started = start()

        val state = DrawerDragJudger.reduce(
            started,
            DrawerDragEvent.DragRelease(GESTURE, 100f, 0f),
            thresholdRatio = 1f,
        )

        rejected(state, DrawerRejectReason.THRESHOLD_RATIO_OUT_OF_RANGE)
    }

    @Test
    fun `release with negative flick velocity rejects out of range`() {
        val started = start()

        val state = DrawerDragJudger.reduce(
            started,
            DrawerDragEvent.DragRelease(GESTURE, 100f, 0f),
            flickVelocityPxPerSec = -1f,
        )

        rejected(state, DrawerRejectReason.THRESHOLD_RATIO_OUT_OF_RANGE)
    }

    // ─────────────────────────── 手势重复与顺序闸 ───────────────────────────

    @Test
    fun `repeat same gesture start rejects duplicate gesture`() {
        val started = start()

        val state = start(started)

        rejected(state, DrawerRejectReason.DUPLICATE_GESTURE)
    }

    @Test
    fun `concurrent second gesture start rejects duplicate gesture`() {
        val started = start()

        val state = start(started, id = "g2")

        rejected(state, DrawerRejectReason.DUPLICATE_GESTURE)
    }

    @Test
    fun `release without active gesture rejects gesture not active`() {
        val state = release(DrawerDragState.Initial, displacement = 100f, velocity = 0f)

        rejected(state, DrawerRejectReason.GESTURE_NOT_ACTIVE)
    }

    @Test
    fun `release with mismatched gesture id rejects duplicate gesture`() {
        val started = start()

        val state = release(started, id = "g2", displacement = 100f, velocity = 0f)

        rejected(state, DrawerRejectReason.DUPLICATE_GESTURE)
    }

    // ─────────────────────────── 位移与速度自洽闸 ───────────────────────────

    @Test
    fun `release with zero displacement rejects displacement zero`() {
        val started = start()

        val state = release(started, displacement = 0f, velocity = 0f)

        rejected(state, DrawerRejectReason.DISPLACEMENT_ZERO)
    }

    @Test
    fun `negative displacement with positive velocity opposes direction`() {
        val started = openDragging()

        val state = release(started, displacement = -100f, velocity = 500f)

        rejected(state, DrawerRejectReason.VELOCITY_OPPOSES_DISPLACEMENT)
    }

    @Test
    fun `positive displacement with negative velocity opposes direction`() {
        val started = start()

        val state = release(started, displacement = 100f, velocity = -500f)

        rejected(state, DrawerRejectReason.VELOCITY_OPPOSES_DISPLACEMENT)
    }

    @Test
    fun `release with non finite velocity rejects value not finite`() {
        val started = start()

        val state = release(started, displacement = 100f, velocity = Float.NaN)

        rejected(state, DrawerRejectReason.VALUE_NOT_FINITE)
    }

    // ─────────────────────────── 收起态判定 ───────────────────────────

    @Test
    fun `closed drawer opens by drag fraction above threshold`() {
        val started = start()

        val state = release(started, displacement = 100f, velocity = 0f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.OPEN, resolved.decision)
        assertEquals(DrawerPhase.OPEN, resolved.phaseAfter)
        assertEquals(100f / WIDTH, resolved.fraction, 1e-6f)
        assertEquals(DrawerClampReason.NONE, resolved.clamp.reason)
    }

    @Test
    fun `closed drawer springs back below threshold at slow velocity`() {
        val started = start()

        val state = release(started, displacement = 30f, velocity = 0f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.SPRING_BACK, resolved.decision)
        assertEquals(DrawerPhase.CLOSED, resolved.phaseAfter)
        assertEquals(30f / WIDTH, resolved.fraction, 1e-6f)
    }

    @Test
    fun `closed drawer opens by flick below drag threshold`() {
        val started = start()

        val state = release(started, displacement = 30f, velocity = 800f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.OPEN, resolved.decision)
        assertEquals(DrawerPhase.OPEN, resolved.phaseAfter)
    }

    @Test
    fun `closed drawer flick at exact velocity threshold does not pass`() {
        val started = start()

        val state = release(started, displacement = 30f, velocity = 600f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.SPRING_BACK, resolved.decision)
        assertEquals(DrawerPhase.CLOSED, resolved.phaseAfter)
    }

    @Test
    fun `closed drawer drag at exact threshold ratio passes`() {
        val started = start()

        val state = release(started, displacement = 45f, velocity = 0f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.OPEN, resolved.decision)
        assertEquals(0.15f, resolved.fraction, 1e-6f)
    }

    // ─────────────────────────── 展开态判定 ───────────────────────────

    @Test
    fun `open drawer closes by drag fraction above threshold`() {
        val started = openDragging()

        val state = release(started, displacement = -100f, velocity = 0f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.CLOSE, resolved.decision)
        assertEquals(DrawerPhase.CLOSED, resolved.phaseAfter)
        assertEquals(100f / WIDTH, resolved.fraction, 1e-6f)
    }

    @Test
    fun `open drawer springs back below threshold at slow velocity`() {
        val started = openDragging()

        val state = release(started, displacement = -30f, velocity = 0f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.SPRING_BACK, resolved.decision)
        assertEquals(DrawerPhase.OPEN, resolved.phaseAfter)
    }

    @Test
    fun `open drawer closes by reverse flick below drag threshold`() {
        val started = openDragging()

        val state = release(started, displacement = -30f, velocity = -800f)
        val resolved = resolved(state)

        assertEquals(DrawerDecision.CLOSE, resolved.decision)
        assertEquals(DrawerPhase.CLOSED, resolved.phaseAfter)
    }

    // ─────────────────────────── 越界夹取 ───────────────────────────

    @Test
    fun `positive displacement above width clamps to upper bound with report`() {
        val started = start()

        val state = release(started, displacement = 400f, velocity = 0f)
        val resolved = resolved(state)

        assertEquals(DrawerClampReason.ABOVE_WIDTH, resolved.clamp.reason)
        assertEquals(400f, resolved.clamp.original, 1e-6f)
        assertEquals(WIDTH, resolved.clamp.clamped, 1e-6f)
        assertEquals(1f, resolved.fraction, 1e-6f)
        assertEquals(DrawerDecision.OPEN, resolved.decision)
    }

    @Test
    fun `negative displacement below negative width clamps to lower bound with report`() {
        val started = openDragging()

        val state = release(started, displacement = -400f, velocity = 0f)
        val resolved = resolved(state)

        assertEquals(DrawerClampReason.BELOW_NEGATIVE_WIDTH, resolved.clamp.reason)
        assertEquals(-400f, resolved.clamp.original, 1e-6f)
        assertEquals(-WIDTH, resolved.clamp.clamped, 1e-6f)
        assertEquals(1f, resolved.fraction, 1e-6f)
        assertEquals(DrawerDecision.CLOSE, resolved.decision)
    }

    // ─────────────────────────── 顺序与确定性 ───────────────────────────

    @Test
    fun `cancel returns to idle keeping current phase`() {
        val started = start()

        val state = DrawerDragJudger.reduce(started, DrawerDragEvent.DragCancel)

        assertTrue("应处于无在拖：$state", state is DrawerDragState.Idle)
        assertEquals(DrawerPhase.CLOSED, (state as DrawerDragState.Idle).phase)
    }

    @Test
    fun `update refreshes dragging snapshot then release resolves`() {
        val started = start()

        val updated = DrawerDragJudger.reduce(
            started,
            DrawerDragEvent.DragUpdate(GESTURE, 80f, 200f),
        )
        assertTrue("应仍处于拖拽中：$updated", updated is DrawerDragState.Dragging)
        assertEquals(80f, (updated as DrawerDragState.Dragging).displacementPx, 1e-6f)

        val state = release(updated, displacement = 100f, velocity = 0f)
        assertEquals(DrawerDecision.OPEN, resolved(state).decision)
    }

    @Test
    fun `same input twice reduces to identical snapshot`() {
        val first = DrawerDragJudger.reduceAll(
            DrawerDragState.Initial,
            listOf(
                DrawerDragEvent.DragStart(GESTURE, WIDTH),
                DrawerDragEvent.DragRelease(GESTURE, 100f, 0f),
            ),
        )
        val second = DrawerDragJudger.reduceAll(
            DrawerDragState.Initial,
            listOf(
                DrawerDragEvent.DragStart(GESTURE, WIDTH),
                DrawerDragEvent.DragRelease(GESTURE, 100f, 0f),
            ),
        )

        assertEquals(first, second)
    }

    @Test
    fun `after resolved open phase a new gesture starts dragging open`() {
        val opened = resolved(
            release(start(), displacement = 100f, velocity = 0f),
        )

        val next = start(DrawerDragState.Resolved(
            decision = opened.decision,
            phaseAfter = opened.phaseAfter,
            gestureId = opened.gestureId,
            fraction = opened.fraction,
            clamp = opened.clamp,
        ), id = "g2")

        assertTrue("应处于拖拽中：$next", next is DrawerDragState.Dragging)
        assertEquals(DrawerPhase.OPEN, (next as DrawerDragState.Dragging).phase)
        assertEquals("g2", next.gestureId)
    }
}
