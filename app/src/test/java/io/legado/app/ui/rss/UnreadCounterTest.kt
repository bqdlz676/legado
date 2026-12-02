package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [UnreadCounter] 与 [UnreadGroupState] 未读计数 / 分组状态机纯函数单测。
 *
 * 覆盖：递增、递减、清零、重命名保留、删除移除、跨组移动、超上限截断、幂等重复已读、
 * 负数守卫、空分组、总计等于分组求和、同一源多组不重复计数；每个 sealed 分支、每条非法码
 * 与失败码至少一条断言。本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class UnreadCounterTest {

    /** 重复投递新条事件，返回累计后的台账。 */
    private fun arrive(ledger: UnreadLedger, sourceId: String, group: String, times: Int = 1): UnreadLedger {
        var cur = ledger
        repeat(times) {
            cur = UnreadCounter.apply(cur, UnreadGroupEvent.ArticleArrived(sourceId, group)).ledger
        }
        return cur
    }

    @Test
    fun `new article arrival increments unread and registers source`() {
        val result = UnreadCounter.apply(
            UnreadLedger(),
            UnreadGroupEvent.ArticleArrived("src-1", "科技"),
        )
        val state = result.state as UnreadGroupState.HasUnread
        assertEquals(1, state.totalUnread)
        assertEquals(1, state.totalSources)
        val bucket = state.buckets.getValue("科技")
        assertEquals(1, bucket.sourceCount)
        assertEquals(1, bucket.unreadCount)
        assertFalse(bucket.capped)
    }

    @Test
    fun `read article decrements unread count`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "src-1", "科技", times = 2)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("src-1", "科技"))
        val state = result.state as UnreadGroupState.HasUnread
        assertEquals(1, state.totalUnread)
        assertEquals(1, result.ledger.sourceUnread.getValue("src-1"))
    }

    @Test
    fun `mark all read clears every group count while membership retained`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲", times = 2)
        ledger = arrive(ledger, "b", "乙", times = 3)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.MarkAllRead)
        assertTrue(result.state is UnreadGroupState.NoUnread)
        assertTrue(result.ledger.sourceUnread.isEmpty())
        assertEquals(2, result.ledger.sourceGroups.size)
    }

    @Test
    fun `group rename keeps unread count and moves sources`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "旧组", times = 4)

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.RenameGroup("旧组", "新组"),
        )
        val state = result.state as UnreadGroupState.HasUnread
        assertFalse(state.buckets.containsKey("旧组"))
        val bucket = state.buckets.getValue("新组")
        assertEquals(1, bucket.sourceCount)
        assertEquals(4, bucket.unreadCount)
    }

    @Test
    fun `group deletion removes its count and sole membership`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "alone", "甲", times = 3)
        ledger = arrive(ledger, "shared", "乙", times = 2)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.RemoveGroup("甲"))
        val state = UnreadCounter.deriveState(result.ledger) as UnreadGroupState.HasUnread
        assertFalse(state.buckets.containsKey("甲"))
        assertEquals(1, result.ledger.sourceGroups.size)
        assertEquals(2, state.buckets.getValue("乙").unreadCount)
    }

    @Test
    fun `move source across groups transfers count without leaving copy`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "mover", "甲", times = 2)

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.MoveSource("mover", "甲", "乙"),
        )
        val state = result.state as UnreadGroupState.HasUnread
        assertFalse(state.buckets.containsKey("甲"))
        val bucket = state.buckets.getValue("乙")
        assertEquals(1, bucket.sourceCount)
        assertEquals(2, bucket.unreadCount)
        assertEquals(setOf("乙"), result.ledger.sourceGroups.getValue("mover"))
    }

    @Test
    fun `over limit total lands capped with truncation mark`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "hot", "甲", times = 105)

        val state = UnreadCounter.deriveState(ledger) as UnreadGroupState.Capped
        assertEquals(105, state.totalUnread)
        assertTrue(state.cappedGroups.contains("甲"))
        assertEquals("99+", UnreadCounter.displayLabel(105))
    }

    @Test
    fun `repeated read on zero count is idempotent`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲")
        UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("a", "甲"))

        val first = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("a", "甲"))
        val second = UnreadCounter.apply(first.ledger, UnreadGroupEvent.ArticleRead("a", "甲"))
        assertTrue(second.state is UnreadGroupState.NoUnread)
        assertEquals(first.ledger, second.ledger)
    }

    @Test
    fun `decrement never writes a negative count`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲")
        UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("a", "甲"))

        repeat(3) {
            ledger = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("a", "甲")).ledger
        }
        assertTrue(ledger.sourceUnread.values.none { it < 0 })
        assertFalse(ledger.sourceUnread.containsKey("a"))
    }

    @Test
    fun `empty ledger derives no unread state with empty buckets`() {
        val state = UnreadCounter.deriveState(UnreadLedger())
        assertTrue(state is UnreadGroupState.NoUnread)
        assertTrue(UnreadLedger().sourceGroups.isEmpty())
    }

    @Test
    fun `total unread equals sum of group buckets`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲", times = 2)
        ledger = arrive(ledger, "b", "乙", times = 3)

        val state = UnreadCounter.deriveState(ledger) as UnreadGroupState.HasUnread
        assertEquals(5, state.totalUnread)
        assertEquals(5, state.buckets.values.sumOf { it.unreadCount })
        assertEquals(2, state.buckets.size)
    }

    @Test
    fun `source in two groups counts once in distinct unread sources`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "s", "甲")
        ledger = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.ArticleArrived("s", "乙"),
        ).ledger

        assertEquals(1, ledger.sourceUnread.size)
        assertEquals(setOf("甲", "乙"), ledger.sourceGroups.getValue("s"))
        val state = UnreadCounter.deriveState(ledger) as UnreadGroupState.HasUnread
        assertEquals(1, state.distinctUnreadSources)
        assertEquals(2, state.buckets.size)
    }

    @Test
    fun `unknown source read lands invalid with retained snapshot`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲", times = 2)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.ArticleRead("ghost", "甲"))
        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_SOURCE, invalid.invalidCode)
        assertEquals(2, invalid.retainedBuckets.getValue("甲").unreadCount)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `unknown group removal lands invalid without touching ledger`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲", times = 2)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.RemoveGroup("不存在"))
        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_GROUP, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `rename to existing group fails without overwriting`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲", times = 4)
        ledger = arrive(ledger, "b", "乙", times = 3)

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.RenameGroup("甲", "乙"),
        )
        val failed = result.state as UnreadGroupState.Failed
        assertEquals(UnreadFailureCode.GROUP_CONFLICT, failed.failureCode)
        assertEquals(3, failed.retainedBuckets.getValue("乙").unreadCount)
        assertEquals(4, failed.retainedBuckets.getValue("甲").unreadCount)
    }

    @Test
    fun `same group move lands invalid`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲")

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.MoveSource("a", "甲", "甲"),
        )
        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.SAME_GROUP_MOVE, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `blank group key on rename lands invalid`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲")

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.RenameGroup("甲", "   "),
        )
        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.BLANK_GROUP_KEY, invalid.invalidCode)
    }

    @Test
    fun `move source not in from group lands invalid`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "乙")

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.MoveSource("a", "甲", "丙"),
        )
        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.UNKNOWN_GROUP, invalid.invalidCode)
        assertEquals(ledger, result.ledger)
    }

    @Test
    fun `reset clears ledger back to no unread`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲", times = 3)
        ledger = arrive(ledger, "b", "乙", times = 1)

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.Reset)
        assertTrue(result.state is UnreadGroupState.NoUnread)
        assertTrue(result.ledger.sourceUnread.isEmpty())
        assertTrue(result.ledger.sourceGroups.isEmpty())
    }

    @Test
    fun `display label under limit shows raw number and over limit shows capped label`() {
        assertEquals("3", UnreadCounter.displayLabel(3))
        assertEquals("99", UnreadCounter.displayLabel(UnreadLimits.MAX_UNREAD_DISPLAY))
        assertEquals("99+", UnreadCounter.displayLabel(100))
        assertEquals("99+", UnreadCounter.displayLabel(120))
    }

    @Test
    fun `delete group keeps source membership in other groups`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "shared", "甲")
        ledger = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.ArticleArrived("shared", "乙"),
        ).ledger

        val result = UnreadCounter.apply(ledger, UnreadGroupEvent.RemoveGroup("甲"))
        assertEquals(setOf("乙"), result.ledger.sourceGroups.getValue("shared"))
        val state = UnreadCounter.deriveState(result.ledger) as UnreadGroupState.HasUnread
        assertEquals(2, state.buckets.getValue("乙").unreadCount)
    }

    @Test
    fun `arrival in second group does not duplicate registry entry`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "solo", "甲")
        ledger = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.ArticleArrived("solo", "乙"),
        ).ledger

        assertEquals(1, ledger.sourceUnread.size)
        assertEquals(2, ledger.sourceUnread.getValue("solo"))
        assertEquals(setOf("甲", "乙"), ledger.sourceGroups.getValue("solo"))
    }

    @Test
    fun `per bucket over limit marks that bucket capped`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "hot", "甲", times = 120)
        ledger = arrive(ledger, "calm", "乙", times = 2)

        val state = UnreadCounter.deriveState(ledger) as UnreadGroupState.Capped
        assertTrue(state.cappedGroups.contains("甲"))
        assertFalse(state.cappedGroups.contains("乙"))
        assertTrue(state.buckets.getValue("甲").capped)
        assertFalse(state.buckets.getValue("乙").capped)
    }

    @Test
    fun `invalid state retains pre-mutation bucket snapshot`() {
        var ledger = UnreadLedger()
        ledger = arrive(ledger, "a", "甲", times = 5)

        val result = UnreadCounter.apply(
            ledger,
            UnreadGroupEvent.RenameGroup("甲", "甲"),
        )
        val invalid = result.state as UnreadGroupState.Invalid
        assertEquals(UnreadInvalidCode.SAME_GROUP_MOVE, invalid.invalidCode)
        assertEquals(5, invalid.retainedBuckets.getValue("甲").unreadCount)
    }
}
