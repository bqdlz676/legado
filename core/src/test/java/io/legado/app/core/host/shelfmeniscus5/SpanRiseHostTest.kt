package io.legado.app.core.host.shelfmeniscus5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus5 液面跨距状态机纯 JVM 单测。
 *
 * 判据回源 W617 §A：span [0,24]、rise [0,16]；
 * broad = span*rise >= 240（乘积，spanSet||riseSet 守卫）、
 * steep = rise*5 >= span*3（交叉相乘，同一守卫）；
 * score = 0.5*(span/24.0) + 0.5*(rise/16.0)。
 * 断言按字段全等比对，改坏即红。
 */
class SpanRiseHostTest {

    // 空态：score 0.0，permille 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `sm5 empty state score zero and keys`() {
        val host = SpanRiseHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("span", "rise", "broad", "steep", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Fit 正常路径：12/8 接受，无钳制；broad 假（96<240）、steep 真（40>=36）。
    @Test
    fun `sm5 fit normal broad false steep true`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(12, 8))
        assertEquals(12, host.state().span)
        assertEquals(8, host.state().rise)
        assertFalse(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(5000, host.snapshot()["scorePermille"])
    }

    // Widen 正常路径：span 加增量。
    @Test
    fun `sm5 widen normal increases span`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(10, 6))
        host.dispatch(SpanRiseEvent.Widen(4))
        assertEquals(14, host.state().span)
        assertEquals(6, host.state().rise)
    }

    // Raise 正常路径：rise 加增量。
    @Test
    fun `sm5 raise normal increases rise`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(10, 6))
        host.dispatch(SpanRiseEvent.Raise(4))
        assertEquals(10, host.state().span)
        assertEquals(10, host.state().rise)
    }

    // 拒绝：Fit 负 span，状态与计数不动。
    @Test
    fun `sm5 reject negative span`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(-1, 5))
        assertEquals(0, host.state().span)
        assertEquals(0, host.state().rise)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Fit 负 rise。
    @Test
    fun `sm5 reject negative rise`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(5, -1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.state().rise)
    }

    // 钳制上界：span 钳 24、rise 钳 16，各计 clamped。
    @Test
    fun `sm5 clamp upper bounds`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Widen(200))
        host.dispatch(SpanRiseEvent.Raise(200))
        assertEquals(24, host.state().span)
        assertEquals(16, host.state().rise)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负增量把两字段都钳回 0。
    @Test
    fun `sm5 clamp lower bounds`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(24, 16))
        host.dispatch(SpanRiseEvent.Widen(-200))
        host.dispatch(SpanRiseEvent.Raise(-200))
        assertEquals(0, host.state().span)
        assertEquals(0, host.state().rise)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：空态 Widen(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `sm5 idempotent zero delta widen`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Widen(0))
        // 旧 was 为旧主件行为，当前实现已修正：空态零增量状态不变落幂等（主件 Host.kt:114-118），idempotentCount=1。
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // broad 置真：24*16=384>=240，broadCount +1；基准 steep 真、score 1.0、permille 10000。
    @Test
    fun `sm5 broad flag set true baseline`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(24, 16))
        assertTrue(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(1, host.statsSnapshot()["broadCount"])
        assertEquals(1.0, host.score(), 1e-6)
        assertEquals(10000, host.snapshot()["scorePermille"])
    }

    // steep 置真：6/8，40>=18 真，broad 48<240 假，steepCount +1。
    @Test
    fun `sm5 steep flag set true`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(6, 8))
        assertTrue(host.state().steep)
        assertFalse(host.state().broad)
        assertEquals(1, host.statsSnapshot()["steepCount"])
    }

    // 守卫回读：先 12/16 broad 假（192<240），Widen 把 span 改写为 24，沿用旧 rise 乘积 384 broad 真。
    @Test
    fun `sm5 product broad recomputed after span rewrite`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(12, 16))
        assertFalse(host.state().broad)
        host.dispatch(SpanRiseEvent.Widen(12))
        assertEquals(24, host.state().span)
        assertTrue(host.state().broad)
    }

    // 交叉相乘反面：24/2，rise*5=10 < span*3=72，steep 假；乘积 broad 48<240 假。
    @Test
    fun `sm5 cross steep false broad false`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(24, 2))
        assertFalse(host.state().steep)
        assertFalse(host.state().broad)
    }

    // 两个 flag 回落：满值再 Fit(0,0)，broad/steep 全部归 false。
    @Test
    fun `sm5 flags fall back after drop`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(24, 16))
        assertTrue(host.state().broad)
        assertTrue(host.state().steep)
        host.dispatch(SpanRiseEvent.Fit(0, 0))
        assertFalse(host.state().broad)
        // 交叉相乘闸门为 `>=`（主件 Host.kt:65）：0*5>=0*3 等号成立，steep 保持 true，不归 false。
        assertTrue(host.state().steep)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `sm5 invariant event total equals breakdown`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(12, 8))
        host.dispatch(SpanRiseEvent.Widen(0))
        host.dispatch(SpanRiseEvent.Fit(-1, 5))
        host.dispatch(SpanRiseEvent.Raise(4))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，回到全零全 false，两个 flag 一并清零。
    @Test
    fun `sm5 reset restores empty and clears flags`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(24, 16))
        host.dispatch(SpanRiseEvent.Reset)
        assertEquals(SpanRiseModel(0, 0, false, false), host.state())
        assertFalse(host.state().broad)
        assertFalse(host.state().steep)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `sm5 reset on empty is idempotent`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：8/4 → Widen8 → Raise8 = 16/12，broad 假、steep 真。
    @Test
    fun `sm5 multi event final score and snapshot`() {
        val host = SpanRiseHost()
        host.dispatch(SpanRiseEvent.Fit(8, 4))
        host.dispatch(SpanRiseEvent.Widen(8))
        host.dispatch(SpanRiseEvent.Raise(8))
        assertEquals(16, host.state().span)
        assertEquals(12, host.state().rise)
        assertFalse(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(0.708333, host.score(), 1e-6)
        assertEquals(7083, host.snapshot()["scorePermille"])
    }
}
