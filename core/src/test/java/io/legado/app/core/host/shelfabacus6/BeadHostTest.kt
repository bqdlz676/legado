package io.legado.app.core.host.shelfabacus6

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfabacus6 算板珠列布局状态机纯 JVM 单测。
 *
 * 判据回源 W610 §A：row [0,9]、cols [0,24]；dense = cols>=18；tall = row>=7；
 * score = 0.3*(row/9.0) + 0.7*(cols/24.0)。断言按字段全等比对，改坏即红。
 */
class BeadHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `empty state score zero and permille zero`() {
        val host = BeadHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：row, cols, dense, tall, scorePermille。
    @Test
    fun `snapshot keys match model field order`() {
        val host = BeadHost()
        assertEquals(
            listOf("row", "cols", "dense", "tall", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Arrange 正常路径：6/12 接受，无钳制，success 1。
    @Test
    fun `arrange normal accepted without clamp`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(6, 12))
        assertEquals(6, host.state().row)
        assertEquals(12, host.state().cols)
        assertEquals(0.55, host.score(), 1e-6)
        assertEquals(5500, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Push 正常路径：珠列只增。
    @Test
    fun `push normal increases cols`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(6, 12))
        host.dispatch(BeadEvent.Push(4))
        assertEquals(16, host.state().cols)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Pull 正常路径：珠列只减。
    @Test
    fun `pull normal decreases cols`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(6, 12))
        host.dispatch(BeadEvent.Pull(4))
        assertEquals(8, host.state().cols)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Arrange 负 row 或负 cols，两条均被挡回。
    @Test
    fun `reject arrange negative row and cols`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(-1, 10))
        host.dispatch(BeadEvent.Arrange(6, -1))
        assertEquals(0, host.state().row)
        assertEquals(0, host.state().cols)
        assertEquals(2, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Push 负增量。
    @Test
    fun `reject negative push delta`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Push(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 拒绝：Pull 负减量。
    @Test
    fun `reject negative pull delta`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Pull(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().dense)
    }

    // 钳制上界：12 + 20 钳到 24，dense 置真，clamped 1，score 0.9 / 9000。
    @Test
    fun `clamp upper cols on push and set dense`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(6, 12))
        host.dispatch(BeadEvent.Push(20))
        assertEquals(24, host.state().cols)
        assertTrue(host.state().dense)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["denseCount"])
        assertEquals(0.9, host.score(), 1e-6)
        assertEquals(9000, host.snapshot()["scorePermille"])
    }

    // 钳制下界：5 - 10 钳到 0。
    @Test
    fun `clamp lower cols on pull`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(6, 5))
        host.dispatch(BeadEvent.Pull(10))
        assertEquals(0, host.state().cols)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(2000, host.snapshot()["scorePermille"])
    }

    // 幂等：Push(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `idempotent push zero delta`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Push(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Arrange 与当前规格完全相等。
    @Test
    fun `idempotent arrange equal current`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(6, 12))
        host.dispatch(BeadEvent.Arrange(6, 12))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：9/24 同时置 tall 与 dense，两计数各 +1。
    @Test
    fun `flag set dense and tall together`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(9, 24))
        assertTrue(host.state().dense)
        assertTrue(host.state().tall)
        assertEquals(1, host.statsSnapshot()["denseCount"])
        assertEquals(1, host.statsSnapshot()["tallCount"])
    }

    // flag 回落：低 row 低 cols 后两 flag 归 false。
    @Test
    fun `flag fallback both false`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(9, 24))
        host.dispatch(BeadEvent.Arrange(3, 5))
        assertFalse(host.state().dense)
        assertFalse(host.state().tall)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `invariant event total equals breakdown`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(6, 12))
        host.dispatch(BeadEvent.Push(2))
        host.dispatch(BeadEvent.Pull(-5))
        host.dispatch(BeadEvent.Push(0))
        host.dispatch(BeadEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零。
    @Test
    fun `reset restores empty and clears flags`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(9, 24))
        host.dispatch(BeadEvent.Reset)
        assertEquals(BeadModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["dense"])
        assertEquals(0, host.snapshot()["tall"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `reset on empty is idempotent`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件最终 score 与 snapshot：4/10 → Push6 → Pull3 = 4/13。
    @Test
    fun `multi event final score and snapshot`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(4, 10))
        host.dispatch(BeadEvent.Push(6))
        host.dispatch(BeadEvent.Pull(3))
        assertEquals(4, host.state().row)
        assertEquals(13, host.state().cols)
        assertEquals(0.5125, host.score(), 1e-6)
        assertEquals(5125, host.snapshot()["scorePermille"])
        assertFalse(host.state().dense)
        assertFalse(host.state().tall)
    }

    // 主路径：Push 只改珠列，高行标记沿用上一次 row 判定保留。
    @Test
    fun `push keeps previous tall flag`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(9, 12))
        host.dispatch(BeadEvent.Push(3))
        assertTrue(host.state().tall)
        assertEquals(9, host.state().row)
    }

    // 边界：row 9 与 cols 24 等于上界均不钳制，clamped 计数为零。
    @Test
    fun `upper bounds equal clamp neither`() {
        val host = BeadHost()
        host.dispatch(BeadEvent.Arrange(9, 24))
        assertEquals(0, host.statsSnapshot()["clampedCount"])
        assertEquals(9, host.state().row)
        assertEquals(24, host.state().cols)
    }
}
