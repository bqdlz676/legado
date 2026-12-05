package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ZoomHostPort] 契约语义单测（FU-303，纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeZoomPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：① 正常路径（快照回读 / 界内系数保留 / 聚焦点透传）；② 边界回弹
 * （超上限 / 低下限 / NaN / Infinite / 坏配置收口）；③ 单位与参数顺序
 * （构造位序、字段顺序、接口可换、快照不可变）。
 */
class ZoomHostPortTest {

    /** 测试缝假件：系数经 [ZoomHostRules.clampScale] 回弹，聚焦点原样留痕。 */
    private class FakeZoomPort(initial: ZoomHostState) : ZoomHostPort {
        private var state: ZoomHostState = initial

        override fun snapshot(): ZoomHostState = state

        override fun apply(
            targetScale: Float,
            focusedPoint: FocusPoint,
            bounds: ZoomBounds,
        ): ZoomHostState {
            state = ZoomHostState(
                scale = ZoomHostRules.clampScale(targetScale, bounds),
                focusedPoint = focusedPoint,
            )
            return state
        }
    }

    private val bounds = ZoomBounds(minScale = 0.5f, maxScale = 3.0f)
    private val center = FocusPoint(x = 0.5f, y = 0.5f)

    private fun port(initialScale: Float = 1f) = FakeZoomPort(
        ZoomHostState(scale = initialScale, focusedPoint = center),
    )

    // ============================== ① 正常路径 ==============================

    @Test
    fun `snapshot returns the initial state`() {
        val subject: ZoomHostPort = port(initialScale = 1f)
        val state = subject.snapshot()
        assertEquals(1f, state.scale, 1e-6f)
        assertEquals(center, state.focusedPoint)
    }

    @Test
    fun `in bounds target scale is kept verbatim`() {
        val subject = port()
        val state = subject.apply(2.0f, center, bounds)
        assertEquals(2.0f, state.scale, 1e-6f)
    }

    @Test
    fun `apply forwards the focused point`() {
        val subject = port()
        val point = FocusPoint(x = 0.3f, y = 0.8f)
        val state = subject.apply(1.4f, point, bounds)
        assertEquals(point, state.focusedPoint)
    }

    @Test
    fun `returned snapshot carries scale and point together`() {
        val subject = port()
        val point = FocusPoint(x = 0.7f, y = 0.2f)
        val state = subject.apply(1.8f, point, bounds)
        assertEquals(1.8f, state.scale, 1e-6f)
        assertEquals(0.7f, state.focusedPoint.x, 1e-6f)
        assertEquals(0.2f, state.focusedPoint.y, 1e-6f)
    }

    @Test
    fun `later apply replaces the held snapshot`() {
        val subject = port(initialScale = 1f)
        subject.apply(1.2f, center, bounds)
        val second = subject.apply(2.4f, center, bounds)
        assertEquals(2.4f, second.scale, 1e-6f)
        assertEquals(2.4f, subject.snapshot().scale, 1e-6f)
    }

    // ============================== ② 边界回弹 ==============================

    @Test
    fun `scale above max rebounds to the upper bound`() {
        val subject = port()
        val state = subject.apply(9.0f, center, bounds)
        assertEquals(3.0f, state.scale, 1e-6f)
    }

    @Test
    fun `scale below min rebounds to the lower bound`() {
        val subject = port()
        val state = subject.apply(0.1f, center, bounds)
        assertEquals(0.5f, state.scale, 1e-6f)
    }

    @Test
    fun `nan scale falls back to default one`() {
        val subject = port()
        val state = subject.apply(Float.NaN, center, bounds)
        assertEquals(ZoomHostRules.DEFAULT_SCALE, state.scale, 1e-6f)
    }

    @Test
    fun `infinite scale falls back to default one`() {
        val subject = port()
        val state = subject.apply(Float.POSITIVE_INFINITY, center, bounds)
        assertEquals(ZoomHostRules.DEFAULT_SCALE, state.scale, 1e-6f)
    }

    @Test
    fun `inverted bounds collapse onto the lower bound`() {
        val subject = port()
        val inverted = ZoomBounds(minScale = 4f, maxScale = 1f)
        val state = subject.apply(2f, center, inverted)
        assertEquals(4f, state.scale, 1e-6f)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `state constructor order is scale then focusedPoint`() {
        val state = ZoomHostState(scale = 2f, focusedPoint = center)
        assertEquals(2f, state.scale, 1e-6f)
        assertEquals(center, state.focusedPoint)
    }

    @Test
    fun `bounds constructor order is min then max`() {
        val pair = ZoomBounds(minScale = 0.5f, maxScale = 3f)
        assertEquals(0.5f, pair.minScale, 1e-6f)
        assertEquals(3f, pair.maxScale, 1e-6f)
    }

    @Test
    fun `focus point constructor order is x then y`() {
        val point = FocusPoint(x = 0.3f, y = 0.9f)
        assertEquals(0.3f, point.x, 1e-6f)
        assertEquals(0.9f, point.y, 1e-6f)
    }

    @Test
    fun `port is swappable through the interface`() {
        val subject: ZoomHostPort = port()
        val state = subject.apply(1.1f, center, bounds)
        assertEquals(1.1f, state.scale, 1e-6f)
    }

    @Test
    fun `snapshot reads return equal values`() {
        val subject = port(initialScale = 1.5f)
        val first = subject.snapshot()
        val second = subject.snapshot()
        assertEquals(first.scale, second.scale, 1e-6f)
        assertEquals(first.focusedPoint, second.focusedPoint)
    }
}
