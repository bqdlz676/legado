package io.legado.app.ui.map.projroute

import io.legado.app.core.host.maproute.MapRouteStage
import io.legado.app.core.host.mercproj.MercprojStage
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 投影 / 巡游路径模型单测：状态流转 / 正反算对照 / 桥确实被调 / 空态 / 拒收降级。
 *
 * 断言经 [ProjRouteModel] → [ProjRouteBridge] 打到 core
 * [io.legado.app.core.host.mercproj.MercprojHost] /
 * [io.legado.app.core.host.maproute.MapRouteHost]；像素 / 微度按 core 真实公式手算，改坏即红。
 */
class ProjRouteModelTest {

    private class FakeClock(var now: Long) : ClockPort {
        override fun nowMillis(): Long = now
    }

    private fun model(bridge: ProjRouteBridge = ProjRouteBridge(FakeClock(0L))) =
        ProjRouteModel(bridge)

    @Test
    fun `forward ready returns world pixels in range`() {
        val m = model()
        val view = m.forward("116.4", "39.9", "2")
        assertEquals(MercprojStage.Ready, view.stage)
        // 256 << 2 = 1024；x = (116.4°+180°) * 1024 / 360° ≈ 843.09 → 截 843。
        assertEquals(843, view.x)
        assertTrue(view.y in 0L..1024L)
    }

    @Test
    fun `forward out-of-range longitude fails`() {
        val m = model()
        val view = m.forward("200", "30", "2")
        assertEquals(MercprojStage.Failed, view.stage)
        assertTrue(view.reason != null)
    }

    @Test
    fun `back projection returns zero micro degrees at center`() {
        val m = model()
        val view = m.back("512", "512", "2")
        assertEquals(MercprojStage.Ready, view.stage)
        assertEquals(0L, view.lonMicro)
        assertEquals(0L, view.latMicro)
    }

    @Test
    fun `route ready keeps two valid waypoints`() {
        val bridge = ProjRouteBridge(FakeClock(0L))
        val m = model(bridge)
        val view = m.loadRoute(
            listOf(
                RouteInput("a", "0.2", "0.3"),
                RouteInput("b", "0.7", "0.6"),
            ),
        )
        assertEquals(MapRouteStage.Ready, view.stage)
        assertEquals(2, view.rows.size)
        // 桥确实被调：core 事件计数随投递递增。
        assertTrue(bridge.routeStats().events >= 1)
    }

    @Test
    fun `route too few waypoints yields empty with reason`() {
        val m = model()
        val view = m.loadRoute(listOf(RouteInput("a", "0.2", "0.3")))
        assertEquals(MapRouteStage.Empty, view.stage)
        assertTrue(view.reason?.contains("too-few") == true)
        assertTrue(view.rows.isEmpty())
    }

    @Test
    fun `route advance moves cursor then noop at end`() {
        val m = model()
        m.loadRoute(
            listOf(
                RouteInput("a", "0.2", "0.3"),
                RouteInput("b", "0.7", "0.6"),
            ),
        )
        val first = m.advance()
        assertEquals(1, first.cursor)
        val second = m.advance()
        assertEquals(1, second.cursor)
        assertEquals(1, second.noop)
    }

    @Test
    fun `route out-of-range point dropped and degraded`() {
        val m = model()
        val view = m.loadRoute(
            listOf(
                RouteInput("a", "1.5", "0.2"),
                RouteInput("b", "0.7", "0.6"),
                RouteInput("c", "0.3", "0.8"),
            ),
        )
        assertEquals(MapRouteStage.Degraded, view.stage)
        assertEquals(1, view.dropped)
        assertEquals(2, view.rows.size)
    }

    @Test
    fun `route zoom clamps to upper bound and counts clamp`() {
        val m = model()
        m.loadRoute(
            listOf(
                RouteInput("a", "0.2", "0.3"),
                RouteInput("b", "0.7", "0.6"),
            ),
        )
        val view = m.setZoom("9")
        assertEquals(4.0f, view.zoom, 0.0001f)
        assertEquals(1, view.clamped)
    }
}
