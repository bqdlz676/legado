package io.legado.app.core.paginate.pager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Pager] 翻页状态机单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：next / prev / jump / 首末迁移的端点标记现算；当前页越界、总页为空、
 * 跳转目标非法三类边界显式分流；回环开关双向覆盖；总页为一极端值与重复调用确定性逐条断言。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class PagerTest {

    private fun next(total: Int, current: Int, wrap: Boolean = false) =
        Pager.next(total, current, wrap, 9_000)

    private fun prev(total: Int, current: Int, wrap: Boolean = false) =
        Pager.prev(total, current, wrap, 9_000)

    private fun jump(total: Int, current: Int, target: Int, wrap: Boolean = false) =
        Pager.jump(total, current, target, wrap, 9_000)

    @Test
    fun `next 正常推进一页`() {
        // 红点：推进步长错，或端点标记沿用旧状态。
        val result = next(total = 5, current = 2)
        assertTrue(result is PagerResult.Moved)
        val moved = result as PagerResult.Moved
        assertEquals(3, moved.page)
        assertFalse(moved.atFirst)
        assertFalse(moved.atLast)
        assertEquals(5, moved.totalPages)
        assertEquals(9_000, moved.atMs)
    }

    @Test
    fun `prev 正常回退一页`() {
        // 红点：回退步长错，或越过首页仍继续减页号。
        val moved = prev(total = 5, current = 2) as PagerResult.Moved
        assertEquals(1, moved.page)
        assertFalse(moved.atFirst)
        assertFalse(moved.atLast)
    }

    @Test
    fun `末页 next 不回环停在末页`() {
        // 红点：末页继续下翻造出越界页号，或端点标记丢失。
        val moved = next(total = 5, current = 4) as PagerResult.Moved
        assertEquals(4, moved.page)
        assertTrue(moved.atLast)
        assertFalse(moved.atFirst)
    }

    @Test
    fun `首页 prev 不回环停在首页`() {
        // 红点：首页继续上翻造出负页号，或端点标记丢失。
        val moved = prev(total = 5, current = 0) as PagerResult.Moved
        assertEquals(0, moved.page)
        assertTrue(moved.atFirst)
        assertFalse(moved.atLast)
    }

    @Test
    fun `回环开启末页 next 绕回首页`() {
        // 红点：回环未生效，或绕回后首端点标记未置位。
        val moved = next(total = 5, current = 4, wrap = true) as PagerResult.Moved
        assertEquals(0, moved.page)
        assertTrue(moved.atFirst)
        assertFalse(moved.atLast)
    }

    @Test
    fun `回环开启首页 prev 绕回末页`() {
        // 红点：回环未生效，或绕回后末端点标记未置位。
        val moved = prev(total = 5, current = 0, wrap = true) as PagerResult.Moved
        assertEquals(4, moved.page)
        assertTrue(moved.atLast)
        assertFalse(moved.atFirst)
    }

    @Test
    fun `jump 合法跳转并现算端点`() {
        // 红点：跳转未落到目标页，或端点标记未随新页号重算。
        val moved = jump(total = 5, current = 2, target = 4) as PagerResult.Moved
        assertEquals(4, moved.page)
        assertTrue(moved.atLast)
        assertFalse(moved.atFirst)
    }

    @Test
    fun `jump 目标越界分流 JumpInvalid`() {
        // 红点：越界跳转被兜底回首页 / 末页，非法目标被静默吸收。
        assertTrue(jump(total = 5, current = 2, target = 5) is PagerResult.JumpInvalid)
        assertTrue(jump(total = 5, current = 2, target = -1) is PagerResult.JumpInvalid)
        assertTrue((jump(total = 5, current = 2, target = 5) as PagerResult.JumpInvalid).reason.isNotBlank())
    }

    @Test
    fun `当前页越界分流 OutOfRange`() {
        // 红点：越界当前页被当作合法态推进，状态机脱离合法区间。
        assertTrue(next(total = 5, current = 5) is PagerResult.OutOfRange)
        assertTrue(prev(total = 5, current = -1) is PagerResult.OutOfRange)
        assertTrue((next(total = 5, current = 5) as PagerResult.OutOfRange).reason.isNotBlank())
    }

    @Test
    fun `总页为空回环开启仍分流 EmptyTotal`() {
        // 红点：空总页下回环造出 0 页，状态机落到不存在的页。
        assertTrue(next(total = 0, current = 0, wrap = true) is PagerResult.EmptyTotal)
        assertTrue(prev(total = -3, current = 0, wrap = true) is PagerResult.EmptyTotal)
        assertTrue((next(total = 0, current = 0, wrap = true) as PagerResult.EmptyTotal).reason.isNotBlank())
    }

    @Test
    fun `极端总页为一停在唯一页`() {
        // 红点：单页书被推进出第二页，或端点标记双失。
        val noWrap = next(total = 1, current = 0, wrap = false) as PagerResult.Moved
        assertEquals(0, noWrap.page)
        assertTrue(noWrap.atFirst)
        assertTrue(noWrap.atLast)
        val wrapped = next(total = 1, current = 0, wrap = true) as PagerResult.Moved
        assertEquals(0, wrapped.page)
        assertTrue(wrapped.atFirst)
        assertTrue(wrapped.atLast)
    }

    @Test
    fun `同输入两次迁移结果逐字一致`() {
        // 红点：状态转移含不确定顺序，两次输出不等。
        val first = next(total = 5, current = 2)
        val second = next(total = 5, current = 2)
        assertEquals(first, second)
    }
}
