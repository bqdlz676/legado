package io.legado.app.core.host.maproute

import io.legado.app.core.host.maproute.MapRouteEvent
import io.legado.app.core.host.maproute.MapRouteHost
import io.legado.app.core.host.maproute.MapRouteMark
import io.legado.app.core.host.maproute.MapRouteStage
import io.legado.app.core.host.maproute.MapRouteStats
import io.legado.app.core.host.maproute.Waypoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * maproute 地图路线状态机纯 JVM 单测。
 *
 * 判据回源派单 W-419 §C：坐标归一化过滤、不足两点成线、游标末尾不动、
 * 缩放钳制、同 id 先到者优先、四态显式。断言按字段全等比对，改坏即红。
 * 浮点断言统一带 1e-4f 容差，禁裸 == 比 Float。
 */
class MapRouteHostTest {

    private fun wp(id: String, x: Float, y: Float): Waypoint = Waypoint(id, x, y)

    private fun hostWithTwo(): MapRouteHost {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(wp("a", 0.1f, 0.2f), wp("b", 0.8f, 0.9f)),
            ),
        )
        return host
    }

    // §C 判据①：两个合法航点原样保留，进 Ready。
    @Test
    fun `valid waypoints kept in order`() {
        val host = hostWithTwo()
        assertEquals(2, host.state().points.size)
        assertEquals("a", host.state().points.first().id)
        assertEquals(MapRouteStage.Ready, host.stage())
    }

    // §C 判据①：x / y 任一分量越界的点丢弃，计 dropped。
    @Test
    fun `out of range coordinates dropped`() {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(
                    wp("a", 0.1f, 0.2f),
                    wp("neg-x", -0.2f, 0.5f),
                    wp("big-y", 0.5f, 1.4f),
                    wp("b", 0.8f, 0.9f),
                ),
            ),
        )
        assertEquals(2, host.state().points.size)
        assertEquals(2, host.stats().dropped)
    }

    // §C 判据⑤：同 id 重复点保留先到者，后到者计 deduped。
    @Test
    fun `duplicate id keeps first arrival`() {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(
                    wp("a", 0.1f, 0.2f),
                    wp("a", 0.7f, 0.7f),
                    wp("b", 0.8f, 0.9f),
                ),
            ),
        )
        assertEquals(2, host.state().points.size)
        assertEquals(0.1f, host.state().points.first().x, 1e-4f)
        assertEquals(1, host.stats().deduped)
    }

    // §C 判据②：有效航点不足两点无法成线，state 为空，计 tooFew。
    @Test
    fun `fewer than two valid points too few and empty`() {
        val host = MapRouteHost()
        val result = host.accept(
            MapRouteEvent.DataReady(listOf(wp("only", 0.3f, 0.4f))),
        )
        assertEquals(MapRouteMark.TOO_FEW, result.mark)
        assertTrue(host.state().points.isEmpty())
        assertEquals(1, host.stats().tooFew)
        assertEquals(MapRouteStage.Empty, host.stage())
    }

    // §C 判据③：Advance 游标前进一格。
    @Test
    fun `advance moves cursor`() {
        val host = hostWithTwo()
        val result = host.accept(MapRouteEvent.Advance)
        assertEquals(MapRouteMark.OK, result.mark)
        assertEquals(1, host.state().cursor)
    }

    // §C 判据③：已在末尾再 Advance 不动，计 noop。
    @Test
    fun `advance at end is noop`() {
        val host = hostWithTwo()
        host.accept(MapRouteEvent.Advance)
        val result = host.accept(MapRouteEvent.Advance)
        assertEquals(MapRouteMark.NOOP, result.mark)
        assertEquals(1, host.stats().noop)
        assertEquals(1, host.state().cursor)
    }

    // §C 判据④：zoom 低于 0.3 钳到 0.3，计 clamped。
    @Test
    fun `zoom clamped below lower bound`() {
        val host = hostWithTwo()
        host.accept(MapRouteEvent.SetZoom(0.05f))
        assertEquals(0.3f, host.state().zoom, 1e-4f)
        assertEquals(1, host.stats().clamped)
    }

    // §C 判据④：zoom 高于 4.0 钳到 4.0，计 clamped。
    @Test
    fun `zoom clamped above upper bound`() {
        val host = hostWithTwo()
        host.accept(MapRouteEvent.SetZoom(9.0f))
        assertEquals(4.0f, host.state().zoom, 1e-4f)
        assertEquals(1, host.stats().clamped)
    }

    // 边界兜底：NaN 缩放被拒，旧缩放保持不变。
    @Test
    fun `non finite zoom rejected and unchanged`() {
        val host = hostWithTwo()
        val result = host.accept(MapRouteEvent.SetZoom(Float.NaN))
        assertEquals(MapRouteMark.REJECTED, result.mark)
        assertEquals(1.0f, host.state().zoom, 1e-4f)
        assertEquals(1, host.stats().rejected)
    }

    // §C 判据⑥：无路线 Empty；过滤 / 去重 / 钳制任一发生进 Degraded。
    @Test
    fun `stage empty ready and degraded`() {
        val fresh = MapRouteHost()
        assertEquals(MapRouteStage.Empty, fresh.stage())
        val ready = hostWithTwo()
        assertEquals(MapRouteStage.Ready, ready.stage())
        val degraded = MapRouteHost()
        degraded.accept(
            MapRouteEvent.DataReady(
                listOf(wp("a", 0.1f, 0.2f), wp("bad", 1.7f, 0.5f), wp("b", 0.8f, 0.9f)),
            ),
        )
        assertEquals(MapRouteStage.Degraded, degraded.stage())
    }

    // 空路线上 Advance 直接 noop，不抛异常。
    @Test
    fun `advance on empty route noop`() {
        val host = MapRouteHost()
        val result = host.accept(MapRouteEvent.Advance)
        assertEquals(MapRouteMark.NOOP, result.mark)
        assertEquals(1, host.stats().noop)
    }

    // Reset 清空路线；累计统计不清零。
    @Test
    fun `reset clears route while stats retained`() {
        val host = hostWithTwo()
        host.accept(MapRouteEvent.Advance)
        host.accept(MapRouteEvent.Reset)
        assertTrue(host.state().points.isEmpty())
        assertEquals(0, host.state().cursor)
        assertTrue(host.stats().events >= 2)
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWithTwo()
        val stats = host.stats()
        assertFalse(MapRouteStats.Empty === stats)
        assertEquals(0, MapRouteStats.Empty.snapshot()["dropped"])
        assertTrue(stats.snapshot().containsKey("deduped"))
        assertTrue(stats.snapshot().containsKey("tooFew"))
        assertTrue(stats.snapshot().containsKey("noop"))
    }

    // 混合场景：越界坐标 + 重复 id 同时发生，Degraded 且两类计数各自独立。
    @Test
    fun `mixed dropped and deduped degraded independently`() {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(
                    wp("a", 0.1f, 0.2f),
                    wp("ghost", 2.0f, 0.5f),
                    wp("a", 0.6f, 0.6f),
                    wp("b", 0.8f, 0.9f),
                ),
            ),
        )
        assertEquals(1, host.stats().dropped)
        assertEquals(1, host.stats().deduped)
        assertEquals(MapRouteStage.Degraded, host.stage())
    }

    // 边界坐标 0 与 1 落在合法域内，原样保留。
    @Test
    fun `boundary zero and one kept valid`() {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(wp("lo", 0f, 0f), wp("hi", 1f, 1f)),
            ),
        )
        assertEquals(2, host.state().points.size)
        assertEquals(0, host.stats().dropped)
    }

    // 复位保留已累计的 dropped 计数。
    @Test
    fun `reset retains dropped tally`() {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(wp("a", 0.1f, 0.2f), wp("bad", 1.7f, 0.5f), wp("b", 0.8f, 0.9f)),
            ),
        )
        host.accept(MapRouteEvent.Reset)
        assertEquals(1, host.stats().dropped)
    }

    // 初始快照游标为 0、缩放为默认 1.0。
    @Test
    fun `initial cursor and zoom defaults`() {
        val host = MapRouteHost()
        assertEquals(0, host.state().cursor)
        assertEquals(1.0f, host.state().zoom, 1e-4f)
    }

    // 快照固定七个键。
    @Test
    fun `snapshot exposes seven fixed keys`() {
        val snap = MapRouteHost().stats().snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("events"))
        assertTrue(snap.containsKey("rejected"))
    }

    @Test
    fun `positiveInf waypoint dropped and kept finite`() {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(
                    wp("a", 0.1f, 0.2f),
                    wp("inf", Float.POSITIVE_INFINITY, 0.5f),
                    wp("b", 0.8f, 0.9f),
                ),
            ),
        )
        assertEquals(2, host.state().points.size)
        assertEquals(1, host.stats().dropped)
        assertFalse(host.state().points.any { !it.x.isFinite() || !it.y.isFinite() })
    }

    @Test
    fun `negativeInf waypoint rejected without entering route`() {
        val host = MapRouteHost()
        host.accept(
            MapRouteEvent.DataReady(
                listOf(
                    wp("a", 0.2f, 0.3f),
                    wp("neg", Float.NEGATIVE_INFINITY, 0.7f),
                    wp("b", 0.6f, 0.4f),
                ),
            ),
        )
        assertEquals(2, host.state().points.size)
        assertEquals(1, host.stats().dropped)
        assertFalse(host.state().points.any { !it.x.isFinite() || !it.y.isFinite() })
    }

    // 全空清单无法成线，计 tooFew 且路线为空。
    @Test
    fun `empty list ready too few`() {
        val host = MapRouteHost()
        val result = host.accept(MapRouteEvent.DataReady(emptyList()))
        assertEquals(MapRouteMark.TOO_FEW, result.mark)
        assertTrue(host.state().points.isEmpty())
        assertEquals(1, host.stats().tooFew)
    }
}
