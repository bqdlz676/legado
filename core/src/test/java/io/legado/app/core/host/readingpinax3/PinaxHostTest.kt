package io.legado.app.core.host.readingpinax3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingpinax3 木牍栏距状态机纯 JVM 单测。
 *
 * 判据回源 W610 §C：rows [0,40]、gutter [0,12]；crowded 为 latch 只升不降；
 * loose 可回落；score = 0.6*(rows/40.0) + 0.4*(gutter/12.0)。断言按字段全等比对，改坏即红。
 */
class PinaxHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `empty state score zero and permille zero`() {
        val host = PinaxHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：rows, gutter, crowded, loose, scorePermille。
    @Test
    fun `snapshot keys match model field order`() {
        val host = PinaxHost()
        assertEquals(
            listOf("rows", "gutter", "crowded", "loose", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Rule 正常路径：30/6 接受，crowded 置真，score 0.65 / 6500。
    @Test
    fun `rule normal accepted without clamp`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(30, 6))
        assertEquals(30, host.state().rows)
        assertEquals(6, host.state().gutter)
        assertTrue(host.state().crowded)
        assertFalse(host.state().loose)
        assertEquals(0.65, host.score(), 1e-6)
        assertEquals(6500, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["crowdedCount"])
    }

    // Add 正常路径：栏数增加。
    @Test
    fun `add normal increases rows`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(10, 4))
        host.dispatch(PinaxEvent.Add(5))
        assertEquals(15, host.state().rows)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Spread 正常路径：栏距增加。
    @Test
    fun `spread normal increases gutter`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(10, 4))
        host.dispatch(PinaxEvent.Spread(2))
        assertEquals(6, host.state().gutter)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Rule 负栏数。
    @Test
    fun `reject rule negative rows`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(-1, 6))
        assertEquals(0, host.state().rows)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Rule 负栏距。
    @Test
    fun `reject rule negative gutter`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(10, -1))
        assertEquals(0, host.state().gutter)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // Add 负增量允许：50 减到 0 钳下界，crowded latch 保持 true。
    @Test
    fun `add negative clamps lower rows and keeps latch`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(30, 6))
        host.dispatch(PinaxEvent.Add(-50))
        assertEquals(0, host.state().rows)
        assertTrue(host.state().crowded)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // Spread 负增量允许：栏距减到 0 钳下界。
    @Test
    fun `spread negative clamps lower gutter`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(5, 6))
        host.dispatch(PinaxEvent.Spread(-10))
        assertEquals(0, host.state().gutter)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：栏数加到 40。
    @Test
    fun `clamp upper rows`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(5, 6))
        host.dispatch(PinaxEvent.Add(100))
        assertEquals(40, host.state().rows)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：栏距加到 12。
    @Test
    fun `clamp upper gutter`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(5, 6))
        host.dispatch(PinaxEvent.Spread(100))
        assertEquals(12, host.state().gutter)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Add(0) 与重复 Rule 均不改状态，success 不加。
    @Test
    fun `idempotent equal rule and zero add`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(30, 6))
        host.dispatch(PinaxEvent.Add(0))
        host.dispatch(PinaxEvent.Rule(30, 6))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(2, host.statsSnapshot()["idempotentCount"])
    }

    // latch 专项：crowded 置真后，低栏数 Rule 不回落。
    @Test
    fun `crowded latch holds after lower rows`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(30, 6))
        host.dispatch(PinaxEvent.Rule(10, 2))
        assertTrue(host.state().crowded)
        assertFalse(host.state().loose)
        assertEquals(0.216667, host.score(), 1e-6)
        assertEquals(2167, host.snapshot()["scorePermille"])
    }

    // loose 回落：大栏距置真后，小栏距 Rule 归 false。
    @Test
    fun `loose fallback after gutter drops`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(5, 10))
        assertTrue(host.state().loose)
        host.dispatch(PinaxEvent.Rule(5, 2))
        assertFalse(host.state().loose)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `invariant event total equals breakdown`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(30, 6))
        host.dispatch(PinaxEvent.Add(5))
        host.dispatch(PinaxEvent.Spread(-99))
        host.dispatch(PinaxEvent.Add(0))
        host.dispatch(PinaxEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，crowded latch 随 Reset 一并清零。
    @Test
    fun `reset restores empty and clears latch`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(30, 6))
        host.dispatch(PinaxEvent.Reset)
        assertEquals(PinaxModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["crowded"])
        assertEquals(0, host.snapshot()["loose"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `reset on empty is idempotent`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件最终 score 与 snapshot：30/6 → Add5 → Spread3 = 35/9，loose 置真。
    @Test
    fun `multi event final score and snapshot`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(30, 6))
        host.dispatch(PinaxEvent.Add(5))
        host.dispatch(PinaxEvent.Spread(3))
        assertEquals(35, host.state().rows)
        assertEquals(9, host.state().gutter)
        assertTrue(host.state().crowded)
        assertTrue(host.state().loose)
        assertEquals(0.825, host.score(), 1e-6)
        assertEquals(8250, host.snapshot()["scorePermille"])
    }

    // 主路径：Rule 设定 + Add 增量两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(10, 4))
        host.dispatch(PinaxEvent.Add(5))
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 边界：Rule 下限 0/0 落基线，score 0、permille 0，crowded / loose 均不置真。
    @Test
    fun `rule zero zero stays at baseline`() {
        val host = PinaxHost()
        host.dispatch(PinaxEvent.Rule(0, 0))
        assertEquals(0, host.state().rows)
        assertEquals(0, host.state().gutter)
        assertFalse(host.state().crowded)
        assertFalse(host.state().loose)
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
    }
}
