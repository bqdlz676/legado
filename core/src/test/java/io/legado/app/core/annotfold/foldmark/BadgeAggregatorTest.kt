package io.legado.app.core.annotfold.foldmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BadgeAggregator] 页级徽标聚合单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同章同页并一枚徽标、跨章跨页不并、计数与清单恒等、
 * 脏标记剔除留痕、重复 id 保留首现、组内保序、组间确定性排序。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class BadgeAggregatorTest {

    /** 夹具快捷构造落位；章 / 页 / 落点 / id 可覆写。 */
    private fun mark(
        chapter: Int = 0,
        page: Int = 0,
        offset: Int = 0,
        markId: String = "m",
        placedAtMs: Long = 0L,
    ): FoldMark = FoldMark(chapter, page, offset, markId, placedAtMs)

    /** 夹具快捷发起聚合。 */
    private fun aggregate(marks: List<FoldMark>) = BadgeAggregator.aggregate(marks)

    @Test
    fun `空表出空徽标且计数归零`() {
        // 红点：空表走进分组分支产出幽灵徽标，或 inputCount 残留脏值。
        val outcome = aggregate(emptyList())
        assertTrue(outcome.badges.isEmpty())
        assertEquals(0, outcome.report.inputCount)
        assertEquals(0, outcome.report.badgeCount)
    }

    @Test
    fun `单标记落单枚徽标且首落点透传`() {
        // 红点：单标记被错并成空徽标，或 firstOffset 丢身份。
        val outcome = aggregate(listOf(mark(offset = 7, markId = "a")))
        assertEquals(1, outcome.badges.size)
        assertEquals(1, outcome.badges.first().count)
        assertEquals(7, outcome.badges.first().firstOffset)
    }

    @Test
    fun `同页两处折叠合并为一枚徽标计数为二`() {
        // 红点：同页标记各出一枚徽标，或 collapsedMarks 未计被收纳的条数。
        val outcome = aggregate(listOf(mark(page = 0, offset = 1, markId = "a"), mark(page = 0, offset = 5, markId = "b")))
        assertEquals(1, outcome.badges.size)
        assertEquals(2, outcome.badges.first().count)
        assertEquals(1, outcome.report.collapsedMarks)
        assertEquals(2, outcome.badges.first().offsets.size)
    }

    @Test
    fun `同章不同页各出徽标不跨页合并`() {
        // 红点：跨页标记被并到同一枚，违反「同章不同页不并」口径。
        val outcome = aggregate(listOf(mark(page = 0, markId = "a"), mark(page = 1, markId = "b")))
        assertEquals(2, outcome.badges.size)
        assertEquals(0, outcome.badges[0].pageIndex)
        assertEquals(1, outcome.badges[1].pageIndex)
    }

    @Test
    fun `跨章同页号互不合并`() {
        // 红点：章序不同但页号相同的标记被并成一枚。
        val outcome = aggregate(listOf(mark(chapter = 0, markId = "a"), mark(chapter = 1, markId = "b")))
        assertEquals(2, outcome.badges.size)
        assertEquals(0, outcome.badges[0].chapterIndex)
        assertEquals(1, outcome.badges[1].chapterIndex)
    }

    @Test
    fun `徽标内清单保持入参先后顺序`() {
        // 红点：组内 id / 落点被重排，溯源顺序与落位顺序对不上。
        val outcome = aggregate(
            listOf(mark(offset = 9, markId = "z"), mark(offset = 3, markId = "a"), mark(offset = 6, markId = "m")),
        )
        assertEquals(listOf("z", "a", "m"), outcome.badges.first().markIds)
        assertEquals(listOf(9, 3, 6), outcome.badges.first().offsets)
    }

    @Test
    fun `脏章序标记剔除留痕`() {
        // 红点：chapterIndex<0 被当合法标记聚合，invalidDropped 未计数。
        val outcome = aggregate(listOf(mark(chapter = -1, markId = "bad")))
        assertTrue(outcome.badges.isEmpty())
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `负页号标记剔除留痕`() {
        // 红点：pageIndex<0 原样进聚合，脏页号未拦。
        val outcome = aggregate(listOf(mark(page = -2, markId = "bad")))
        assertTrue(outcome.badges.isEmpty())
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `空标记 id 剔除留痕`() {
        // 红点：blank markId 落进徽标，身份空缺不可回显。
        val outcome = aggregate(listOf(mark(markId = "   ")))
        assertTrue(outcome.badges.isEmpty())
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `重复标记 id 保留首现后段判重剔除`() {
        // 红点：重复 id 双计进徽标，或首现被后段覆盖。
        val outcome = aggregate(listOf(mark(offset = 1, markId = "dup"), mark(offset = 4, markId = "dup")))
        assertEquals(1, outcome.badges.size)
        assertEquals(1, outcome.badges.first().count)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `徽标计数与清单长度恒等`() {
        // 红点：聚合过程丢身份，count 与 markIds / offsets 长度对不上。
        val outcome = aggregate(listOf(mark(markId = "a"), mark(markId = "b"), mark(markId = "c")))
        assertTrue(outcome.badges.all { it.countMatches })
    }

    @Test
    fun `同输入两次调用徽标逐字一致`() {
        // 红点：聚合含顺序不确定遍历，两次输出不等。
        val input = listOf(mark(chapter = 1, page = 0, markId = "b"), mark(chapter = 0, page = 1, markId = "a"), mark(chapter = 0, page = 0, markId = "c"))
        val first = aggregate(input)
        val second = aggregate(input)
        assertEquals(first.badges, second.badges)
        assertEquals(first.report.traces, second.report.traces)
    }
}
