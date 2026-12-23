package io.legado.app.core.chapcache.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [WindowAnchor] / [WindowSpan] / [WindowPlanner] 纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：正常前后展开、卷首卷末收缩、零窗口、首轮与未超限跳变不钳制、
 * 超限跳变收窄窗、maxJump=0 换章必钳制、各类非法锚点与负阈值走拒绝分支。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class WindowTest {

    /** 造锚点：当前章 / 总章数 / 前侧 / 后侧。 */
    private fun anchor(current: Int, total: Int = 20, before: Int = 2, after: Int = 2) =
        WindowAnchor(currentChapter = current, totalChapters = total, beforeCount = before, afterCount = after)

    /** 跑一轮规划；非 Planned 分支直接断言失败。 */
    private fun plan(
        anchor: WindowAnchor,
        prev: WindowSpan? = null,
        maxJump: Int = 2,
    ): WindowVerdict.Planned {
        val verdict = WindowPlanner.plan(anchor, prev, maxJump)
        assertTrue("应走 Planned 分支", verdict is WindowVerdict.Planned)
        return verdict as WindowVerdict.Planned
    }

    @Test
    fun `正常展开前后各两章且两侧升序`() {
        // 红点：展开方向写反，或邻居章号混进当前章。
        val result = plan(anchor(5))
        assertEquals(listOf(3, 4), result.span.before)
        assertEquals(listOf(6, 7), result.span.after)
        assertEquals(5, result.span.currentChapter)
        assertFalse(result.clippedHead)
        assertFalse(result.clippedTail)
    }

    @Test
    fun `全量章号升序且包含当前章`() {
        // 红点：合成全量时未排序，或当前章被漏出全量。
        val result = plan(anchor(5))
        assertEquals(listOf(3, 4, 5, 6, 7), result.span.all)
        assertEquals(5, result.span.size)
        assertTrue(result.span.contains(5))
        assertTrue(result.span.contains(3))
        assertFalse(result.span.contains(9))
    }

    @Test
    fun `卷首收缩前侧为空并留痕`() {
        // 红点：卷首不截下界，展开出负章号。
        val result = plan(anchor(0, before = 2, after = 2))
        assertTrue(result.span.before.isEmpty())
        assertEquals(listOf(1, 2), result.span.after)
        assertTrue(result.clippedHead)
        assertFalse(result.clippedTail)
    }

    @Test
    fun `卷末收缩后侧为空并留痕`() {
        // 红点：卷末不截上界，展开出 ≥ 总章数的章号。
        val result = plan(anchor(19, total = 20, before = 2, after = 2))
        assertEquals(listOf(17, 18), result.span.before)
        assertTrue(result.span.after.isEmpty())
        assertTrue(result.clippedTail)
    }

    @Test
    fun `单章书两侧同时收缩只留当前章`() {
        // 红点：两侧收缩口径不一致，单章书仍展开出邻居。
        val result = plan(anchor(0, total = 1, before = 2, after = 2))
        assertTrue(result.span.before.isEmpty())
        assertTrue(result.span.after.isEmpty())
        assertEquals(1, result.span.size)
        assertTrue(result.clippedHead)
        assertTrue(result.clippedTail)
    }

    @Test
    fun `零窗口只含当前章`() {
        // 红点：前后计数 0 被当成默认宽窗。
        val result = plan(anchor(5, before = 0, after = 0))
        assertTrue(result.span.before.isEmpty())
        assertTrue(result.span.after.isEmpty())
        assertEquals(listOf(5), result.span.all)
    }

    @Test
    fun `首轮无上一轮窗口记跳变距离 0 不钳制`() {
        // 红点：首轮被当成上一轮在远处，误触发窄窗。
        val result = plan(anchor(5), prev = null)
        assertEquals(0, result.centerJump)
        assertFalse(result.jumpClipped)
    }

    @Test
    fun `跳变未超限保持全窗`() {
        // 红点：距离比较写成 ≥，等于阈值也被钳制。
        val prev = WindowSpan(currentChapter = 5, before = listOf(3, 4), after = listOf(6, 7))
        val result = plan(anchor(7), prev = prev, maxJump = 2)
        assertEquals(2, result.centerJump)
        assertFalse(result.jumpClipped)
        assertEquals(listOf(5, 6), result.span.before)
        assertEquals(listOf(8, 9), result.span.after)
    }

    @Test
    fun `跳变超限钳制为两侧各一章窄窗`() {
        // 红点：超限不收窄，目录大跳转后一次性预取一长串。
        val prev = WindowSpan(currentChapter = 5, before = listOf(3, 4), after = listOf(6, 7))
        val result = plan(anchor(10, before = 3, after = 3), prev = prev, maxJump = 2)
        assertEquals(5, result.centerJump)
        assertTrue(result.jumpClipped)
        assertEquals(listOf(9), result.span.before)
        assertEquals(listOf(11), result.span.after)
        assertFalse(result.span.contains(8))
        assertFalse(result.span.contains(12))
    }

    @Test
    fun `maxJump 为零时换章必钳制`() {
        // 红点：0 阈值被当成不限跳变。
        val prev = WindowSpan(currentChapter = 5, before = listOf(4), after = listOf(6))
        val result = plan(anchor(6), prev = prev, maxJump = 0)
        assertTrue(result.jumpClipped)
        assertEquals(1, result.centerJump)
    }

    @Test
    fun `总章数非正走拒绝分支`() {
        val verdict = WindowPlanner.plan(anchor(0, total = 0), null, 2)
        assertTrue(verdict is WindowVerdict.Rejected)
    }

    @Test
    fun `当前章越出目录走拒绝分支`() {
        val verdict = WindowPlanner.plan(anchor(20, total = 20), null, 2)
        assertTrue(verdict is WindowVerdict.Rejected)
    }

    @Test
    fun `前侧计数为负走拒绝分支`() {
        val verdict = WindowPlanner.plan(anchor(5, before = -1), null, 2)
        assertTrue(verdict is WindowVerdict.Rejected)
    }

    @Test
    fun `跳变限制为负走拒绝分支`() {
        val verdict = WindowPlanner.plan(anchor(5), null, maxJump = -1)
        assertTrue(verdict is WindowVerdict.Rejected)
    }
}
