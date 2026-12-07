package io.legado.app.core.host.shelfanthemion6

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfanthemion6 花带与花瓣状态机纯 JVM 单测。
 *
 * 判据回源 W611 §A：band [0,320]、petal [0,24]；denseBand = band >= 256；
 * fullPetal = petal >= 20；score = 0.45*(band/320.0) + 0.55*(petal/24.0)；
 * Extend/Widen 只增，delta < 0 拒绝；Lay 任一字段 <0 拒绝。
 * 断言按字段全等比对，改坏即红。
 */
class AnthemionHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `anthemion empty state score zero and permille zero`() {
        val host = AnthemionHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：band, petal, denseBand, fullPetal, scorePermille。
    @Test
    fun `anthemion snapshot keys match model field order`() {
        val host = AnthemionHost()
        assertEquals(
            listOf("band", "petal", "denseBand", "fullPetal", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Lay 正常路径：160/12 接受，无钳制，score 0.5 / 5000，两 flag 均未达阈。
    @Test
    fun `anthemion lay normal accepted without clamp`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(160, 12))
        assertEquals(160, host.state().band)
        assertEquals(12, host.state().petal)
        assertFalse(host.state().denseBand)
        assertFalse(host.state().fullPetal)
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(5000, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // Extend 正常路径：花带宽度加成。
    @Test
    fun `anthemion extend normal increases band`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(100, 10))
        host.dispatch(AnthemionEvent.Extend(60))
        assertEquals(160, host.state().band)
        assertEquals(10, host.state().petal)
    }

    // Widen 正常路径：花瓣枚数加成。
    @Test
    fun `anthemion widen normal increases petal`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(100, 10))
        host.dispatch(AnthemionEvent.Widen(6))
        assertEquals(16, host.state().petal)
    }

    // 拒绝：Lay 负 band。
    @Test
    fun `anthemion reject lay negative band`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(-1, 12))
        assertEquals(0, host.state().band)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Extend 负 delta。
    @Test
    fun `anthemion reject extend negative delta`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Extend(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertFalse(host.state().denseBand)
    }

    // 拒绝：Widen 负 delta。
    @Test
    fun `anthemion reject widen negative delta`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Widen(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().fullPetal)
    }

    // 钳制上界：Lay(160,12) 后 Extend(400)，band 钳 320，denseBand 置真，clamped 1。
    @Test
    fun `anthemion clamp upper band extend`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(160, 12))
        host.dispatch(AnthemionEvent.Extend(400))
        assertEquals(320, host.state().band)
        assertTrue(host.state().denseBand)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.725, host.score(), 1e-6)
        assertEquals(7250, host.snapshot()["scorePermille"])
    }

    // 钳制上界：Lay(100,30)，petal 钳 24，fullPetal 置真。
    @Test
    fun `anthemion clamp upper petal lay`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(100, 30))
        assertEquals(24, host.state().petal)
        assertTrue(host.state().fullPetal)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 下界守卫：零增量幂等，负入参拒绝，状态不被拖到负值。
    @Test
    fun `anthemion lower bound stays zero`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Extend(0))
        host.dispatch(AnthemionEvent.Widen(0))
        host.dispatch(AnthemionEvent.Lay(-5, -5))
        assertEquals(0, host.state().band)
        assertEquals(0, host.state().petal)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
    }

    // 幂等：Extend(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `anthemion idempotent extend zero`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Extend(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Lay 与当前规格完全相等。
    @Test
    fun `anthemion idempotent lay equal`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(160, 12))
        host.dispatch(AnthemionEvent.Lay(160, 12))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：300/22 同时置 denseBand 与 fullPetal，两计数各 +1。
    @Test
    fun `anthemion flag set dense band and full petal`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(300, 22))
        assertTrue(host.state().denseBand)
        assertTrue(host.state().fullPetal)
        assertEquals(1, host.statsSnapshot()["denseBandCount"])
        assertEquals(1, host.statsSnapshot()["fullPetalCount"])
        assertEquals(0.926042, host.score(), 1e-6)
        assertEquals(9260, host.snapshot()["scorePermille"])
    }

    // flag 回落：低 band 低 petal 后两 flag 归 false。
    @Test
    fun `anthemion flag fallback both false`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(300, 22))
        host.dispatch(AnthemionEvent.Lay(100, 5))
        assertFalse(host.state().denseBand)
        assertFalse(host.state().fullPetal)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `anthemion invariant event total equals breakdown`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(160, 12))
        host.dispatch(AnthemionEvent.Extend(60))
        host.dispatch(AnthemionEvent.Widen(-2))
        host.dispatch(AnthemionEvent.Extend(0))
        host.dispatch(AnthemionEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零；空态再 Reset 算幂等。
    @Test
    fun `anthemion reset restores empty and clears flags`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(300, 22))
        host.dispatch(AnthemionEvent.Reset)
        assertEquals(AnthemionModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["denseBand"])
        assertEquals(0, host.snapshot()["fullPetal"])
        host.dispatch(AnthemionEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 连续多事件终态：120/10 → Extend120 → Widen8 = 240/18，score 0.75 / 7500。
    @Test
    fun `anthemion multi event final score and snapshot`() {
        val host = AnthemionHost()
        host.dispatch(AnthemionEvent.Lay(120, 10))
        host.dispatch(AnthemionEvent.Extend(120))
        host.dispatch(AnthemionEvent.Widen(8))
        assertEquals(240, host.state().band)
        assertEquals(18, host.state().petal)
        assertFalse(host.state().denseBand)
        assertFalse(host.state().fullPetal)
        assertEquals(0.75, host.score(), 1e-6)
        assertEquals(7500, host.snapshot()["scorePermille"])
    }
}
