package io.legado.app.core.shelf.arrange

import io.legado.app.core.shelf.arrange.move.ArrangeMoveBook
import io.legado.app.core.shelf.arrange.move.ArrangeMoveConstants
import io.legado.app.core.shelf.arrange.move.ArrangeMoveMover
import io.legado.app.core.shelf.arrange.move.ArrangeMoveOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ArrangeMoveMover] 批量移动分组单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：跨组移走、缺组懒建、幂等命中、落空留痕、移空源组剔除、
 * 空白目标兜底、计数与留痕一致、快照时间注入、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class MoveGroupTest {

    private fun book(id: String, title: String, group: String) =
        ArrangeMoveBook(id = id, title = title, currentGroup = group)

    @Test
    fun `cross group move removes book from source and appends to target`() {
        // 红点：移动后源组未摘除 / 目标组未追加，组名序列、组内 id 序列断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠"), book("2", "乙", "历史")),
            targetGroup = "历史",
            bookIds = listOf("1"),
            nowMs = 1000L,
        )
        assertEquals(listOf("历史"), report.buckets.map { it.name })
        assertEquals(listOf("2", "1"), report.buckets[0].books.map { it.id })
        assertEquals(1, report.movedCount)
        assertEquals(ArrangeMoveOutcome.MOVED, report.traces[0].outcome)
        assertEquals("武侠", report.traces[0].fromGroup)
        assertEquals("历史", report.traces[0].toGroup)
    }

    @Test
    fun `missing target group is created lazily when a book actually moves in`() {
        // 红点：目标组不存在时未新建，或无书移入也补空壳，新建标记 / 桶名断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠")),
            targetGroup = "新书斋",
            bookIds = listOf("1"),
            nowMs = 1000L,
        )
        assertTrue(report.targetCreated)
        assertEquals(listOf("新书斋"), report.buckets.map { it.name })
        assertEquals(1, report.movedCount)
    }

    @Test
    fun `book already in target group is an idempotent hit`() {
        // 红点：幂等命中被重复计 moved，或被摘除后重复追加，计数 / 留存断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "历史")),
            targetGroup = "历史",
            bookIds = listOf("1"),
            nowMs = 1000L,
        )
        assertEquals(1, report.alreadyCount)
        assertEquals(0, report.movedCount)
        assertEquals(listOf("1"), report.buckets[0].books.map { it.id })
    }

    @Test
    fun `repeated move call leaves state unchanged and counts as already`() {
        // 红点：二次调用仍重复移走，或状态被改写，二次计数 / 桶相等断言会红。
        val first = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠"), book("2", "乙", "历史")),
            targetGroup = "历史",
            bookIds = listOf("1"),
            nowMs = 1000L,
        )
        val second = ArrangeMoveMover.move(
            books = first.buckets.flatMap { it.books },
            targetGroup = "历史",
            bookIds = listOf("1"),
            nowMs = 2000L,
        )
        assertEquals(1, second.movedCount)
        assertEquals(0, second.alreadyCount)
        assertEquals(first.buckets, second.buckets)
    }

    @Test
    fun `unknown requested id is traced as not found without touching shelf`() {
        // 红点：落空 id 被造空壳条目，或架上状态被改动，落空计数 / 留痕 / 桶名断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠")),
            targetGroup = "历史",
            bookIds = listOf("9"),
            nowMs = 1000L,
        )
        assertEquals(1, report.notFoundCount)
        assertEquals(ArrangeMoveOutcome.NOT_FOUND, report.traces[0].outcome)
        assertEquals(listOf("武侠"), report.buckets.map { it.name })
    }

    @Test
    fun `multiple moved books append after existing target members in request order`() {
        // 红点：批量追加次序被重排，或插到目标组成员之前，id 序列断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(
                book("1", "甲", "武侠"),
                book("2", "乙", "武侠"),
                book("3", "丙", "历史"),
            ),
            targetGroup = "历史",
            bookIds = listOf("1", "2"),
            nowMs = 1000L,
        )
        assertEquals(listOf("3", "1", "2"), report.buckets.first { it.name == "历史" }.books.map { it.id })
    }

    @Test
    fun `source group with remaining books is kept`() {
        // 红点：源组只要移走一本就被整组剔除，留存组名 / 剩余条目断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(
                book("1", "甲", "武侠"),
                book("2", "乙", "武侠"),
                book("3", "丙", "历史"),
            ),
            targetGroup = "历史",
            bookIds = listOf("1"),
            nowMs = 1000L,
        )
        assertEquals(listOf("武侠", "历史"), report.buckets.map { it.name })
        assertEquals(listOf("2"), report.buckets.first { it.name == "武侠" }.books.map { it.id })
    }

    @Test
    fun `blank target group name falls back to fallback name`() {
        // 红点：空白目标落到空串键，桶名兜底断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠")),
            targetGroup = " 　 ",
            bookIds = listOf("1"),
            nowMs = 1000L,
        )
        assertEquals(ArrangeMoveConstants.FALLBACK_GROUP_NAME, report.buckets[0].name)
        assertTrue(report.targetCreated)
    }

    @Test
    fun `empty request id list leaves shelf untouched with zero counts`() {
        // 红点：空请求被误判成批量操作，三项计数 / 桶数断言会红。
        val books = listOf(book("1", "甲", "武侠"), book("2", "乙", "历史"))
        val report = ArrangeMoveMover.move(books, "历史", emptyList(), nowMs = 1000L)
        assertEquals(0, report.movedCount)
        assertEquals(0, report.alreadyCount)
        assertEquals(0, report.notFoundCount)
        assertEquals(books.size, report.buckets.flatMap { it.books }.size)
    }

    @Test
    fun `snapshot timestamp is injected from caller and passed through`() {
        // 红点：本件自读系统钟或丢弃注入时间，快照时间断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠")),
            targetGroup = "历史",
            bookIds = listOf("1"),
            nowMs = 4242L,
        )
        assertEquals(4242L, report.snapshotAt)
    }

    @Test
    fun `trace count equals sum of three outcome counts`() {
        // 红点：留痕条数与三类计数对不上，留痕计数断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠"), book("2", "乙", "历史")),
            targetGroup = "历史",
            bookIds = listOf("1", "2", "9"),
            nowMs = 1000L,
        )
        assertEquals(report.movedCount + report.alreadyCount + report.notFoundCount, report.traces.size)
    }

    @Test
    fun `same input twice yields identical report deterministically`() {
        // 红点：移动演算混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val input = listOf(book("1", "甲", "武侠"), book("2", "乙", "历史"))
        assertEquals(
            ArrangeMoveMover.move(input, "历史", listOf("1"), 1000L),
            ArrangeMoveMover.move(input, "历史", listOf("1"), 1000L),
        )
    }

    @Test
    fun `duplicate id within one batch moves once then hits idempotent branch`() {
        // 红点：同批重复请求被二次摘除 / 二次追加，首条 MOVED、次条 ALREADY 断言会红。
        val report = ArrangeMoveMover.move(
            books = listOf(book("1", "甲", "武侠")),
            targetGroup = "历史",
            bookIds = listOf("1", "1"),
            nowMs = 1000L,
        )
        assertEquals(1, report.movedCount)
        assertEquals(1, report.alreadyCount)
        assertEquals(ArrangeMoveOutcome.MOVED, report.traces[0].outcome)
        assertEquals(ArrangeMoveOutcome.ALREADY_IN_TARGET, report.traces[1].outcome)
    }
}
