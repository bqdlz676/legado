package io.legado.app.core.host.readingchartarium2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium2 书板尺寸状态机纯 JVM 单测。
 *
 * 判据回源 W609 §C：spine [0,180]、cape [0,64]；wide 为 latch 不回落（Reset 除外）；
 * deepCape 不 latch；score = 0.5*(spine/180.0) + 0.5*(cape/64.0)。
 */
class ChartariumHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `chartarium empty state score zero`() {
        val host = ChartariumHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：spine, cape, wide, deepCape, scorePermille。
    @Test
    fun `chartarium snapshot keys match model field order`() {
        val host = ChartariumHost()
        assertEquals(
            listOf("spine", "cape", "wide", "deepCape", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Fit 正常路径：120/48 置 wide 与 deepCape，wideCount 记 latch 置真一次。
    @Test
    fun `fit normal sets wide and deep cape`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        assertTrue(host.state().wide)
        assertTrue(host.state().deepCape)
        assertEquals(0.708333, host.score(), 1e-6)
        assertEquals(7083, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["wideCount"])
        assertEquals(1, host.statsSnapshot()["deepCapeCount"])
    }

    @Test
    fun `deep cape not re-counted on spine widen while cape stays deep`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        host.dispatch(ChartariumEvent.Widen(5))
        assertTrue(host.state().deepCape)
        assertEquals(1, host.statsSnapshot()["deepCapeCount"])
    }

    // Widen 正常路径：书脊厚度加成。
    @Test
    fun `widen normal increases spine`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(60, 20))
        host.dispatch(ChartariumEvent.Widen(30))
        assertEquals(90, host.state().spine)
    }

    // Deepen 正常路径：护板宽度加成到阈值判 deepCape。
    @Test
    fun `deepen normal increases cape`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(60, 20))
        host.dispatch(ChartariumEvent.Deepen(12))
        assertEquals(32, host.state().cape)
        assertTrue(host.state().deepCape)
    }

    // Reset 复原：回到全零全 false。
    @Test
    fun `chartarium reset restores empty state`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        host.dispatch(ChartariumEvent.Reset)
        assertEquals(ChartariumModel(0, 0, false, false), host.state())
    }

    // 拒绝：Fit 负 spine。
    @Test
    fun `reject negative fit`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(-1, 20))
        assertEquals(0, host.state().spine)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Widen 负 delta。
    @Test
    fun `reject negative widen`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Widen(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 拒绝：Deepen 负 delta。
    @Test
    fun `reject negative deepen`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Deepen(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().deepCape)
    }

    // 钳制上界：Widen(200) spine 钳到 180，clamped 1。
    @Test
    fun `clamp upper spine`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Widen(200))
        assertEquals(180, host.state().spine)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(5000, host.snapshot()["scorePermille"])
    }

    // 下界守卫：spine/cape 已为 0 时，零增量与负入参都不把状态拖到负值。
    @Test
    fun `lower bound stays zero`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Widen(0))
        host.dispatch(ChartariumEvent.Deepen(0))
        host.dispatch(ChartariumEvent.Fit(-5, -5))
        assertEquals(0, host.state().spine)
        assertEquals(0, host.state().cape)
    }

    // 幂等：Widen(0) 状态不变，idempotent +1。
    @Test
    fun `idempotent widen zero`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Widen(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Fit 与当前规格完全相等。
    @Test
    fun `idempotent fit equal`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        host.dispatch(ChartariumEvent.Fit(120, 48))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // latch 专项：wide 置真后，低 spine 事件不使其回落。
    @Test
    fun `latch wide does not fall back`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        host.dispatch(ChartariumEvent.Fit(60, 20))
        assertTrue(host.state().wide)
        assertEquals(0.322917, host.score(), 1e-6)
        assertEquals(3229, host.snapshot()["scorePermille"])
    }

    // deepCape 不 latch：护板回落后 deepCape 归 false。
    @Test
    fun `deep cape falls back`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        host.dispatch(ChartariumEvent.Fit(60, 20))
        assertFalse(host.state().deepCape)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `chartarium invariant event total equals breakdown`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        host.dispatch(ChartariumEvent.Widen(20))
        host.dispatch(ChartariumEvent.Deepen(-5))
        host.dispatch(ChartariumEvent.Widen(0))
        host.dispatch(ChartariumEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 清零 latch：置真后 Reset 两 flag 归 false；空态再 Reset 算幂等。
    @Test
    fun `reset clears latch and empty reset is idempotent`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(120, 48))
        host.dispatch(ChartariumEvent.Reset)
        assertFalse(host.state().wide)
        assertFalse(host.state().deepCape)
        host.dispatch(ChartariumEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 连续多事件最终 score 与 snapshot：100/20 → Widen20 → Deepen12 = 120/32。
    @Test
    fun `chartarium multi event final score and snapshot`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(100, 20))
        host.dispatch(ChartariumEvent.Widen(20))
        host.dispatch(ChartariumEvent.Deepen(12))
        assertEquals(120, host.state().spine)
        assertEquals(32, host.state().cape)
        assertEquals(0.583333, host.score(), 1e-6)
        assertEquals(5833, host.snapshot()["scorePermille"])
        assertTrue(host.state().wide)
        assertTrue(host.state().deepCape)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(100, 20))
        host.dispatch(ChartariumEvent.Widen(20))
        host.dispatch(ChartariumEvent.Deepen(12))
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // Deepen 上界钳制：护板加到 64 封顶，计 clamped 并判 deepCape。
    @Test
    fun `deepen clamps cape to sixty four`() {
        val host = ChartariumHost()
        host.dispatch(ChartariumEvent.Fit(0, 0))
        host.dispatch(ChartariumEvent.Deepen(80))
        assertEquals(64, host.state().cape)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertTrue(host.state().deepCape)
    }
}
