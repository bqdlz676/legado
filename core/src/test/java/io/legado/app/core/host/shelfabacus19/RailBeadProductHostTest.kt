package io.legado.app.core.host.shelfabacus19

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfabacus19 算珠乘积状态机纯 JVM 单测。
 *
 * 判据回源 W636 §A：rail [0,16]、bead [0,24]；
 * scoreMilli = round(10000.0 * (rail/16.0) * (bead/24.0))；
 * 越界各自钳制到域内并累加 railClampCount / beadClampCount，用钳后值参与乘积；
 * Reset 清零计数与最近值。断言按字段全等比对，改坏即红。
 */
class RailBeadProductHostTest {

    // 空态：scoreMilli 0，pushCount 0，键序固定四项。
    @Test
    fun `ra19 empty state score zero and keys`() {
        val host = RailBeadProductHost()
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(
            listOf("scoreMilli", "pushCount", "lastRailClamped", "lastBeadClamped"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准首项：两因子都满，乘积 10000。
    @Test
    fun `ra19 baseline full gives ten thousand`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(16, 24))
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["pushCount"])
    }

    // 基准次项：8/16 与 12/24 各半，乘积 2500。
    @Test
    fun `ra19 baseline half gives two thousand five hundred`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(8, 12))
        assertEquals(2500, host.snapshot()["scoreMilli"])
    }

    // 基准三项：4/16 与 6/24 各四分之一，乘积 625。
    @Test
    fun `ra19 baseline third gives six hundred twenty five`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(4, 6))
        assertEquals(625, host.snapshot()["scoreMilli"])
    }

    // 基准四项：rail 为 0，乘积恒 0。
    @Test
    fun `ra19 baseline rail zero gives zero`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(0, 24))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准五项：bead 为 0，乘积恒 0。
    @Test
    fun `ra19 baseline bead zero gives zero`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(16, 0))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列：五项连推，逐次 scoreMilli 命中 10000、2500、625、0、0。
    @Test
    fun `ra19 baseline sequence scores in order`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(16, 24))
        val first = host.snapshot()["scoreMilli"]
        host.dispatch(RailBeadProductEvent.Push(8, 12))
        val second = host.snapshot()["scoreMilli"]
        host.dispatch(RailBeadProductEvent.Push(4, 6))
        val third = host.snapshot()["scoreMilli"]
        host.dispatch(RailBeadProductEvent.Push(0, 24))
        val fourth = host.snapshot()["scoreMilli"]
        host.dispatch(RailBeadProductEvent.Push(16, 0))
        val fifth = host.snapshot()["scoreMilli"]
        assertEquals(listOf(10000, 2500, 625, 0, 0), listOf(first, second, third, fourth, fifth))
        assertEquals(5, host.statsSnapshot()["pushCount"])
    }

    // pushCount 逐次累加：三次 Push 后计数 3。
    @Test
    fun `ra19 push count accumulates`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(4, 6))
        host.dispatch(RailBeadProductEvent.Push(8, 12))
        host.dispatch(RailBeadProductEvent.Push(16, 24))
        assertEquals(3, host.statsSnapshot()["pushCount"])
        assertEquals(3, host.snapshot()["pushCount"])
    }

    // 钳制上界：两字段超上界分别钳到 16、24，各计一次钳制。
    @Test
    fun `ra19 clamp upper bounds both fields`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(200, 200))
        assertEquals(16, host.state().rail)
        assertEquals(24, host.state().bead)
        assertEquals(1, host.statsSnapshot()["railClampCount"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 钳制下界：两字段为负分别钳回 0、0，各计一次钳制。
    @Test
    fun `ra19 clamp lower bounds both fields`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(-5, -3))
        assertEquals(0, host.state().rail)
        assertEquals(0, host.state().bead)
        assertEquals(1, host.statsSnapshot()["railClampCount"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 钳后值参与乘积：rail 钳到 16、bead 12 域内，乘积 5000。
    @Test
    fun `ra19 clamped value feeds product`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(200, 12))
        assertEquals(16, host.state().rail)
        assertEquals(12, host.state().bead)
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 单字段钳制：rail 超界钳制，bead 域内；只记 rail 一次钳制，乘积 2500。
    @Test
    fun `ra19 one field clamps other in domain`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(200, 6))
        assertEquals(1, host.statsSnapshot()["railClampCount"])
        assertEquals(0, host.statsSnapshot()["beadClampCount"])
        assertEquals(2500, host.snapshot()["scoreMilli"])
    }

    // Reset 复原：置高后 Reset，最近值与全部计数清零。
    @Test
    fun `ra19 reset restores empty and clears counts`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(200, 200))
        host.dispatch(RailBeadProductEvent.Reset)
        assertEquals(RailBeadProductModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["railClampCount"])
        assertEquals(0, host.statsSnapshot()["beadClampCount"])
    }

    // 空态 Reset：计数仍为 0，不产生 Push。
    @Test
    fun `ra19 reset on empty keeps zero`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Reset)
        assertEquals(0, host.statsSnapshot()["pushCount"])
        assertEquals(0, host.statsSnapshot()["railClampCount"])
        assertEquals(0, host.statsSnapshot()["beadClampCount"])
    }

    // 最近钳制标记：上界钳制后两个标记均为真。
    @Test
    fun `ra19 clamped flags true after upper clamp`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(200, 200))
        assertTrue(host.state().railClamped)
        assertTrue(host.state().beadClamped)
        assertEquals(1, host.snapshot()["lastRailClamped"])
        assertEquals(1, host.snapshot()["lastBeadClamped"])
    }

    // 域内 Push：两个钳制标记均为假。
    @Test
    fun `ra19 in domain push flags false`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(8, 12))
        assertFalse(host.state().railClamped)
        assertFalse(host.state().beadClamped)
        assertEquals(0, host.snapshot()["lastRailClamped"])
        assertEquals(0, host.snapshot()["lastBeadClamped"])
    }

    // 取整边界：1/1 比值乘积 26.0417，四舍五入为 26。
    @Test
    fun `ra19 rounding small factors gives twenty six`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(1, 1))
        assertEquals(26, host.snapshot()["scoreMilli"])
    }

    // 连续两事件终态：8/12 之后接 4/6，终态乘积 625，pushCount 2。
    @Test
    fun `ra19 multi event final state`() {
        val host = RailBeadProductHost()
        host.dispatch(RailBeadProductEvent.Push(8, 12))
        host.dispatch(RailBeadProductEvent.Push(4, 6))
        assertEquals(4, host.state().rail)
        assertEquals(6, host.state().bead)
        assertEquals(625, host.snapshot()["scoreMilli"])
        assertEquals(2, host.statsSnapshot()["pushCount"])
    }
}
