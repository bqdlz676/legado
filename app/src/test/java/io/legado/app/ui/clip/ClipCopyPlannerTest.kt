package io.legado.app.ui.clip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ClipCopyPlanner] 受理 / 截断 / 合并 / 拒绝四出口与六类边界纯函数单测。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、原因码、文本前缀、长度留痕与计次，可失败。
 */
class ClipCopyPlannerTest {

    private fun accepted(state: ClipCopyState): ClipCopyState.Accepted {
        assertTrue(state is ClipCopyState.Accepted)
        return state as ClipCopyState.Accepted
    }

    private fun clamped(state: ClipCopyState): ClipCopyState.Clamped {
        assertTrue(state is ClipCopyState.Clamped)
        return state as ClipCopyState.Clamped
    }

    private fun merged(state: ClipCopyState): ClipCopyState.Merged {
        assertTrue(state is ClipCopyState.Merged)
        return state as ClipCopyState.Merged
    }

    private fun rejected(state: ClipCopyState): ClipCopyState.Rejected {
        assertTrue(state is ClipCopyState.Rejected)
        return state as ClipCopyState.Rejected
    }

    @Test
    fun `empty content is rejected as empty`() {
        val state = ClipCopyPlanner.plan(ClipCopySnapshot.initial, content = "", limit = 10)

        val out = rejected(state)
        assertEquals(ClipCopyRejectReason.EMPTY_CONTENT, out.reason)
        assertEquals("", out.rawContent)
    }

    @Test
    fun `spaces only are rejected as blank`() {
        val state = ClipCopyPlanner.plan(ClipCopySnapshot.initial, content = "   ", limit = 10)

        val out = rejected(state)
        assertEquals(ClipCopyRejectReason.BLANK_CONTENT, out.reason)
        assertTrue(out.detail.isNotEmpty())
    }

    @Test
    fun `tabs and newlines only are rejected as blank`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "\t\n\r ",
            limit = 10,
        )

        val out = rejected(state)
        assertEquals(ClipCopyRejectReason.BLANK_CONTENT, out.reason)
    }

    @Test
    fun `zero limit is rejected`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "读者",
            limit = 0,
        )

        val out = rejected(state)
        assertEquals(ClipCopyRejectReason.LIMIT_ZERO, out.reason)
        assertTrue(out.detail.contains("0"))
    }

    @Test
    fun `negative limit is rejected`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "读者",
            limit = -3,
        )

        val out = rejected(state)
        assertEquals(ClipCopyRejectReason.LIMIT_NEGATIVE, out.reason)
        assertTrue(out.detail.contains("-3"))
    }

    @Test
    fun `within limit content is accepted and count increments from initial`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "读者",
            limit = 10,
        )

        val out = accepted(state)
        assertEquals("读者", out.text)
        assertEquals(out.text.length, out.length)
        assertEquals(1, out.acceptedCount)
    }

    @Test
    fun `accepted text echoes raw input without trimming`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "  落文  ",
            limit = 20,
        )

        val out = accepted(state)
        assertEquals("  落文  ", out.text)
        assertEquals(6, out.length)
    }

    @Test
    fun `content at exact limit is accepted without truncation`() {
        val content = "文".repeat(5)
        val state = ClipCopyPlanner.plan(ClipCopySnapshot.initial, content = content, limit = 5)

        val out = accepted(state)
        assertEquals(5, out.length)
        assertEquals(content, out.text)
    }

    @Test
    fun `over limit content is clamped to prefix`() {
        val content = "字".repeat(12)
        val state = ClipCopyPlanner.plan(ClipCopySnapshot.initial, content = content, limit = 5)

        val out = clamped(state)
        assertEquals("字".repeat(5), out.text)
        assertEquals(12, out.originalLength)
        assertEquals(5, out.keptLength)
        assertTrue(out.truncated)
    }

    @Test
    fun `clamped kept length equals limit and original exceeds it`() {
        val content = "甲".repeat(9)
        val state = ClipCopyPlanner.plan(ClipCopySnapshot.initial, content = content, limit = 4)

        val out = clamped(state)
        assertEquals(4, out.keptLength)
        assertTrue(out.originalLength > out.keptLength)
        assertEquals(out.text.length, out.keptLength)
    }

    @Test
    fun `clamped copy increments accepted count`() {
        val snapshot = ClipCopySnapshot(lastText = "首条", acceptedCount = 1)
        val state = ClipCopyPlanner.plan(snapshot, content = "乙".repeat(20), limit = 4)

        val out = clamped(state)
        assertEquals(2, out.acceptedCount)
    }

    @Test
    fun `consecutive identical copy is merged without count increment`() {
        val snapshot = ClipCopySnapshot(lastText = "读者", acceptedCount = 1)
        val state = ClipCopyPlanner.plan(snapshot, content = "读者", limit = 10)

        val out = merged(state)
        assertEquals("读者", out.lastText)
        assertEquals(1, out.acceptedCount)
    }

    @Test
    fun `merged keeps snapshot count unchanged on second repeat`() {
        val snapshot = ClipCopySnapshot(lastText = "读者", acceptedCount = 3)
        val first = ClipCopyPlanner.plan(snapshot, content = "读者", limit = 10)
        val second = ClipCopyPlanner.plan(
            ClipCopySnapshot(lastText = merged(first).lastText, acceptedCount = merged(first).acceptedCount),
            content = "读者",
            limit = 10,
        )

        val out = merged(second)
        assertEquals(3, out.acceptedCount)
    }

    @Test
    fun `different content after duplicate is accepted and count increments`() {
        val snapshot = ClipCopySnapshot(lastText = "读者", acceptedCount = 1)
        val repeated = ClipCopyPlanner.plan(snapshot, content = "读者", limit = 10)
        assertEquals(1, merged(repeated).acceptedCount)

        val next = ClipCopyPlanner.plan(
            ClipCopySnapshot(lastText = "读者", acceptedCount = 1),
            content = "作者",
            limit = 10,
        )

        val out = accepted(next)
        assertEquals("作者", out.text)
        assertEquals(2, out.acceptedCount)
    }

    @Test
    fun `accepted snapshot last text is replaced by new content`() {
        val snapshot = ClipCopySnapshot(lastText = "旧文", acceptedCount = 2)
        val state = ClipCopyPlanner.plan(snapshot, content = "新文", limit = 10)

        val out = accepted(state)
        assertEquals("新文", out.text)
        assertEquals(3, out.acceptedCount)
    }

    @Test
    fun `copy identical to clamped snapshot merges without increment`() {
        val first = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "丙".repeat(20),
            limit = 4,
        )
        val clampedOut = clamped(first)
        val snapshot = ClipCopySnapshot(lastText = clampedOut.text, acceptedCount = clampedOut.acceptedCount)

        val state = ClipCopyPlanner.plan(snapshot, content = clampedOut.text, limit = 4)

        val out = merged(state)
        assertEquals(clampedOut.text, out.lastText)
        assertEquals(1, out.acceptedCount)
    }

    @Test
    fun `padded variant of snapshot text is not treated as duplicate`() {
        val snapshot = ClipCopySnapshot(lastText = "落文", acceptedCount = 1)
        val state = ClipCopyPlanner.plan(snapshot, content = " 落文 ", limit = 10)

        val out = accepted(state)
        assertEquals(" 落文 ", out.text)
        assertEquals(2, out.acceptedCount)
    }

    @Test
    fun `rejected state keeps raw original content`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "   原文留痕 ",
            limit = 0,
        )

        val out = rejected(state)
        assertEquals(ClipCopyRejectReason.LIMIT_ZERO, out.reason)
        assertEquals("   原文留痕 ", out.rawContent)
    }

    @Test
    fun `every rejected reason carries non-empty detail`() {
        val cases = listOf(
            ClipCopySnapshot.initial to Triple("", 10, ClipCopyRejectReason.EMPTY_CONTENT),
            ClipCopySnapshot.initial to Triple("  ", 10, ClipCopyRejectReason.BLANK_CONTENT),
            ClipCopySnapshot.initial to Triple("文", 0, ClipCopyRejectReason.LIMIT_ZERO),
            ClipCopySnapshot.initial to Triple("文", -1, ClipCopyRejectReason.LIMIT_NEGATIVE),
        )

        cases.forEach { (snapshot, triple) ->
            val (content, limit, reason) = triple
            val state = ClipCopyPlanner.plan(snapshot, content = content, limit = limit)
            val out = rejected(state)
            assertEquals(reason, out.reason)
            assertTrue(out.detail.isNotEmpty())
        }
    }

    @Test
    fun `zero limit gate precedes empty content gate`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "",
            limit = 0,
        )

        assertEquals(ClipCopyRejectReason.LIMIT_ZERO, rejected(state).reason)
    }

    @Test
    fun `negative limit gate precedes blank content gate`() {
        val state = ClipCopyPlanner.plan(
            ClipCopySnapshot.initial,
            content = "   ",
            limit = -2,
        )

        assertEquals(ClipCopyRejectReason.LIMIT_NEGATIVE, rejected(state).reason)
    }

    @Test
    fun `same input plans identically on repeated calls`() {
        val snapshot = ClipCopySnapshot(lastText = "旧文", acceptedCount = 2)

        val first = ClipCopyPlanner.plan(snapshot, content = "重复校验", limit = 8)
        val second = ClipCopyPlanner.plan(snapshot, content = "重复校验", limit = 8)

        assertEquals(first, second)
    }

    @Test
    fun `default max length constant is positive`() {
        assertTrue(ClipCopyLimits.DEFAULT_MAX_LENGTH > 0)
    }

    @Test
    fun `initial snapshot has empty text and zero count`() {
        assertEquals("", ClipCopySnapshot.initial.lastText)
        assertEquals(0, ClipCopySnapshot.initial.acceptedCount)
    }

    @Test
    fun `non empty snapshot text against empty content rejects empty not duplicate`() {
        val snapshot = ClipCopySnapshot(lastText = "旧文", acceptedCount = 1)
        val state = ClipCopyPlanner.plan(snapshot, content = "", limit = 10)

        val out = rejected(state)
        assertEquals(ClipCopyRejectReason.EMPTY_CONTENT, out.reason)
        assertFalse(state is ClipCopyState.Merged)
    }
}
