package io.legado.app.core.host.readingpinax15

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingpinax15 笺缝乘积状态机纯 JVM 单测。
 *
 * 判据回源 W636 §C：slips [0,36]、gap [0,10]；
 * scoreMilli = round(10000.0 * (slips/36.0) * (gap/10.0))；
 * 越界各自钳制到域内并累加 slipsClampCount / gapClampCount，用钳后值参与乘积；
 * Reset 清零计数与最近值。断言按字段全等比对，改坏即红。
 */
class SlipGapProductHostTest {

    // 空态：scoreMilli 0，pushCount 0，键序固定四项。
    @Test
    fun `rp15 empty state score zero and keys`() {
        val host = SlipGapProductHost()
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(
            listOf("scoreMilli", "pushCount", "lastSlipsClamped", "lastGapClamped"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准首项：两因子都满，乘积 10000。
    @Test
    fun `rp15 baseline full gives ten thousand`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(36, 10))
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["pushCount"])
    }

    // 基准次项：18/36 与 5/10 各半，乘积 2500。
    @Test
    fun `rp15 baseline half gives two thousand five hundred`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(18, 5))
        assertEquals(2500, host.snapshot()["scoreMilli"])
    }

    // 基准三项：9/36 与 3/10，乘积 750。
    @Test
    fun `rp15 baseline third gives seven hundred fifty`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(9, 3))
        assertEquals(750, host.snapshot()["scoreMilli"])
    }

    // 基准四项：slips 为 0，乘积恒 0。
    @Test
    fun `rp15 baseline slips zero gives zero`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(0, 10))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准五项：gap 为 0，乘积恒 0。
    @Test
    fun `rp15 baseline gap zero gives zero`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(36, 0))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列：五项连推，逐次 scoreMilli 命中 10000、2500、750、0、0。
    @Test
    fun `rp15 baseline sequence scores in order`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(36, 10))
        val first = host.snapshot()["scoreMilli"]
        host.dispatch(SlipGapProductEvent.Push(18, 5))
        val second = host.snapshot()["scoreMilli"]
        host.dispatch(SlipGapProductEvent.Push(9, 3))
        val third = host.snapshot()["scoreMilli"]
        host.dispatch(SlipGapProductEvent.Push(0, 10))
        val fourth = host.snapshot()["scoreMilli"]
        host.dispatch(SlipGapProductEvent.Push(36, 0))
        val fifth = host.snapshot()["scoreMilli"]
        assertEquals(listOf(10000, 2500, 750, 0, 0), listOf(first, second, third, fourth, fifth))
        assertEquals(5, host.statsSnapshot()["pushCount"])
    }

    // pushCount 逐次累加：三次 Push 后计数 3。
    @Test
    fun `rp15 push count accumulates`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(9, 3))
        host.dispatch(SlipGapProductEvent.Push(18, 5))
        host.dispatch(SlipGapProductEvent.Push(36, 10))
        assertEquals(3, host.statsSnapshot()["pushCount"])
        assertEquals(3, host.snapshot()["pushCount"])
    }

    // 钳制上界：两字段超上界分别钳到 36、10，各计一次钳制。
    @Test
    fun `rp15 clamp upper bounds both fields`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(200, 200))
        assertEquals(36, host.state().slips)
        assertEquals(10, host.state().gap)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 钳制下界：两字段为负分别钳回 0、0，各计一次钳制。
    @Test
    fun `rp15 clamp lower bounds both fields`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(-1, -1))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().gap)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 钳后值参与乘积：slips 钳到 36、gap 5 域内，乘积 5000。
    @Test
    fun `rp15 clamped value feeds product`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(200, 5))
        assertEquals(36, host.state().slips)
        assertEquals(5, host.state().gap)
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 单字段钳制：slips 超界钳制，gap 域内；只记 slips 一次钳制，乘积 3000。
    @Test
    fun `rp15 one field clamps other in domain`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(200, 3))
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.statsSnapshot()["gapClampCount"])
        assertEquals(3000, host.snapshot()["scoreMilli"])
    }

    // Reset 复原：置高后 Reset，最近值与全部计数清零。
    @Test
    fun `rp15 reset restores empty and clears counts`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(200, 200))
        host.dispatch(SlipGapProductEvent.Reset)
        assertEquals(SlipGapProductModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.statsSnapshot()["gapClampCount"])
    }

    // 空态 Reset：计数仍为 0，不产生 Push。
    @Test
    fun `rp15 reset on empty keeps zero`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Reset)
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.statsSnapshot()["gapClampCount"])
    }

    // 最近钳制标记：上界钳制后两个标记均为真。
    @Test
    fun `rp15 clamped flags true after upper clamp`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(200, 200))
        assertTrue(host.state().slipsClamped)
        assertTrue(host.state().gapClamped)
        assertEquals(1, host.snapshot()["lastSlipsClamped"])
        assertEquals(1, host.snapshot()["lastGapClamped"])
    }

    // 域内 Push：两个钳制标记均为假。
    @Test
    fun `rp15 in domain push flags false`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(18, 5))
        assertFalse(host.state().slipsClamped)
        assertFalse(host.state().gapClamped)
        assertEquals(0, host.snapshot()["lastSlipsClamped"])
        assertEquals(0, host.snapshot()["lastGapClamped"])
    }

    // 取整边界：1/1 比值乘积 27.7778，四舍五入为 28。
    @Test
    fun `rp15 rounding small factors gives twenty eight`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(1, 1))
        assertEquals(28, host.snapshot()["scoreMilli"])
    }

    // 连续两事件终态：18/5 之后接 9/3，终态乘积 750，pushCount 2。
    @Test
    fun `rp15 multi event final state`() {
        val host = SlipGapProductHost()
        host.dispatch(SlipGapProductEvent.Push(18, 5))
        host.dispatch(SlipGapProductEvent.Push(9, 3))
        assertEquals(9, host.state().slips)
        assertEquals(3, host.state().gap)
        assertEquals(750, host.snapshot()["scoreMilli"])
        assertEquals(2, host.statsSnapshot()["pushCount"])
    }
}
