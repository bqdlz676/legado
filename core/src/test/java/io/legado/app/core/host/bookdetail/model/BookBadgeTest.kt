package io.legado.app.core.host.bookdetail.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 角标选择单测：逐判据覆盖优先级、文案、更新计数边界与状态归一。
 */
class BookBadgeTest {

    private fun flags(
        inShelf: Boolean = false,
        hasUpdate: Boolean = false,
        finished: Boolean = false,
        localCached: Boolean = false,
    ) = BookFlags(inShelf, hasUpdate, finished, localCached)

    @Test
    fun `update badge carries count label`() {
        val badge = BookBadge.select(flags(hasUpdate = true), "连载中", 3)
        assertEquals(BadgeKind.UPDATE, badge.kind)
        assertEquals("更新 3 章", badge.label)
    }

    @Test
    fun `update outranks local`() {
        val badge = BookBadge.select(flags(hasUpdate = true, localCached = true), "已完结", 2)
        assertEquals(BadgeKind.UPDATE, badge.kind)
    }

    @Test
    fun `update outranks finished status`() {
        val badge = BookBadge.select(flags(hasUpdate = true), "已完结", 1)
        assertEquals(BadgeKind.UPDATE, badge.kind)
    }

    @Test
    fun `local badge renders label when no update`() {
        val badge = BookBadge.select(flags(localCached = true), "连载中", 0)
        assertEquals(BadgeKind.LOCAL, badge.kind)
        assertEquals("本地", badge.label)
    }

    @Test
    fun `finished status renders finished badge`() {
        val badge = BookBadge.select(flags(), "已完结", 0)
        assertEquals(BadgeKind.FINISHED, badge.kind)
        assertEquals("已完结", badge.label)
    }

    @Test
    fun `ongoing status renders ongoing badge`() {
        val badge = BookBadge.select(flags(), "连载中", 0)
        assertEquals(BadgeKind.ONGOING, badge.kind)
        assertEquals("连载中", badge.label)
    }

    @Test
    fun `blank status with no cue yields none badge`() {
        val badge = BookBadge.select(flags(), "   ", 0)
        assertEquals(BadgeKind.NONE, badge.kind)
        assertEquals("", badge.label)
    }

    @Test
    fun `zero update count does not trigger update badge`() {
        val badge = BookBadge.select(flags(hasUpdate = true), "连载中", 0)
        assertFalse(badge.kind == BadgeKind.UPDATE)
    }

    @Test
    fun `negative update count does not trigger update badge`() {
        val badge = BookBadge.select(flags(hasUpdate = true), "本地", -2)
        assertEquals(BadgeKind.LOCAL, badge.kind)
    }

    @Test
    fun `priority order update local finished ongoing`() {
        assertTrue(BadgeKind.UPDATE.let { BookBadge(it, "").priority() } <
            BookBadge(BadgeKind.LOCAL, "").priority())
        assertTrue(BookBadge(BadgeKind.LOCAL, "").priority() <
            BookBadge(BadgeKind.FINISHED, "").priority())
        assertTrue(BookBadge(BadgeKind.FINISHED, "").priority() <
            BookBadge(BadgeKind.ONGOING, "").priority())
    }

    @Test
    fun `loose finished substring matches`() {
        val badge = BookBadge.select(flags(), "全书完结", 0)
        assertEquals(BadgeKind.FINISHED, badge.kind)
    }

    @Test
    fun `unknown status word yields none badge`() {
        val badge = BookBadge.select(flags(), "断更", 0)
        assertEquals(BadgeKind.NONE, badge.kind)
    }

    @Test
    fun `none badge ranks below all real badges`() {
        assertTrue(BookBadge(BadgeKind.NONE, "").priority() >
            BookBadge(BadgeKind.ONGOING, "").priority())
    }
}
