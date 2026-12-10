package io.legado.app.core.host.inkchromeoxide15

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkchromeoxide15 铬面乘积状态机纯 JVM 单测。
 *
 * 判据回源 W636 §B：chrome [0,10]、body [0,5]；
 * scoreMilli = round(10000.0 * (chrome/10.0) * (body/5.0))；
 * 越界各自钳制到域内并累加 chromeClampCount / bodyClampCount，用钳后值参与乘积；
 * Reset 清零计数与最近值。断言按字段全等比对，改坏即红。
 */
class ChromeBodyProductHostTest {

    // 空态：scoreMilli 0，pushCount 0，键序固定四项。
    @Test
    fun `ic15 empty state score zero and keys`() {
        val host = ChromeBodyProductHost()
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(
            listOf("scoreMilli", "pushCount", "lastChromeClamped", "lastBodyClamped"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准首项：两因子都满，乘积 10000。
    @Test
    fun `ic15 baseline full gives ten thousand`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(10, 5))
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["pushCount"])
    }

    // 基准次项：5/10 与 3/5，乘积 3000。
    @Test
    fun `ic15 baseline second gives three thousand`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(5, 3))
        assertEquals(3000, host.snapshot()["scoreMilli"])
    }

    // 基准三项：2/10 与 1/5，乘积 400。
    @Test
    fun `ic15 baseline third gives four hundred`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(2, 1))
        assertEquals(400, host.snapshot()["scoreMilli"])
    }

    // 基准四项：chrome 为 0，乘积恒 0。
    @Test
    fun `ic15 baseline chrome zero gives zero`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(0, 5))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准五项：body 为 0，乘积恒 0。
    @Test
    fun `ic15 baseline body zero gives zero`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(10, 0))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列：五项连推，逐次 scoreMilli 命中 10000、3000、400、0、0。
    @Test
    fun `ic15 baseline sequence scores in order`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(10, 5))
        val first = host.snapshot()["scoreMilli"]
        host.dispatch(ChromeBodyProductEvent.Push(5, 3))
        val second = host.snapshot()["scoreMilli"]
        host.dispatch(ChromeBodyProductEvent.Push(2, 1))
        val third = host.snapshot()["scoreMilli"]
        host.dispatch(ChromeBodyProductEvent.Push(0, 5))
        val fourth = host.snapshot()["scoreMilli"]
        host.dispatch(ChromeBodyProductEvent.Push(10, 0))
        val fifth = host.snapshot()["scoreMilli"]
        assertEquals(listOf(10000, 3000, 400, 0, 0), listOf(first, second, third, fourth, fifth))
        assertEquals(5, host.statsSnapshot()["pushCount"])
    }

    // pushCount 逐次累加：三次 Push 后计数 3。
    @Test
    fun `ic15 push count accumulates`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(2, 1))
        host.dispatch(ChromeBodyProductEvent.Push(5, 3))
        host.dispatch(ChromeBodyProductEvent.Push(10, 5))
        assertEquals(3, host.statsSnapshot()["pushCount"])
        assertEquals(3, host.snapshot()["pushCount"])
    }

    // 钳制上界：两字段超上界分别钳到 10、5，各计一次钳制。
    @Test
    fun `ic15 clamp upper bounds both fields`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(200, 200))
        assertEquals(10, host.state().chrome)
        assertEquals(5, host.state().body)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["bodyClampCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 钳制下界：两字段为负分别钳回 0、0，各计一次钳制。
    @Test
    fun `ic15 clamp lower bounds both fields`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(-1, -1))
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.state().body)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["bodyClampCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 钳后值参与乘积：chrome 钳到 10、body 3 域内，乘积 6000。
    @Test
    fun `ic15 clamped value feeds product`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(200, 3))
        assertEquals(10, host.state().chrome)
        assertEquals(3, host.state().body)
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 单字段钳制：chrome 超界钳制，body 域内；只记 chrome 一次钳制，乘积 4000。
    @Test
    fun `ic15 one field clamps other in domain`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(200, 2))
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(0, host.statsSnapshot()["bodyClampCount"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
    }

    // Reset 复原：置高后 Reset，最近值与全部计数清零。
    @Test
    fun `ic15 reset restores empty and clears counts`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(200, 200))
        host.dispatch(ChromeBodyProductEvent.Reset)
        assertEquals(ChromeBodyProductModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["chromeClampCount"])
        assertEquals(0, host.statsSnapshot()["bodyClampCount"])
    }

    // 空态 Reset：计数仍为 0，不产生 Push。
    @Test
    fun `ic15 reset on empty keeps zero`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Reset)
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["chromeClampCount"])
        assertEquals(0, host.statsSnapshot()["bodyClampCount"])
    }

    // 最近钳制标记：上界钳制后两个标记均为真。
    @Test
    fun `ic15 clamped flags true after upper clamp`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(200, 200))
        assertTrue(host.state().chromeClamped)
        assertTrue(host.state().bodyClamped)
        assertEquals(1, host.snapshot()["lastChromeClamped"])
        assertEquals(1, host.snapshot()["lastBodyClamped"])
    }

    // 域内 Push：两个钳制标记均为假。
    @Test
    fun `ic15 in domain push flags false`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(5, 3))
        assertFalse(host.state().chromeClamped)
        assertFalse(host.state().bodyClamped)
        assertEquals(0, host.snapshot()["lastChromeClamped"])
        assertEquals(0, host.snapshot()["lastBodyClamped"])
    }

    // 取整边界：1/1 比值乘积恰为 200，四舍五入为 200。
    @Test
    fun `ic15 rounding small factors gives two hundred`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(1, 1))
        assertEquals(200, host.snapshot()["scoreMilli"])
    }

    // 连续两事件终态：5/3 之后接 2/1，终态乘积 400，pushCount 2。
    @Test
    fun `ic15 multi event final state`() {
        val host = ChromeBodyProductHost()
        host.dispatch(ChromeBodyProductEvent.Push(5, 3))
        host.dispatch(ChromeBodyProductEvent.Push(2, 1))
        assertEquals(2, host.state().chrome)
        assertEquals(1, host.state().body)
        assertEquals(400, host.snapshot()["scoreMilli"])
        assertEquals(2, host.statsSnapshot()["pushCount"])
    }
}
