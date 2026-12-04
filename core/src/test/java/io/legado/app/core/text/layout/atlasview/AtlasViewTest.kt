package io.legado.app.core.text.layout.atlasview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图版视口 / 边界 / 焦点缩放 / 记忆 / 统计单测（纯 JVM，只用 org.junit + JDK，
 * 不引 Android / Compose 类型，不引兄弟包）。
 *
 * 覆盖口径：①scale ≤0 或非有限回落 1.0 标 assumed；②未知 fitMode 归 FIT_BOTH 标 assumed；
 * ③pan 非有限归 0 标 clamped；④内容小于视口 pan 归 0 标 centered；⑤内容大于视口
 * pan 夹边界标 clamped；⑥尺寸 ≤0 判 invalid 返原 view；⑦scale 超上界标 tooZoomed 压回；
 * ⑧factor 非法保持原 scale；⑨缩放后钳进 [min,max] 标 clamped；⑩焦点不变量与焦点越界钳回；
 * 记忆 replaced / appended / evicted / null store invalid / recall hit 与 miss；⑪统计与输入一致。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class AtlasViewTest {

    // —— ① scale ≤0 或非有限判 invalid 回落 1.0 标 assumed ——

    @Test
    fun `invalid scale falls back to one and marked assumed`() {
        val zero = ViewBox.of(0.0, 0.0, 0.0, "FREE")
        assertTrue(zero.invalid)
        assertTrue(zero.assumed)
        assertEquals(1.0, zero.scale, 1e-9)

        val nan = ViewBox.of(0.0, 0.0, Double.NaN, "FREE")
        assertTrue(nan.invalid)
        assertTrue(nan.assumed)
        assertEquals(1.0, nan.scale, 1e-9)

        val inf = ViewBox.of(0.0, 0.0, Double.POSITIVE_INFINITY, "FREE")
        assertTrue(inf.invalid)
        assertTrue(inf.assumed)
        assertEquals(1.0, inf.scale, 1e-9)
    }

    // —— ② 未知 fitMode 归 FIT_BOTH 标 assumed ——

    @Test
    fun `unknown fit mode falls back to fit both and marked assumed`() {
        val unknown = ViewBox.of(0.0, 0.0, 1.0, "TILT")
        assertTrue(unknown.invalid)
        assertTrue(unknown.assumed)
        assertEquals(FitMode.FIT_BOTH, unknown.fitMode)

        val nullName = ViewBox.of(0.0, 0.0, 1.0, null)
        assertTrue(nullName.invalid)
        assertTrue(nullName.assumed)
        assertEquals(FitMode.FIT_BOTH, nullName.fitMode)
    }

    // —— ③ pan 非有限归 0 标 clamped ——

    @Test
    fun `non finite pan falls back to zero and marked clamped`() {
        val box = ViewBox.of(Double.NaN, Double.POSITIVE_INFINITY, 1.0, "FREE")
        assertTrue(box.invalid)
        assertTrue(box.clamped)
        assertFalse(box.assumed)
        assertEquals(0.0, box.panX, 1e-9)
        assertEquals(0.0, box.panY, 1e-9)
    }

    // —— ④ 内容小于视口 pan 归 0 标 centered ——

    @Test
    fun `smaller plate centers and zeroes pan`() {
        val view = ViewBox.of(panX = 50.0, panY = 60.0, scale = 1.0, fitModeName = "FREE")
        val result = Bound.bound(view, plateW = 200.0, plateH = 150.0, viewW = 300.0, viewH = 400.0)
        assertFalse(result.invalid)
        assertTrue(result.centered)
        assertFalse(result.clamped)
        assertEquals(0.0, result.view.panX, 1e-9)
        assertEquals(0.0, result.view.panY, 1e-9)
    }

    // —— ⑤ 内容大于视口 pan 夹边界标 clamped ——

    @Test
    fun `larger plate clamps pan into range`() {
        val view = ViewBox.of(panX = 800.0, panY = -20.0, scale = 1.0, fitModeName = "FREE")
        val result = Bound.bound(view, plateW = 600.0, plateH = 500.0, viewW = 300.0, viewH = 400.0)
        assertFalse(result.invalid)
        assertFalse(result.centered)
        assertTrue(result.clamped)
        // 内容宽 600 − 视口 300 = 300；内容高 500 − 视口 400 = 100。
        assertEquals(300.0, result.view.panX, 1e-9)
        assertEquals(100.0, result.view.panY, 1e-9)
    }

    // —— ⑥ 尺寸 ≤0 判 invalid 返原 view ——

    @Test
    fun `non positive dimensions keep original view invalid`() {
        val view = ViewBox.of(panX = 10.0, panY = 20.0, scale = 1.5, fitModeName = "FREE")
        val byPlateW = Bound.bound(view, plateW = 0.0, plateH = 300.0, viewW = 300.0, viewH = 400.0)
        assertTrue(byPlateW.invalid)
        assertEquals(view, byPlateW.view)

        val byViewH = Bound.bound(view, plateW = 300.0, plateH = 300.0, viewW = 300.0, viewH = -1.0)
        assertTrue(byViewH.invalid)
        assertEquals(view, byViewH.view)
    }

    // —— ⑦ scale 超上界标 tooZoomed 压回上界 ——

    @Test
    fun `over upper bound scale pressed back and marked tooZoomed`() {
        val view = ViewBox.of(panX = 0.0, panY = 0.0, scale = 12.0, fitModeName = "FREE")
        val result = Bound.bound(view, plateW = 400.0, plateH = 300.0, viewW = 300.0, viewH = 400.0, maxScale = 8.0)
        assertFalse(result.invalid)
        assertTrue(result.tooZoomed)
        assertEquals(8.0, result.view.scale, 1e-9)
    }

    // —— ⑧ factor 非法保持原 scale ——

    @Test
    fun `illegal factor keeps original scale`() {
        val view = ViewBox.of(panX = 0.0, panY = 0.0, scale = 1.0, fitModeName = "FREE")
        val nonPositive = Zoom.zoom(view, factor = -1.0, focusX = 120.0, focusY = 90.0, viewW = 300.0, viewH = 400.0)
        assertTrue(nonPositive.invalid)
        assertEquals(view, nonPositive.view)

        val nanFactor = Zoom.zoom(view, factor = Double.NaN, focusX = 120.0, focusY = 90.0, viewW = 300.0, viewH = 400.0)
        assertTrue(nanFactor.invalid)
        assertEquals(view, nanFactor.view)
    }

    // —— ⑨ 缩放后钳进 [min,max] 标 clamped ——

    @Test
    fun `zoom level clamped into range`() {
        val view = ViewBox.of(panX = 0.0, panY = 0.0, scale = 1.0, fitModeName = "FREE")

        val up = Zoom.zoom(view, factor = 10.0, focusX = 120.0, focusY = 90.0, viewW = 300.0, viewH = 400.0)
        assertFalse(up.invalid)
        assertTrue(up.clamped)
        assertEquals(8.0, up.view.scale, 1e-9)

        val down = Zoom.zoom(view, factor = 0.2, focusX = 120.0, focusY = 90.0, viewW = 300.0, viewH = 400.0)
        assertTrue(down.clamped)
        assertEquals(0.5, down.view.scale, 1e-9)
    }

    // —— ⑩ 焦点不变量：同一图点落在屏幕同一处；焦点越界钳回标 focusClamped ——

    @Test
    fun `focus anchored image point stays under screen point`() {
        val view = ViewBox.of(panX = 0.0, panY = 0.0, scale = 1.0, fitModeName = "FREE")
        val focusX = 120.0
        val focusY = 90.0
        val beforeImageX = (focusX - view.panX) / view.scale
        val beforeImageY = (focusY - view.panY) / view.scale

        val result = Zoom.zoom(view, factor = 2.0, focusX = focusX, focusY = focusY, viewW = 300.0, viewH = 400.0)
        assertFalse(result.invalid)
        assertFalse(result.focusClamped)

        val afterImageX = (focusX - result.view.panX) / result.view.scale
        val afterImageY = (focusY - result.view.panY) / result.view.scale
        assertEquals(beforeImageX, afterImageX, 1e-9)
        assertEquals(beforeImageY, afterImageY, 1e-9)
    }

    @Test
    fun `out of viewport focus clamped back`() {
        val view = ViewBox.of(panX = 0.0, panY = 0.0, scale = 1.0, fitModeName = "FREE")
        val result = Zoom.zoom(
            view,
            factor = 1.5,
            focusX = 400.0,
            focusY = -5.0,
            viewW = 300.0,
            viewH = 400.0,
        )
        assertFalse(result.invalid)
        assertTrue(result.focusClamped)
        assertEquals(1.5, result.view.scale, 1e-9)
        // 焦点钳回 (300, 0)：图点 x = (300 − 0)/1 = 300，新平移 = 300 − 300×1.5 = −150；
        // 图点 y = 0，新平移 y 保持 0。
        assertEquals(-150.0, result.view.panX, 1e-9)
        assertEquals(0.0, result.view.panY, 1e-9)
    }

    // —— 记忆：replaced / appended / evicted / null store invalid / recall hit 与 miss ——

    @Test
    fun `remember appends replaces and evicts by lru`() {
        val store = Remember.newStore()
        val v1 = ViewBox.default()
        val first = Remember.remember(store, "plate-1", v1)
        assertTrue(first.appended)
        assertFalse(first.replaced)
        assertFalse(first.evicted)
        assertEquals(1, first.entries.size)

        val again = Remember.remember(store, "plate-1", v1)
        assertTrue(again.replaced)
        assertFalse(again.appended)

        val capped = Remember.remember(store, "plate-2", v1, cap = 2)
        assertTrue(capped.appended)
        assertFalse(capped.evicted)

        val third = Remember.remember(store, "plate-3", v1, cap = 2)
        assertTrue(third.evicted)
        assertEquals("plate-1", third.evictedId)
        assertFalse(third.entries.containsKey("plate-1"))
        assertTrue(third.entries.containsKey("plate-2"))
        assertTrue(third.entries.containsKey("plate-3"))
    }

    @Test
    fun `null store remembered invalid and recall misses`() {
        val bad = Remember.remember(null, "plate-x", ViewBox.default())
        assertTrue(bad.invalid)
        assertTrue(bad.entries.isEmpty())

        val miss = Remember.recall(null, "plate-x")
        assertFalse(miss.hit)
        assertNull(miss.view)

        val store = Remember.newStore()
        Remember.remember(store, "plate-9", ViewBox.default())
        val hit = Remember.recall(store, "plate-9")
        assertTrue(hit.hit)
        assertEquals(ViewBox.default(), hit.view)

        val absent = Remember.recall(store, "plate-404")
        assertFalse(absent.hit)
        assertNull(absent.view)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = AtlasViewStats()

        val fitWidth = ViewBox.of(0.0, 0.0, 1.0, "FIT_WIDTH")
        val free = ViewBox.of(Double.NaN, 0.0, -3.0, "NO_MODE")
        stats.recordView(fitWidth)
        stats.recordView(free)

        val centered = Bound.bound(ViewBox.default(), 200.0, 150.0, 300.0, 400.0)
        stats.recordBound(centered)
        val overZoom = Bound.bound(ViewBox.of(0.0, 0.0, 12.0, "FREE"), 400.0, 300.0, 300.0, 400.0)
        stats.recordBound(overZoom)

        val zoomed = Zoom.zoom(ViewBox.default(), 10.0, 120.0, 90.0, 300.0, 400.0)
        stats.recordZoom(zoomed)
        val badFactor = Zoom.zoom(ViewBox.default(), -2.0, 120.0, 90.0, 300.0, 400.0)
        stats.recordZoom(badFactor)

        val store = Remember.newStore()
        stats.recordRemember(Remember.remember(store, "p1", ViewBox.default()))
        stats.recordRemember(Remember.remember(store, "p1", ViewBox.default()))
        stats.recordRemember(Remember.remember(store, "p2", ViewBox.default(), cap = 1))
        stats.recordRecall(true)
        stats.recordRecall(false)

        val snap = stats.snapshot()
        assertEquals(2, snap.viewCount)
        assertEquals(1, snap.fitWidth)
        assertEquals(0, snap.fitFree)
        assertEquals(1, snap.fitBoth)
        assertEquals(0, snap.fitHeight)
        // free 视口：pan 非有限 clamped + scale 非法 assumed + invalid。
        assertEquals(1, snap.assumed)
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.centered)
        assertEquals(1, snap.tooZoomed)
        assertEquals(1, snap.zoomedBackCount)
        assertEquals(1, snap.replaced)
        assertEquals(1, snap.appended)
        assertEquals(1, snap.evicted)
        assertEquals(1, snap.hit)
        assertEquals(1, snap.miss)
        // 两条视口级别 1.0 与 1.0（free 视口回落 1.0）：平均 1.0，最大 1.0。
        assertEquals(1.0, snap.averageScale, 1e-9)
        assertEquals(1.0, snap.maxScale, 1e-9)
    }
}
