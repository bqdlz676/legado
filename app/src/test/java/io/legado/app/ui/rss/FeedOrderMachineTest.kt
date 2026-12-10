package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FeedOrderMachine] 与 [FeedOrderState] 纯状态机单测。
 *
 * 覆盖：纯时间倒序、置顶最前、置顶组内时间倒序、未读优先、未读优先下置顶仍最前、时间相同 id 兜底、
 * 重复 id 拒绝（不静默去重）、负时间戳拒绝、非法排序键拒绝、空列表、单条、全置顶、全未读、切换排序键、
 * 幂等、大列表抽样、输入置换不影响结果、换键事件等价直传、未置顶组内时间倒序。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class FeedOrderMachineTest {

    private fun article(id: String, time: Long, read: Boolean = false, pinned: Boolean = false) =
        FeedOrderArticle(id = id, publishTime = time, isRead = read, isPinned = pinned)

    private fun sortedIds(result: FeedOrderState): List<String> =
        (result as FeedOrderState.Sorted).orderedIds

    @Test
    fun `pure time descending ignores pinned and read status`() {
        val articles = listOf(
            article("old-pinned", 100, pinned = true),
            article("new", 300, read = true),
            article("middle", 200),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC)

        assertEquals(listOf("new", "middle", "old-pinned"), sortedIds(result))
    }

    @Test
    fun `pinned article jumps ahead under pinned key`() {
        val articles = listOf(
            article("unpinned-new", 300),
            article("pinned-old", 100, pinned = true),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)

        assertEquals(listOf("pinned-old", "unpinned-new"), sortedIds(result))
    }

    @Test
    fun `pinned group ordered by time desc ahead of non pinned group`() {
        val articles = listOf(
            article("pinned-old", 100, pinned = true),
            article("unpinned-middle", 200),
            article("pinned-new", 300, pinned = true),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)

        assertEquals(listOf("pinned-new", "pinned-old", "unpinned-middle"), sortedIds(result))
    }

    @Test
    fun `unread first puts unread ahead within same tier`() {
        val articles = listOf(
            article("read-new", 300, read = true),
            article("unread-old", 100),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)

        assertEquals(listOf("unread-old", "read-new"), sortedIds(result))
    }

    @Test
    fun `unread first keeps pinned ahead of unpinned unread`() {
        val articles = listOf(
            article("pinned-read-old", 100, read = true, pinned = true),
            article("unpinned-unread-new", 300),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)

        assertEquals(listOf("pinned-read-old", "unpinned-unread-new"), sortedIds(result))
    }

    @Test
    fun `same time falls back to id lexicographic ascending`() {
        val articles = listOf(
            article("b", 200),
            article("a", 200),
            article("c", 200),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC)

        assertEquals(listOf("a", "b", "c"), sortedIds(result))
    }

    @Test
    fun `duplicate id rejected without silent dedup`() {
        val articles = listOf(
            article("a", 100),
            article("b", 200),
            article("a", 150),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC)

        val rejected = result as FeedOrderState.Rejected
        assertEquals(FeedOrderRejectReason.DUPLICATE_ID, rejected.reason)
        assertEquals(listOf("a"), rejected.duplicateIds)
        assertFalse(result is FeedOrderState.Sorted)
    }

    @Test
    fun `negative publish time rejected with offending article id`() {
        val articles = listOf(
            article("bad", -1L),
            article("good", 100),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC)

        val rejected = result as FeedOrderState.Rejected
        assertEquals(FeedOrderRejectReason.NEGATIVE_TIME, rejected.reason)
        assertTrue(rejected.reasonText.contains("bad"))
        assertTrue(rejected.reasonText.contains("-1"))
    }

    @Test
    fun `invalid key name rejected and original name kept`() {
        val articles = listOf(article("a", 100))

        val result = FeedOrderMachine.orderByName(articles, "latest")

        val rejected = result as FeedOrderState.Rejected
        assertEquals(FeedOrderRejectReason.INVALID_KEY, rejected.reason)
        assertEquals("latest", rejected.invalidKey)
    }

    @Test
    fun `empty list returns empty state`() {
        val result = FeedOrderMachine.order(emptyList(), FeedOrderKey.TIME_DESC)

        assertTrue(result is FeedOrderState.EmptyList)
    }

    @Test
    fun `single article sorted to itself`() {
        val articles = listOf(article("only", 50))

        val result = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)

        assertEquals(listOf("only"), sortedIds(result))
    }

    @Test
    fun `all pinned ordered by time desc`() {
        val articles = listOf(
            article("x", 100, pinned = true),
            article("y", 300, pinned = true),
            article("z", 200, pinned = true),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)

        assertEquals(listOf("y", "z", "x"), sortedIds(result))
    }

    @Test
    fun `all unread falls back to time desc`() {
        val articles = listOf(
            article("a", 100),
            article("b", 300),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)

        assertEquals(listOf("b", "a"), sortedIds(result))
    }

    @Test
    fun `switch key reorders the same snapshot`() {
        val articles = listOf(
            article("unread-old", 100),
            article("read-new", 300, read = true),
            article("pinned-read-middle", 200, read = true, pinned = true),
        )

        val byTime = FeedOrderMachine.order(articles, FeedOrderKey.TIME_DESC)
        val byUnread = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)

        assertEquals(listOf("read-new", "pinned-read-middle", "unread-old"), sortedIds(byTime))
        assertEquals(listOf("pinned-read-middle", "unread-old", "read-new"), sortedIds(byUnread))
    }

    @Test
    fun `same input twice yields identical output idempotent`() {
        val articles = listOf(
            article("a", 100, read = true),
            article("b", 300),
            article("c", 200, pinned = true),
        )

        val first = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)
        val second = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)

        assertEquals(sortedIds(first), sortedIds(second))
        assertEquals((first as FeedOrderState.Sorted).key, (second as FeedOrderState.Sorted).key)
    }

    @Test
    fun `large list sampling stays deterministic across repeated runs`() {
        val articles = buildList {
            for (i in 0 until 300) {
                val id = "a${i.toString().padStart(3, '0')}"
                val time = (i * 7L % 500L)
                add(article(id, time, read = i % 3 == 0, pinned = i % 11 == 0))
            }
        }

        val first = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)
        val second = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)

        assertEquals(300, sortedIds(first).size)
        assertEquals(sortedIds(first), sortedIds(second))
        val pinnedIds = articles.filter { it.isPinned }.map { it.id }.toSet()
        assertTrue(sortedIds(first).take(pinnedIds.size).all { it in pinnedIds })
    }

    @Test
    fun `order does not depend on input permutation`() {
        val base = listOf(
            article("a", 100, read = true),
            article("b", 300),
            article("c", 200, pinned = true),
            article("d", 200),
        )
        val shuffled = listOf(base[3], base[0], base[2], base[1])

        val first = FeedOrderMachine.order(base, FeedOrderKey.UNREAD_FIRST)
        val second = FeedOrderMachine.order(shuffled, FeedOrderKey.UNREAD_FIRST)

        assertEquals(sortedIds(first), sortedIds(second))
    }

    @Test
    fun `switch key event equals direct order call`() {
        val articles = listOf(
            article("a", 100),
            article("b", 300, read = true),
        )

        val direct = FeedOrderMachine.order(articles, FeedOrderKey.UNREAD_FIRST)
        val viaEvent = FeedOrderMachine.apply(articles, FeedOrderEvent.SwitchKey(FeedOrderKey.UNREAD_FIRST))

        assertEquals(sortedIds(direct), sortedIds(viaEvent))
    }

    @Test
    fun `non pinned group still ordered by time desc under pinned key`() {
        val articles = listOf(
            article("pinned", 100, pinned = true),
            article("unpinned-old", 100),
            article("unpinned-new", 200),
        )

        val result = FeedOrderMachine.order(articles, FeedOrderKey.PINNED_FIRST)

        assertEquals(listOf("pinned", "unpinned-new", "unpinned-old"), sortedIds(result))
    }
}
