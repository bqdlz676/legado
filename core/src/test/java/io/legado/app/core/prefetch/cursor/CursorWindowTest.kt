package io.legado.app.core.prefetch.cursor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorWindowTest {

    @Test
    fun `window returns ascending deduplicated in-range indices`() {
        val window = CursorWindow.of(current = 3, total = 10, ahead = 2, behind = 2)
        // 期望 1,2,4,5：当前章两侧各铺两章，升序排列
        assertEquals(listOf(1, 2, 4, 5), window)
        // 升序校验：输出必须等于自身排序结果
        assertTrue(window == window.sorted())
        // 去重校验：元素数等于去重后元素数
        assertEquals(window.size, window.distinct().size)
    }

    @Test
    fun `window clamps out of bounds to valid range`() {
        // current 0、behind 3 产生负下标；ahead 3 产生上界附近下标
        val window = CursorWindow.of(current = 0, total = 5, ahead = 3, behind = 3)
        assertTrue(window.all { it in 0 until 5 })
        assertEquals(listOf(1, 2, 3), window)
        // 尾部场景：current 4、total 5、ahead 3 会越过上界
        val tail = CursorWindow.of(current = 4, total = 5, ahead = 3, behind = 2)
        assertTrue(tail.all { it in 0 until 5 })
        assertEquals(listOf(2, 3), tail)
    }

    @Test
    fun `zero or negative total returns empty`() {
        assertTrue(CursorWindow.of(current = 0, total = 0, ahead = 3, behind = 3).isEmpty())
        assertTrue(CursorWindow.of(current = 2, total = -1, ahead = 3, behind = 3).isEmpty())
    }

    @Test
    fun `guard removes out of range and dedup keeps order`() {
        val cleaned = CursorGuard.clampRange(listOf(-1, 3, 3, 7, 2), total = 5)
        assertEquals(listOf(3, 2), cleaned)
        assertTrue(cleaned.all { it in 0 until 5 })
    }

    @Test
    fun `direction resolver returns three tiers`() {
        // 全正向 → FORWARD
        assertEquals(Direction.FORWARD, DirectionResolver.of(listOf(1, 2, 1)))
        // 全反向 → BACKWARD
        assertEquals(Direction.BACKWARD, DirectionResolver.of(listOf(-1, -2, -1)))
        // 正负混合 → BOTH
        assertEquals(Direction.BOTH, DirectionResolver.of(listOf(1, -1, 2)))
        // 最近 3 次决定方向，更早历史不影响判定
        assertEquals(Direction.FORWARD, DirectionResolver.of(listOf(-5, -4, 1, 2, 1)))
        // 空样本归 BOTH
        assertEquals(Direction.BOTH, DirectionResolver.of(emptyList()))
        // 含零位移归 BOTH
        assertEquals(Direction.BOTH, DirectionResolver.of(listOf(1, 0, 2)))
    }
}
