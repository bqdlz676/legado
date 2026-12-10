package io.legado.app.core.host.readingatrium4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingatrium4 中庭开间状态机纯 JVM 单测。
 *
 * 判据回源 W611 §C：bays [0,16]、voidSpan [0,8]；grand = bays >= 12（latch 不回落）；
 * airy = voidSpan >= 6（可回落）；score = 0.5*(bays/16.0) + 0.5*(voidSpan/8.0)；
 * Frame 任一字段 <0 拒绝；Add/Breathe 的 delta 可为负，不拒绝只钳制。
 * 断言按字段全等比对，改坏即红。
 */
class AtriumHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `atrium empty state score zero and permille zero`() {
        val host = AtriumHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：bays, voidSpan, grand, airy, scorePermille。
    @Test
    fun `atrium snapshot keys match model field order`() {
        val host = AtriumHost()
        assertEquals(
            listOf("bays", "voidSpan", "grand", "airy", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Frame 正常路径：12/6 置 grand 与 airy，grandCount 记 latch 置真一次。
    @Test
    fun `atrium frame normal sets grand and airy`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(12, 6))
        assertTrue(host.state().grand)
        assertTrue(host.state().airy)
        assertEquals(0.75, host.score(), 1e-6)
        assertEquals(7500, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["grandCount"])
        assertEquals(1, host.statsSnapshot()["airyCount"])
    }

    // Add 正常路径：开间跨数加成。
    @Test
    fun `atrium add normal increases bays`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(6, 3))
        host.dispatch(AtriumEvent.Add(4))
        assertEquals(10, host.state().bays)
    }

    // Breathe 正常路径：净跨加成。
    @Test
    fun `atrium breathe normal increases void span`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(6, 3))
        host.dispatch(AtriumEvent.Breathe(2))
        assertEquals(5, host.state().voidSpan)
    }

    // 拒绝：Frame 负 bays。
    @Test
    fun `atrium reject frame negative bays`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(-1, 3))
        assertEquals(0, host.state().bays)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Frame 负 voidSpan。
    @Test
    fun `atrium reject frame negative void span`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(3, -2))
        assertEquals(0, host.state().voidSpan)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().airy)
    }

    // 钳制上界：Add(20)，bays 钳 16，clamped 1。
    @Test
    fun `atrium clamp upper bays add`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Add(20))
        assertEquals(16, host.state().bays)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：Breathe(12)，voidSpan 钳 8，airy 置真。
    @Test
    fun `atrium clamp upper void breathe`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Breathe(12))
        assertEquals(8, host.state().voidSpan)
        assertTrue(host.state().airy)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负增量把两项都拖到 0，clamped 2。
    @Test
    fun `atrium clamp lower by negative deltas`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(4, 2))
        host.dispatch(AtriumEvent.Add(-10))
        host.dispatch(AtriumEvent.Breathe(-10))
        assertEquals(0, host.state().bays)
        assertEquals(0, host.state().voidSpan)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Add(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `atrium idempotent add zero`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Add(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Frame 与当前规格完全相等。
    @Test
    fun `atrium idempotent frame equal`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(12, 6))
        host.dispatch(AtriumEvent.Frame(12, 6))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // latch 专项：grand 置真后，低 bays 事件不使其回落。
    @Test
    fun `atrium latch grand does not fall back`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(12, 6))
        host.dispatch(AtriumEvent.Frame(4, 2))
        assertTrue(host.state().grand)
        assertEquals(0.25, host.score(), 1e-6)
        assertEquals(2500, host.snapshot()["scorePermille"])
    }

    // airy 不 latch：净跨回落后 airy 归 false。
    @Test
    fun `atrium airy falls back`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(12, 6))
        host.dispatch(AtriumEvent.Frame(4, 2))
        assertFalse(host.state().airy)
    }

    // grandCount 只在 latch 翻沿计一次；重复保持真不累加，airyCount 按事件回读计。
    @Test
    fun `atrium grand count only latch set once`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(12, 6))
        host.dispatch(AtriumEvent.Frame(14, 6))
        assertEquals(1, host.statsSnapshot()["grandCount"])
        assertEquals(2, host.statsSnapshot()["airyCount"])
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `atrium invariant event total equals breakdown`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(12, 6))
        host.dispatch(AtriumEvent.Add(4))
        host.dispatch(AtriumEvent.Breathe(-10))
        host.dispatch(AtriumEvent.Add(0))
        host.dispatch(AtriumEvent.Frame(-1, 2))
        host.dispatch(AtriumEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 清零 latch：置真后 Reset 两 flag 归 false；空态再 Reset 算幂等。
    @Test
    fun `atrium reset restores empty and clears latch`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(12, 6))
        host.dispatch(AtriumEvent.Reset)
        assertFalse(host.state().grand)
        assertFalse(host.state().airy)
        host.dispatch(AtriumEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 连续多事件终态：8/4 → Add4 → Breathe2 = 12/6，score 0.75 / 7500。
    @Test
    fun `atrium multi event final score and snapshot`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(8, 4))
        host.dispatch(AtriumEvent.Add(4))
        host.dispatch(AtriumEvent.Breathe(2))
        assertEquals(12, host.state().bays)
        assertEquals(6, host.state().voidSpan)
        assertTrue(host.state().grand)
        assertTrue(host.state().airy)
        assertEquals(0.75, host.score(), 1e-6)
        assertEquals(7500, host.snapshot()["scorePermille"])
    }

    // Add 只改跨数保留 airy；Breathe 只改净跨，grand latch 保持不回落。
    @Test
    fun `add keeps airy and breathe keeps grand latch`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(6, 6))
        host.dispatch(AtriumEvent.Add(10))
        assertTrue(host.state().airy)
        assertTrue(host.state().grand)
        host.dispatch(AtriumEvent.Breathe(-5))
        assertFalse(host.state().airy)
        assertTrue(host.state().grand)
        assertEquals(1, host.state().voidSpan)
    }

    // 部分值分值复核：4/2 的 score 0.25，permille 2500。
    @Test
    fun `score partial permille concrete`() {
        val host = AtriumHost()
        host.dispatch(AtriumEvent.Frame(4, 2))
        assertEquals(0.25, host.score(), 1e-6)
        assertEquals(2500, host.snapshot()["scorePermille"])
    }
}
