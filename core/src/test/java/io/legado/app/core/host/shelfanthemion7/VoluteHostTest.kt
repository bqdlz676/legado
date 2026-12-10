package io.legado.app.core.host.shelfanthemion7

// 〔孤儿待裁 1208〕被测主体 VoluteHost、VoluteModel 已随 mech 批单重构废弃，main 侧无替代实现；
// 用例与断言保留待组织者裁定（恢复实现 / 连带删测试），本轮不造新类型、不改断言、不删用例。
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfanthemion7 花带卷须状态机纯 JVM 单测。
 *
 * 判据回源 W614 §A：band [0,360]、scroll [0,28]；denseBand = band >= 288；
 * fullScroll = scroll >= 24；score = 0.35*(band/360.0) + 0.65*(scroll/28.0)；
 * Trace 任一 <0 拒绝；delta 可为负，不拒绝只钳制。断言按字段全等比对，改坏即红。
 */
class VoluteHostTest {

    // 空态：score 0.0，permille 0，快照键序为 band/scroll/denseBand/fullScroll/scorePermille。
    @Test
    fun `volute empty state score permille and keys`() {
        val host = VoluteHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(
            listOf("band", "scroll", "denseBand", "fullScroll", "scorePermille"),
            host.snapshot().keys.toList(),
        )
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // Trace 正常路径：180/14 接受，score 0.5 / 5000。
    @Test
    fun `volute trace normal accepted`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(180, 14))
        assertEquals(180, host.state().band)
        assertEquals(14, host.state().scroll)
        assertFalse(host.state().denseBand)
        assertFalse(host.state().fullScroll)
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(5000, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // Grow 正常路径：花带角加成。
    @Test
    fun `volute grow normal increases band`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(100, 5))
        host.dispatch(VoluteEvent.Grow(40))
        assertEquals(140, host.state().band)
    }

    // Curl 正常路径：卷须圈数加成。
    @Test
    fun `volute curl normal increases scroll`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(100, 5))
        host.dispatch(VoluteEvent.Curl(7))
        assertEquals(12, host.state().scroll)
    }

    // 拒绝：Trace 花带角为负。
    @Test
    fun `volute reject trace negative band`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(-1, 10))
        assertEquals(0, host.state().band)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Trace 卷须圈数为负。
    @Test
    fun `volute reject trace negative scroll`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(10, -1))
        assertEquals(0, host.state().scroll)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：Trace(180,14) 后 Grow(200)，band 钳 360，denseBand 置真，score 0.675 / 6750。
    @Test
    fun `volute clamp upper band by grow`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(180, 14))
        host.dispatch(VoluteEvent.Grow(200))
        assertEquals(360, host.state().band)
        assertTrue(host.state().denseBand)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.675, host.score(), 1e-6)
        assertEquals(6750, host.snapshot()["scorePermille"])
    }

    // 钳制上界：Trace(200,20) 后 Curl(10)，scroll 钳 28，fullScroll 置真。
    @Test
    fun `volute clamp upper scroll by curl`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(200, 20))
        host.dispatch(VoluteEvent.Curl(10))
        assertEquals(28, host.state().scroll)
        assertTrue(host.state().fullScroll)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负增量把 band 拖到 0。
    @Test
    fun `volute clamp lower band by negative grow`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(10, 5))
        host.dispatch(VoluteEvent.Grow(-40))
        assertEquals(0, host.state().band)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负增量把 scroll 拖到 0。
    @Test
    fun `volute clamp lower scroll by negative curl`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(10, 5))
        host.dispatch(VoluteEvent.Curl(-40))
        assertEquals(0, host.state().scroll)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Grow(0) 与重复 Trace 均不改状态，success 不加。
    @Test
    fun `volute idempotent zero grow and equal trace`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(180, 14))
        host.dispatch(VoluteEvent.Grow(0))
        host.dispatch(VoluteEvent.Trace(180, 14))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(2, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：300/25 同时置 denseBand 与 fullScroll，两计数各 +1。
    @Test
    fun `volute flag set dense and full`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(300, 25))
        assertTrue(host.state().denseBand)
        assertTrue(host.state().fullScroll)
        assertEquals(1, host.statsSnapshot()["denseBandCount"])
        assertEquals(1, host.statsSnapshot()["fullScrollCount"])
    }

    // flag 回落：低 band 低 scroll 后两 flag 归 false。
    @Test
    fun `volute flag fallback both false`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(300, 25))
        host.dispatch(VoluteEvent.Trace(10, 2))
        assertFalse(host.state().denseBand)
        assertFalse(host.state().fullScroll)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `volute invariant event total equals breakdown`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(180, 14))
        host.dispatch(VoluteEvent.Grow(0))
        host.dispatch(VoluteEvent.Trace(-1, 1))
        host.dispatch(VoluteEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零。
    @Test
    fun `volute reset restores empty and clears flags`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(300, 25))
        host.dispatch(VoluteEvent.Reset)
        assertEquals(VoluteModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["denseBand"])
        assertEquals(0, host.snapshot()["fullScroll"])
    }

    // 空态再 Reset 算幂等。
    @Test
    fun `volute empty reset idempotent`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 连续多事件终态：60/7 → Grow120 → Curl14 = 180/21，score 0.6625 / 6625。
    @Test
    fun `volute multi event final score and snapshot`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(60, 7))
        host.dispatch(VoluteEvent.Grow(120))
        host.dispatch(VoluteEvent.Curl(14))
        assertEquals(180, host.state().band)
        assertEquals(21, host.state().scroll)
        assertEquals(0.6625, host.score(), 1e-6)
        assertEquals(6625, host.snapshot()["scorePermille"])
    }

    // 守卫：Grow 只改写 band，fullScroll 保留旧值，不被首字段提前误判。
    @Test
    fun `volute grow preserves fullScroll flag`() {
        val host = VoluteHost()
        host.dispatch(VoluteEvent.Trace(300, 25))
        host.dispatch(VoluteEvent.Grow(-300))
        assertFalse(host.state().denseBand)
        assertTrue(host.state().fullScroll)
    }
}
