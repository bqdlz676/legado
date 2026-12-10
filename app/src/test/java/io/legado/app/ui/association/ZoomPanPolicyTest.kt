package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 关系图视口缩放平移策略单测：适配全图 / 焦点锚定缩放 / 平移边界钳制与方向标记 /
 * 内容居中小 / 捏合三段与档位吸附 / 幂等 / 越界与非法尺寸拒绝。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型也断倍率、偏移、贴边方向与原因码，
 * 坐标一律 delta 比对，锚点内容坐标前后反算核对。
 */
class ZoomPanPolicyTest {

    private val screen = ViewportSize(800.0, 600.0)

    private fun content(w: Double, h: Double) = ViewportSize(w, h)

    /** 大图：适配倍率约 0.667，宽高恰好收进屏幕。 */
    private fun fitLarge(): ZoomPanState = ZoomPanPolicy.fit(content(1200.0, 900.0), screen)

    private fun frameOf(state: ZoomPanState): ViewportFrame = when (state) {
        is ZoomPanState.Fit -> state.frame
        is ZoomPanState.Zoomed -> state.frame
        is ZoomPanState.AtBoundary -> state.frame
        is ZoomPanState.Pinching -> state.frame
        is ZoomPanState.Rejected -> error("拒绝态无帧可取：${state.reason}")
    }

    private fun rejected(state: ZoomPanState): ZoomPanState.Rejected = state as ZoomPanState.Rejected

    /** 锚点下内容坐标反算：与策略 [anchorFrame] 同一口径，供锚定前后比对。 */
    private fun contentAt(frame: ViewportFrame, focusX: Double, focusY: Double): Pair<Double, Double> =
        (focusX - frame.offsetX) / frame.scale to (focusY - frame.offsetY) / frame.scale

    private fun assertNear(expected: Double, actual: Double, eps: Double = 1e-6) {
        assertTrue("期望 $actual ≈ $expected", abs(actual - expected) <= eps)
    }

    // ── 适配全图 ──

    @Test
    fun `适配全图按短边等比收进屏幕并居中`() {
        val state = fitLarge()
        assertTrue("应为 Fit 态：$state", state is ZoomPanState.Fit)
        val frame = frameOf(state)

        assertTrue("适配倍率应 ≤1：${frame.scale}", frame.scale <= 1.0)
        assertTrue("适配倍率应 ≥下限：${frame.scale}", frame.scale >= ZoomPanLimits.MIN_SCALE)
        assertNear(0.0, frame.offsetX)
        assertNear(0.0, frame.offsetY)
        assertNear(800.0, frame.visibleWidth, 1e-3)
        assertNear(600.0, frame.visibleHeight, 1e-3)
    }

    // ── 缩放增大 / 缩小 ──

    @Test
    fun `焦点缩放增大倍率上升`() {
        val state = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 1.5)
        assertTrue("应为已缩放或触边界：$state", state is ZoomPanState.Zoomed || state is ZoomPanState.AtBoundary)
        assertNear(1.5, frameOf(state).scale)
    }

    @Test
    fun `焦点缩放缩小倍率下降但不低于下限`() {
        val state = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, ZoomPanLimits.MIN_SCALE)
        assertNear(ZoomPanLimits.MIN_SCALE, frameOf(state).scale)
    }

    // ── 越界拒绝 ──

    @Test
    fun `倍率低于下限被拒绝且不静默改写`() {
        val state = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 0.4)
        val rej = rejected(state)
        assertEquals(ZoomPanRejectReason.SCALE_OUT_OF_RANGE, rej.reason)
        assertTrue("拒绝说明应带越界倍率", rej.detail.contains("0.4"))
    }

    @Test
    fun `倍率高于上限被拒绝`() {
        val state = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 3.5)
        assertEquals(ZoomPanRejectReason.SCALE_OUT_OF_RANGE, rejected(state).reason)
    }

    @Test
    fun `非有限倍率被拒绝`() {
        val state = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, Double.NaN)
        assertEquals(ZoomPanRejectReason.SCALE_OUT_OF_RANGE, rejected(state).reason)
    }

    // ── 焦点锚定 ──

    @Test
    fun `锚定缩放后焦点下内容点保持不动`() {
        val before = frameOf(fitLarge())
        val focusX = 300.0
        val focusY = 200.0
        val beforeContent = contentAt(before, focusX, focusY)

        val after = frameOf(ZoomPanPolicy.zoom(ZoomPanState.Fit(before), focusX, focusY, 1.8))
        val afterContent = contentAt(after, focusX, focusY)

        assertNear(beforeContent.first, afterContent.first)
        assertNear(beforeContent.second, afterContent.second)
    }

    // ── 平移钳制与方向 ──

    @Test
    fun `平移超左边界钳到左边并标记 LEFT`() {
        val zoomed = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 2.0)

        val state = ZoomPanPolicy.pan(zoomed, dx = 1000.0, dy = 0.0)
        val boundary = state as ZoomPanState.AtBoundary
        assertTrue("应命中 LEFT：${boundary.edges}", boundary.edges.contains(PanEdge.LEFT))
        assertNear(0.0, boundary.frame.offsetX)
    }

    @Test
    fun `平移超右边界钳到右边并标记 RIGHT`() {
        val zoomed = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 2.0)

        val state = ZoomPanPolicy.pan(zoomed, dx = -3000.0, dy = 0.0)
        val boundary = state as ZoomPanState.AtBoundary
        assertTrue("应命中 RIGHT：${boundary.edges}", boundary.edges.contains(PanEdge.RIGHT))
        val lowerX = screen.width - boundary.frame.visibleWidth
        assertNear(lowerX, boundary.frame.offsetX)
    }

    @Test
    fun `平移超上边界标记 TOP`() {
        val zoomed = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 2.0)

        val state = ZoomPanPolicy.pan(zoomed, dx = 0.0, dy = 1000.0)
        val boundary = state as ZoomPanState.AtBoundary
        assertTrue("应命中 TOP：${boundary.edges}", boundary.edges.contains(PanEdge.TOP))
        assertNear(0.0, boundary.frame.offsetY)
    }

    @Test
    fun `平移超下边界标记 BOTTOM`() {
        val zoomed = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 2.0)

        val state = ZoomPanPolicy.pan(zoomed, dx = 0.0, dy = -3000.0)
        val boundary = state as ZoomPanState.AtBoundary
        assertTrue("应命中 BOTTOM：${boundary.edges}", boundary.edges.contains(PanEdge.BOTTOM))
        val lowerY = screen.height - boundary.frame.visibleHeight
        assertNear(lowerY, boundary.frame.offsetY)
    }

    // ── 内容小于屏幕居中 ──

    @Test
    fun `内容小于屏幕时居中且不产生平移边`() {
        val state = ZoomPanPolicy.fit(content(400.0, 300.0), screen)
        val frame = frameOf(state)

        assertNear(1.0, frame.scale)
        assertNear(200.0, frame.offsetX)
        assertNear(150.0, frame.offsetY)
        assertTrue("居中小图不应进入触边界态", state is ZoomPanState.Fit)
    }

    // ── 捏合三段与吸附 ──

    @Test
    fun `捏合开始进入 Pinching 态`() {
        val state = ZoomPanPolicy.pinchStart(fitLarge())
        assertTrue("应为 Pinching：$state", state is ZoomPanState.Pinching)
    }

    @Test
    fun `捏合更新留在 Pinching 态并更新倍率`() {
        val started = ZoomPanPolicy.pinchStart(fitLarge())
        val updated = ZoomPanPolicy.pinchUpdate(started, 400.0, 300.0, 1.2)
        assertTrue("更新后仍为 Pinching：$updated", updated is ZoomPanState.Pinching)
        assertNear(1.2, frameOf(updated).scale)
    }

    @Test
    fun `捏合结束吸附到最近档位`() {
        val zoomed = ZoomPanPolicy.zoom(fitLarge(), 400.0, 300.0, 1.7)

        val ended = ZoomPanPolicy.pinchEnd(zoomed)
        assertNear(1.5, frameOf(ended).scale)
    }

    @Test
    fun `档位吸附按最近档取值`() {
        assertNear(1.0, ZoomPanPolicy.snapScale(0.8))
        assertNear(1.0, ZoomPanPolicy.snapScale(1.25))
        assertNear(2.0, ZoomPanPolicy.snapScale(1.9))
        assertNear(3.0, ZoomPanPolicy.snapScale(2.6))
    }

    // ── 幂等 ──

    @Test
    fun `同一输入两次缩放结果帧一致幂等`() {
        val first = frameOf(ZoomPanPolicy.zoom(fitLarge(), 300.0, 200.0, 1.5))
        val second = frameOf(ZoomPanPolicy.zoom(fitLarge(), 300.0, 200.0, 1.5))

        assertEquals(first, second)
    }

    // ── 非法尺寸拒绝 ──

    @Test
    fun `内容宽为零被拒绝`() {
        val state = ZoomPanPolicy.fit(content(0.0, 300.0), screen)
        assertEquals(ZoomPanRejectReason.CONTENT_SIZE_INVALID, rejected(state).reason)
    }

    @Test
    fun `内容负尺寸被拒绝`() {
        val state = ZoomPanPolicy.fit(content(-1200.0, 900.0), screen)
        assertEquals(ZoomPanRejectReason.CONTENT_SIZE_INVALID, rejected(state).reason)
    }

    @Test
    fun `屏幕尺寸非法被拒绝`() {
        val state = ZoomPanPolicy.fit(content(1200.0, 900.0), ViewportSize(0.0, 600.0))
        assertEquals(ZoomPanRejectReason.CONTENT_SIZE_INVALID, rejected(state).reason)
    }

    // ── 连续缩放与平移后再缩放 ──

    @Test
    fun `连续缩放倍率单调且始终落在区间内`() {
        var state: ZoomPanState = fitLarge()
        val scales = listOf(1.0, 1.5, 2.0)

        for (target in scales) {
            state = ZoomPanPolicy.zoom(state, 400.0, 300.0, target)
            val frame = frameOf(state)
            assertTrue("倍率应在区间内：${frame.scale}",
                frame.scale >= ZoomPanLimits.MIN_SCALE && frame.scale <= ZoomPanLimits.MAX_SCALE)
        }
        assertNear(2.0, frameOf(state).scale)
    }

    @Test
    fun `平移后再缩放焦点内容点仍保持不动`() {
        val panned = ZoomPanPolicy.pan(fitLarge(), dx = -100.0, dy = -40.0)
        val focusX = 350.0
        val focusY = 250.0
        val before = contentAt(frameOf(panned), focusX, focusY)

        val after = frameOf(ZoomPanPolicy.zoom(panned, focusX, focusY, 1.6))
        val afterContent = contentAt(after, focusX, focusY)

        assertNear(before.first, afterContent.first)
        assertNear(before.second, afterContent.second)
    }

    // ── 拒绝态保留 ──

    @Test
    fun `拒绝态上继续迁移原样保留拒绝`() {
        val bad = rejected(ZoomPanPolicy.fit(content(0.0, 300.0), screen))

        val zoomed = ZoomPanPolicy.zoom(ZoomPanState.Rejected(bad.reason, bad.detail), 400.0, 300.0, 1.5)
        val panned = ZoomPanPolicy.pan(zoomed, dx = 10.0, dy = 0.0)

        assertEquals(ZoomPanState.Rejected::class, panned::class)
        assertEquals(ZoomPanRejectReason.CONTENT_SIZE_INVALID, rejected(panned).reason)
        assertNotNull(rejected(panned).detail)
    }
}
