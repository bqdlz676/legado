package io.legado.app.core.host.inkverdigris6

// 〔孤儿待裁 1208〕被测主体 CoatHost、VerdigrisCoatModel 已随 mech 批单重构废弃，main 侧无替代实现；
// 用例与断言保留待组织者裁定（恢复实现 / 连带删测试），本轮不造新类型、不改断言、不删用例。
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkverdigris6 铜绿沉积状态机纯 JVM 单测。
 *
 * 判据回源 W614 §B：coat [0.0,7.0]、damp [0.0,2.5]；crusted = coat >= 5.25；
 * humid = damp >= 1.75；score = 0.45*(coat/7.0) + 0.55*(damp/2.5)；
 * 任一 Double 入参 !isFinite() 拒绝；delta 可为负，不拒绝只钳制。
 * 断言按字段全等比对，改坏即红。
 */
class CoatHostTest {

    // 空态：score 0.0，permille 0，快照键序为 coat/damp/crusted/humid/scorePermille。
    @Test
    fun `coat empty state score permille and keys`() {
        val host = CoatHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(
            listOf("coat", "damp", "crusted", "humid", "scorePermille"),
            host.snapshot().keys.toList(),
        )
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // Spread 正常路径：5.25/1.25 接受，crusted 置真，score 0.6125 / 6125。
    @Test
    fun `coat spread normal accepted`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(5.25, 1.25))
        assertEquals(5.25, host.state().coat, 1e-6)
        assertEquals(1.25, host.state().damp, 1e-6)
        assertTrue(host.state().crusted)
        assertFalse(host.state().humid)
        assertEquals(0.6125, host.score(), 1e-6)
        assertEquals(6125, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // Layer 正常路径：沉积厚度加成。
    @Test
    fun `coat layer normal increases coat`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(1.0, 0.5))
        host.dispatch(CoatEvent.Layer(2.0))
        assertEquals(3.0, host.state().coat, 1e-6)
    }

    // Dry 正常路径：湿度加成。
    @Test
    fun `coat dry normal increases damp`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(1.0, 0.5))
        host.dispatch(CoatEvent.Dry(1.0))
        assertEquals(1.5, host.state().damp, 1e-6)
    }

    // 拒绝：Spread 厚度为 NaN。
    @Test
    fun `coat reject spread nan coat`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(Double.NaN, 0.5))
        assertEquals(0.0, host.state().coat, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Spread 湿度为 +Infinity。
    @Test
    fun `coat reject spread positive infinity damp`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(1.0, Double.POSITIVE_INFINITY))
        assertEquals(0.0, host.state().damp, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 拒绝：Layer 增量为 NaN。
    @Test
    fun `coat reject layer non finite delta`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Layer(Double.NaN))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().crusted)
    }

    // 拒绝：Dry 增量为 -Infinity。
    @Test
    fun `coat reject dry negative infinity delta`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Dry(Double.NEGATIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().humid)
    }

    // 钳制上界：Spread(3.0,1.0) 后 Layer(5.0)，coat 钳 7.0，crusted 置真。
    @Test
    fun `coat clamp upper coat by layer`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(3.0, 1.0))
        host.dispatch(CoatEvent.Layer(5.0))
        assertEquals(7.0, host.state().coat, 1e-6)
        assertTrue(host.state().crusted)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：Spread(5.25,1.25) 后 Dry(5.0)，damp 钳 2.5，humid 置真，score 0.8875 / 8875。
    @Test
    fun `coat clamp upper damp by dry`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(5.25, 1.25))
        host.dispatch(CoatEvent.Dry(5.0))
        assertEquals(2.5, host.state().damp, 1e-6)
        assertTrue(host.state().humid)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.8875, host.score(), 1e-6)
        assertEquals(8875, host.snapshot()["scorePermille"])
    }

    // 钳制下界：负增量把两项都拖到 0.0，clamped 2。
    @Test
    fun `coat clamp lower by negative deltas`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(1.0, 1.0))
        host.dispatch(CoatEvent.Layer(-3.0))
        host.dispatch(CoatEvent.Dry(-3.0))
        assertEquals(0.0, host.state().coat, 1e-6)
        assertEquals(0.0, host.state().damp, 1e-6)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Layer(0.0) 与重复 Spread 均不改状态，success 不加。
    @Test
    fun `coat idempotent zero layer and equal spread`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(5.25, 1.0))
        host.dispatch(CoatEvent.Layer(0.0))
        host.dispatch(CoatEvent.Spread(5.25, 1.0))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(2, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：5.25/1.75 同时置 crusted 与 humid，两计数各 +1。
    @Test
    fun `coat flag set crusted and humid`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(5.25, 1.75))
        assertTrue(host.state().crusted)
        assertTrue(host.state().humid)
        assertEquals(1, host.statsSnapshot()["crustedCount"])
        assertEquals(1, host.statsSnapshot()["humidCount"])
    }

    // flag 回落：低 coat 低 damp 后两 flag 归 false。
    @Test
    fun `coat flag fallback both false`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(5.25, 1.75))
        host.dispatch(CoatEvent.Spread(1.0, 0.2))
        assertFalse(host.state().crusted)
        assertFalse(host.state().humid)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `coat invariant event total equals breakdown`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(5.25, 1.0))
        host.dispatch(CoatEvent.Layer(0.0))
        host.dispatch(CoatEvent.Layer(Double.NaN))
        host.dispatch(CoatEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零。
    @Test
    fun `coat reset restores empty and clears flags`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(5.25, 1.75))
        host.dispatch(CoatEvent.Reset)
        assertEquals(VerdigrisCoatModel(0.0, 0.0, false, false), host.state())
        assertEquals(0, host.snapshot()["crusted"])
        assertEquals(0, host.snapshot()["humid"])
    }

    // 空态再 Reset 算幂等。
    @Test
    fun `coat empty reset idempotent`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 连续多事件终态：3.5/1.0 → Layer3.5 → Dry1.5 = 7.0/2.5，score 1.0 / 10000。
    @Test
    fun `coat multi event final score and snapshot`() {
        val host = CoatHost()
        host.dispatch(CoatEvent.Spread(3.5, 1.0))
        host.dispatch(CoatEvent.Layer(3.5))
        host.dispatch(CoatEvent.Dry(1.5))
        assertEquals(7.0, host.state().coat, 1e-6)
        assertEquals(2.5, host.state().damp, 1e-6)
        assertTrue(host.state().crusted)
        assertTrue(host.state().humid)
        assertEquals(1.0, host.score(), 1e-6)
        assertEquals(10000, host.snapshot()["scorePermille"])
    }
}
