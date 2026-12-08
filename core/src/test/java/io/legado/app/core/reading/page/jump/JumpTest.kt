package io.legado.app.core.reading.page.jump

import io.legado.app.core.reading.page.pos.ReadAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [JumpTarget] / [JumpResolver] / [JumpHistory] / [JumpGuard] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：越界夹取、空目录回落 (0,0)；历史相邻重复不入栈、
 * 超容量丢最旧、新锚清空前进栈；守卫忙时与静默期拒绝，endJump 释放。
 */
class JumpTest {

    private val lengths = listOf(20, 30, 40)
    private val pages = listOf(2, 3, 4)

    private fun anchor(chapter: Int, char: Int, page: Int) = ReadAnchor("b1", chapter, char, page)

    @Test
    fun `章首负章号夹到 0`() {
        val r = JumpResolver.resolve(JumpTarget.ChapterStart(-1), 3, lengths, pages)
        assertEquals(0, r.chapterIndex)
        assertEquals(0, r.pageIndex)
    }

    @Test
    fun `章首超末章夹末章`() {
        val r = JumpResolver.resolve(JumpTarget.ChapterStart(9), 3, lengths, pages)
        assertEquals(2, r.chapterIndex)
    }

    @Test
    fun `章末落本章末页`() {
        val r = JumpResolver.resolve(JumpTarget.ChapterEnd(1), 3, lengths, pages)
        assertEquals(1, r.chapterIndex)
        assertEquals(2, r.pageIndex)
    }

    @Test
    fun `百分比 100 落末章`() {
        val r = JumpResolver.resolve(JumpTarget.ByPercent(100), 3, lengths, pages)
        assertEquals(2, r.chapterIndex)
    }

    @Test
    fun `百分比 0 落首章`() {
        val r = JumpResolver.resolve(JumpTarget.ByPercent(0), 3, lengths, pages)
        assertEquals(0, r.chapterIndex)
    }

    @Test
    fun `空目录回落 0 0`() {
        val r = JumpResolver.resolve(JumpTarget.ChapterStart(4), 0, emptyList(), emptyList())
        assertEquals(0, r.chapterIndex)
        assertEquals(0, r.pageIndex)
        assertNull(r.anchor)
    }

    @Test
    fun `书签锚按章表修复落位`() {
        val r = JumpResolver.resolve(JumpTarget.Bookmark(anchor(9, 999, 99)), 3, lengths, pages)
        assertEquals(2, r.chapterIndex)
        assertEquals(40, r.anchor!!.charIndex)
        assertEquals(3, r.anchor!!.pageIndex)
    }

    @Test
    fun `历史后退前进往返`() {
        val h = JumpHistory(5)
        val a = anchor(0, 1, 0)
        val b = anchor(1, 2, 0)
        h.push(a)
        h.push(b)
        assertEquals(a, h.undo())
        assertEquals(b, h.redo())
    }

    @Test
    fun `相邻重复不入栈`() {
        val h = JumpHistory(5)
        val a = anchor(0, 1, 0)
        h.push(a)
        h.push(a)
        assertEquals(1, h.size())
    }

    @Test
    fun `超容量丢最旧`() {
        val h = JumpHistory(2)
        h.push(anchor(0, 1, 0))
        h.push(anchor(1, 2, 0))
        h.push(anchor(2, 3, 0))
        assertEquals(2, h.size())
        // undo 弹出当前顶锚后返回新栈顶（上一步位置），不返回刚弹出的锚：第一次回到 (1,2,0)，第二次栈空返 null。
        assertEquals(anchor(1, 2, 0), h.undo())
        assertNull(h.undo())
    }

    @Test
    fun `新锚入栈清空前进栈`() {
        val h = JumpHistory(5)
        h.push(anchor(0, 1, 0))
        h.push(anchor(1, 2, 0))
        h.undo()
        h.push(anchor(2, 3, 0))
        assertFalse(h.canRedo())
    }

    @Test
    fun `守卫首次进入放行`() {
        val g = JumpGuard(100)
        assertTrue(g.beginJump(0))
        assertTrue(g.isBusy())
    }

    @Test
    fun `跳转中并发申请拒绝`() {
        val g = JumpGuard(100)
        g.beginJump(0)
        assertFalse(g.beginJump(10))
    }

    @Test
    fun `结束后释放可再进入`() {
        val g = JumpGuard(0)
        g.beginJump(0)
        g.endJump(10)
        assertTrue(g.beginJump(10))
    }

    @Test
    fun `静默期内拒绝过静默放行`() {
        val g = JumpGuard(100)
        g.beginJump(0)
        g.endJump(10)
        assertFalse(g.beginJump(50))
        assertTrue(g.beginJump(110))
    }
}
