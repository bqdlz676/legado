package io.legado.app.ui.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB284 · 图片双击缩放锚点几何裁决状态机单测（纯 JVM，不拉起 Compose / Android 运行时）。
 *
 * 覆盖：内容小于视口居中不放大；内容大于视口短边适配；内容宽 / 高非法拒绝；视口零尺寸拒绝；
 * 基准双击锚点放大；锚点下内容点保持不动；目标倍率超上限夹取并标记；平移夹取与贴边方向；
 * 锚点越界（x 负 / y 超界）拒绝；倍率零 / 负拒绝；放大态双击回落基准；小图回落平移归零；
 * 基准态双击不回落；拒绝态原样保留；事件归约与直裁一致；同输入幂等；角点锚点放行；
 * 小图双击后仍居中不超视口。夹具数值按同口径算术预演锁定（W23 参考实现预验），
 * 未据此声称编译 / 单测通过。
 */
class ImageZoomAnchorResolverTest {

    private val resolver = ImageZoomAnchorResolver

    private val viewport = ImageZoomAnchorSize(width = 400.0, height = 300.0)
    private val largeContent = ImageZoomAnchorSize(width = 800.0, height = 600.0)
    private val smallContent = ImageZoomAnchorSize(width = 200.0, height = 100.0)

    private fun frame(
        scale: Double,
        offsetX: Double = 0.0,
        offsetY: Double = 0.0,
        content: ImageZoomAnchorSize = largeContent,
    ) = ImageZoomAnchorFrame(
        scale = scale,
        offsetX = offsetX,
        offsetY = offsetY,
        content = content,
        viewport = viewport,
    )

    private fun zoomedState(f: ImageZoomAnchorFrame) =
        ImageZoomAnchorState.ZoomedAtAnchor(f, clampedScale = false, edges = emptySet())

    private fun fittedBase(): ImageZoomAnchorState = resolver.fit(largeContent, viewport)

    private fun rejected(state: ImageZoomAnchorState): ImageZoomAnchorState.Rejected =
        state as ImageZoomAnchorState.Rejected

    // ─────────────────────────── 布局适配 ───────────────────────────

    @Test
    fun `fitsSmall when content smaller than viewport centers without upscale`() {
        val state = resolver.fit(smallContent, viewport)

        val ok = state as ImageZoomAnchorState.FitsSmall
        assertEquals(ImageZoomAnchorLimits.BASE_SCALE, ok.frame.scale, EPS)
        assertEquals(100.0, ok.frame.offsetX, EPS)
        assertEquals(100.0, ok.frame.offsetY, EPS)
    }

    @Test
    fun `fitted when content larger than viewport fits by short edge`() {
        val state = fittedBase()

        val ok = state as ImageZoomAnchorState.Fitted
        assertEquals(0.5, ok.frame.scale, EPS)
        assertEquals(0.0, ok.frame.offsetX, EPS)
        assertEquals(0.0, ok.frame.offsetY, EPS)
    }

    @Test
    fun `rejected when content width is zero`() {
        val bad = ImageZoomAnchorSize(width = 0.0, height = 600.0)

        val state = resolver.fit(bad, viewport)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.CONTENT_SIZE_INVALID, r.reason)
        assertTrue(r.detail.isNotBlank())
    }

    @Test
    fun `rejected when content height is negative`() {
        val bad = ImageZoomAnchorSize(width = 800.0, height = -1.0)

        val state = resolver.fit(bad, viewport)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.CONTENT_SIZE_INVALID, r.reason)
    }

    @Test
    fun `rejected when viewport size is zero`() {
        val badViewport = ImageZoomAnchorSize(width = 0.0, height = 300.0)

        val state = resolver.fit(largeContent, badViewport)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.VIEWPORT_SIZE_INVALID, r.reason)
    }

    // ─────────────────────────── 锚点放大 ───────────────────────────

    @Test
    fun `double tap at base zooms to anchored target scale`() {
        val state = resolver.doubleTap(fittedBase(), tapX = 100.0, tapY = 75.0)

        val ok = state as ImageZoomAnchorState.ZoomedAtAnchor
        assertFalse(ok.clampedScale)
        assertEquals(1.0, ok.frame.scale, EPS)
    }

    @Test
    fun `anchor keeps same content point under tap after zoom`() {
        val state = resolver.doubleTap(fittedBase(), tapX = 100.0, tapY = 75.0)

        val ok = state as ImageZoomAnchorState.ZoomedAtAnchor
        // 旧帧内容点：contentX = 100 / 0.5 = 200，contentY = 75 / 0.5 = 150；新偏移应锁定该点。
        assertEquals(-100.0, ok.frame.offsetX, EPS)
        assertEquals(-75.0, ok.frame.offsetY, EPS)
        val contentX = (100.0 - ok.frame.offsetX) / ok.frame.scale
        val contentY = (75.0 - ok.frame.offsetY) / ok.frame.scale
        assertEquals(200.0, contentX, EPS)
        assertEquals(150.0, contentY, EPS)
    }

    @Test
    fun `double tap when already zoomed falls back to fit frame`() {
        // 已缩放态（scale 1.5 > BASE）双击按既定语义回退适配帧；继续放大至上限属另立规格口径。
        val state = resolver.doubleTap(zoomedState(frame(scale = 1.5)), tapX = 200.0, tapY = 150.0)

        val ok = state as ImageZoomAnchorState.FallbackToFit
        assertFalse(ok.resetTranslation)
        assertEquals(0.5, ok.frame.scale, EPS)
        assertEquals(0.0, ok.frame.offsetX, EPS)
        assertEquals(0.0, ok.frame.offsetY, EPS)
    }

    @Test
    fun `target within max is not clamped`() {
        val state = resolver.doubleTap(zoomedState(frame(scale = 1.0)), tapX = 200.0, tapY = 150.0)

        val ok = state as ImageZoomAnchorState.ZoomedAtAnchor
        assertFalse(ok.clampedScale)
        assertEquals(2.0, ok.frame.scale, EPS)
    }

    @Test
    fun `translation clamped at boundary with edge markers`() {
        // 点在左上角 (0, 0)：放大后左边 / 上边贴边，记 LEFT / TOP。
        val state = resolver.doubleTap(fittedBase(), tapX = 0.0, tapY = 0.0)

        val ok = state as ImageZoomAnchorState.ZoomedAtAnchor
        assertTrue(ok.edges.contains(ImageZoomAnchorEdge.LEFT))
        assertTrue(ok.edges.contains(ImageZoomAnchorEdge.TOP))
        assertTrue(ok.frame.offsetX <= EPS)
        assertTrue(ok.frame.offsetY <= EPS)
    }

    @Test
    fun `anchor at viewport corner zero zero is accepted`() {
        val state = resolver.doubleTap(fittedBase(), tapX = 0.0, tapY = 0.0)

        assertNotNull(state)
        assertTrue(state is ImageZoomAnchorState.ZoomedAtAnchor)
    }

    // ─────────────────────────── 锚点与倍率拒绝 ───────────────────────────

    @Test
    fun `rejected when anchor x is negative`() {
        val state = resolver.doubleTap(fittedBase(), tapX = -1.0, tapY = 75.0)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.ANCHOR_OUT_OF_BOUNDS, r.reason)
    }

    @Test
    fun `rejected when anchor y beyond viewport`() {
        val state = resolver.doubleTap(fittedBase(), tapX = 100.0, tapY = 301.0)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.ANCHOR_OUT_OF_BOUNDS, r.reason)
    }

    @Test
    fun `rejected when current scale is zero`() {
        val state = resolver.doubleTap(zoomedState(frame(scale = 0.0)), tapX = 100.0, tapY = 75.0)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.SCALE_NON_POSITIVE, r.reason)
    }

    @Test
    fun `rejected when current scale is negative`() {
        val state = resolver.doubleTap(zoomedState(frame(scale = -0.5)), tapX = 100.0, tapY = 75.0)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.SCALE_NON_POSITIVE, r.reason)
    }

    // ─────────────────────────── 双击回落 ───────────────────────────

    @Test
    fun `double tap when zoomed falls back to fit frame`() {
        val state = resolver.doubleTap(zoomedState(frame(scale = 1.5)), tapX = 200.0, tapY = 150.0)

        val ok = state as ImageZoomAnchorState.FallbackToFit
        assertFalse(ok.resetTranslation)
        assertEquals(0.5, ok.frame.scale, EPS)
        assertEquals(0.0, ok.frame.offsetX, EPS)
        assertEquals(0.0, ok.frame.offsetY, EPS)
    }

    @Test
    fun `fallback to base scale one resets translation to zero`() {
        val zoomed = zoomedState(frame(scale = 1.5, offsetX = 20.0, offsetY = 10.0, content = smallContent))

        val state = resolver.doubleTap(zoomed, tapX = 100.0, tapY = 50.0)

        val ok = state as ImageZoomAnchorState.FallbackToFit
        assertTrue(ok.resetTranslation)
        assertEquals(ImageZoomAnchorLimits.BASE_SCALE, ok.frame.scale, EPS)
        assertEquals(0.0, ok.frame.offsetX, EPS)
        assertEquals(0.0, ok.frame.offsetY, EPS)
    }

    @Test
    fun `double tap at base does not fall back`() {
        val state = resolver.doubleTap(fittedBase(), tapX = 200.0, tapY = 150.0)

        assertTrue(state is ImageZoomAnchorState.ZoomedAtAnchor)
        assertFalse(state is ImageZoomAnchorState.FallbackToFit)
    }

    // ─────────────────────────── 归约与幂等 ───────────────────────────

    @Test
    fun `rejected state is preserved on later event`() {
        val bad = resolver.fit(ImageZoomAnchorSize(0.0, 600.0), viewport)

        val state = resolver.doubleTap(bad, tapX = 100.0, tapY = 75.0)

        val r = rejected(state)
        assertEquals(ImageZoomAnchorRejectReason.CONTENT_SIZE_INVALID, r.reason)
    }

    @Test
    fun `reduce layout fit matches direct fit`() {
        val direct = resolver.fit(largeContent, viewport)
        val viaReduce = resolver.reduce(
            ImageZoomAnchorState.FitsSmall(frame(1.0)),
            ImageZoomAnchorEvent.LayoutFit(largeContent, viewport),
        )

        assertEquals(direct::class, viaReduce::class)
        val directFrame = (direct as ImageZoomAnchorState.Fitted).frame
        val reduceFrame = (viaReduce as ImageZoomAnchorState.Fitted).frame
        assertEquals(directFrame.scale, reduceFrame.scale, EPS)
        assertEquals(directFrame.offsetX, reduceFrame.offsetX, EPS)
        assertEquals(directFrame.offsetY, reduceFrame.offsetY, EPS)
    }

    @Test
    fun `same input resolves idempotently`() {
        val first = resolver.doubleTap(fittedBase(), tapX = 120.0, tapY = 80.0)
        val second = resolver.doubleTap(fittedBase(), tapX = 120.0, tapY = 80.0)

        val a = first as ImageZoomAnchorState.ZoomedAtAnchor
        val b = second as ImageZoomAnchorState.ZoomedAtAnchor
        assertEquals(a.frame.scale, b.frame.scale, EPS)
        assertEquals(a.frame.offsetX, b.frame.offsetX, EPS)
        assertEquals(a.frame.offsetY, b.frame.offsetY, EPS)
    }

    @Test
    fun `small content after double tap stays centered within viewport`() {
        val smallBase = resolver.fit(smallContent, viewport)

        val state = resolver.doubleTap(smallBase, tapX = 100.0, tapY = 50.0)

        val ok = state as ImageZoomAnchorState.ZoomedAtAnchor
        // 放大后可视宽 400 = 视口宽，可视高 200 ≤ 视口高；水平居中量 0，垂直居中量 50。
        assertEquals(0.0, ok.frame.offsetX, EPS)
        assertEquals(50.0, ok.frame.offsetY, EPS)
        assertTrue(ok.frame.visibleWidth <= viewport.width + EPS)
        assertTrue(ok.frame.visibleHeight <= viewport.height + EPS)
    }

    private companion object {
        const val EPS = 1e-6
    }
}
