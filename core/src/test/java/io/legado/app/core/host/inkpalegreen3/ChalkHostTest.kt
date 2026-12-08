package io.legado.app.core.host.inkpalegreen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen3 淡绿釉状态机纯 JVM 单测。
 *
 * 判据回源 W612 §B：chalk [0.0,12.0]、wash [0.0,1.5]；matte = chalk>=9.0；
 * fluid = wash>=1.0；score = 0.6*(chalk/12.0) + 0.4*(wash/1.5)。
 * NaN/±Inf 入参拒绝；断言按字段全等比对，改坏即红。
 */
class ChalkHostTest {

    // 空态：score 0.0，permille 0，事件总数 0。
    @Test
    fun `chalk3 empty state score zero`() {
        val host = ChalkHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：chalk, wash, matte, fluid, scorePermille。
    @Test
    fun `chalk3 snapshot keys match model field order`() {
        val host = ChalkHost()
        assertEquals(
            listOf("chalk", "wash", "matte", "fluid", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Blend 正常路径：6.0/0.5 接受，无钳制，success 1。
    @Test
    fun `chalk3 blend normal accepted without clamp`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(6.0, 0.5))
        assertEquals(6.0, host.state().chalk, 1e-6)
        assertEquals(0.5, host.state().wash, 1e-6)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Add 正常路径：chalk 加增量。
    @Test
    fun `chalk3 add normal increases chalk`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(4.0, 0.4))
        host.dispatch(ChalkEvent.Add(2.0))
        assertEquals(6.0, host.state().chalk, 1e-6)
    }

    // Thin 正常路径：wash 加增量。
    @Test
    fun `chalk3 thin normal increases wash`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(4.0, 0.4))
        host.dispatch(ChalkEvent.Thin(0.2))
        assertEquals(0.6, host.state().wash, 1e-6)
    }

    // 拒绝：Blend 首参 NaN，状态与计数不动。
    @Test
    fun `chalk3 reject nan blend`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(Double.NaN, 0.5))
        assertEquals(0.0, host.state().chalk, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Blend 次参 +Inf，真实可达分支。
    @Test
    fun `chalk3 reject positive infinity blend`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(5.0, Double.POSITIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 拒绝：Add 增量 NaN。
    @Test
    fun `chalk3 reject nan add`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Add(Double.NaN))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().matte)
    }

    // 钳制上界：chalk 钳 12.0，wash 钳 1.5，两次各计 clamped。
    @Test
    fun `chalk3 clamp upper both fields`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(0.0, 0.0))
        host.dispatch(ChalkEvent.Add(100.0))
        host.dispatch(ChalkEvent.Thin(10.0))
        assertEquals(12.0, host.state().chalk, 1e-6)
        assertEquals(1.5, host.state().wash, 1e-6)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：chalk 钳 0.0，wash 钳 0.0。
    @Test
    fun `chalk3 clamp lower both fields`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(6.0, 0.8))
        host.dispatch(ChalkEvent.Add(-20.0))
        host.dispatch(ChalkEvent.Thin(-5.0))
        assertEquals(0.0, host.state().chalk, 1e-6)
        assertEquals(0.0, host.state().wash, 1e-6)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Add(0.0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `chalk3 idempotent add zero delta`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Add(0.0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Blend 与当前规格完全相等。
    @Test
    fun `chalk3 idempotent blend equal current`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(6.0, 0.5))
        host.dispatch(ChalkEvent.Blend(6.0, 0.5))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：chalk>=9.0 且 wash>=1.0，两 flag 计数各 +1。
    @Test
    fun `chalk3 flag set matte and fluid`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(9.0, 1.0))
        assertTrue(host.state().matte)
        assertTrue(host.state().fluid)
        assertEquals(1, host.statsSnapshot()["matteCount"])
        assertEquals(1, host.statsSnapshot()["fluidCount"])
        assertEquals(0.7166667, host.score(), 1e-6)
        assertEquals(7167, host.snapshot()["scorePermille"])
    }

    // flag 回落：低 chalk 低 wash 后两 flag 归 false。
    @Test
    fun `chalk3 flag fallback both false`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(12.0, 1.5))
        host.dispatch(ChalkEvent.Blend(5.0, 0.3))
        assertFalse(host.state().matte)
        assertFalse(host.state().fluid)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `chalk3 invariant event total equals breakdown`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(6.0, 0.5))
        host.dispatch(ChalkEvent.Add(0.0))
        host.dispatch(ChalkEvent.Blend(Double.NaN, 0.2))
        host.dispatch(ChalkEvent.Thin(0.2))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原并清 flag：置真再 Reset，回到全零全 false。
    @Test
    fun `chalk3 reset restores empty and clears flags`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(12.0, 1.5))
        host.dispatch(ChalkEvent.Reset)
        assertEquals(ChalkModel(0.0, 0.0, false, false), host.state())
    }

    // 空态 Reset 算幂等。
    @Test
    fun `chalk3 reset on empty is idempotent`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：9.0/1.0 → Thin1.0 = 9.0/1.5。
    @Test
    fun `chalk3 multi event final score and snapshot`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(9.0, 1.0))
        host.dispatch(ChalkEvent.Thin(1.0))
        assertEquals(9.0, host.state().chalk, 1e-6)
        assertEquals(1.5, host.state().wash, 1e-6)
        assertTrue(host.state().matte)
        assertTrue(host.state().fluid)
        assertEquals(0.85, host.score(), 1e-6)
        assertEquals(8500, host.snapshot()["scorePermille"])
    }

    // 闸门下界：chalk 低于 9.0 不置 matte；wash 仍达 1.0 置 fluid。
    @Test
    fun `chalk3 matte below threshold stays false`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(8.999, 1.0))
        assertFalse(host.state().matte)
        assertTrue(host.state().fluid)
    }

    // 闸门下界：wash 低于 1.0 不置 fluid；chalk 仍达 9.0 置 matte。
    @Test
    fun `chalk3 fluid below threshold stays false`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(9.0, 0.999))
        assertTrue(host.state().matte)
        assertFalse(host.state().fluid)
    }

    // 拒绝：Thin 增量 NaN，状态不动，rejected +1。
    @Test
    fun `chalk3 reject nan thin`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Thin(Double.NaN))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0.0, host.state().wash, 1e-6)
    }

    // 有限负增量放行：Add(-2.0) 从 6.0 回落到 4.0，不拒绝。
    @Test
    fun `chalk3 finite negative delta accepted`() {
        val host = ChalkHost()
        host.dispatch(ChalkEvent.Blend(6.0, 0.5))
        host.dispatch(ChalkEvent.Add(-2.0))
        assertEquals(4.0, host.state().chalk, 1e-6)
        assertEquals(0, host.statsSnapshot()["rejectedCount"])
    }
}
