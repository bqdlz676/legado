package io.legado.app.help.bubble

import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.ConfidenceTier
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * W06 · 首末次出场 Provider 密封结果分支验收（纯 JVM，JUnit4）。
 *
 * 覆盖：命中（按当前书过滤首末两条）、作品未索引（当前书无记录 / 全表无记录）、
 * 位置为 0 仍可命中、位置缺失（章名 / 行摘要不可用）、跨作品同名、锚点书空但记录散布多书。
 *
 * 隔离口径：出场表为单例内存态、跨用例共享；本类每用例使用独立 `w06:ai-*` 人物与
 * `w06-ai-*` 书前缀，断言按前缀记录读取，不读全表总数。
 */
class AppearIndexProviderTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
    }

    private fun profile(id: String, name: String) = PersonProfile(
        personId = id,
        name = name,
        nationality = "合成国",
        identity = "合成身份",
        biography = "合成小传",
        notableEvent = "合成事迹",
        source = PersonSource.Classic("《合成典籍·合成列传》"),
        tier = ConfidenceTier.L1,
    )

    private fun record(
        personId: String,
        bookId: String,
        chapterId: String,
        order: Int,
        title: String,
        line: String,
    ) {
        PersonDirectory.recordAppearance(
            AppearanceRecord(
                personId = personId,
                bookId = bookId,
                chapterId = chapterId,
                order = order,
                chapterTitle = title,
                line = line,
                eventTime = null,
            ),
        )
    }

    // ---------- 1. 命中：按当前书过滤，首末两条成对返回 ----------

    @Test
    fun `命中 按当前书过滤 首末出场记录成对返回`() {
        PersonDirectory.register(listOf(profile("w06:ai-a1", "出场甲")))
        record("w06:ai-a1", "w06-ai-book1", "ch1", 0, "卷一", "初登场段")
        record("w06:ai-a1", "w06-ai-book1", "ch3", 2, "卷三", "末次段落")
        record("w06:ai-a1", "w06-ai-book2", "ch1", 1, "卷二", "跨书段落")
        ContextAnchor.bookId = "w06-ai-book1"

        val result = AppearIndexProvider.resolve("出场甲", ContextAnchor)
        assertTrue("当前书有记录应为 Hit", result is AppearIndexResult.Hit)
        val hit = result as AppearIndexResult.Hit

        assertEquals(2, hit.records.size)
        assertEquals(0, hit.first.order)
        assertEquals("初登场段", hit.first.line)
        assertEquals(2, hit.last.order)
        assertEquals("末次段落", hit.last.line)

        val bubble = AppearIndexProvider.query("出场甲", ContextAnchor)
        assertNotNull(bubble)
        assertEquals("出场甲 · 首末出场", bubble!!.headline)
        assertTrue(bubble.body.contains("首次"))
        assertTrue(bubble.body.contains("末次"))
    }

    // ---------- 2. 作品未索引：当前书无该人物出场记录 ----------

    @Test
    fun `当前书无出场记录 返回 BookNotIndexed 气泡明示未索引`() {
        PersonDirectory.register(listOf(profile("w06:ai-b1", "出场乙")))
        record("w06:ai-b1", "w06-ai-book1", "ch1", 0, "卷一", "段落")
        ContextAnchor.bookId = "w06-ai-nobook"

        val result = AppearIndexProvider.resolve("出场乙", ContextAnchor)
        assertTrue("当前书未索引应为 BookNotIndexed", result is AppearIndexResult.BookNotIndexed)

        val bubble = AppearIndexProvider.query("出场乙", ContextAnchor)
        assertNotNull(bubble)
        assertTrue(bubble!!.body.contains("未建立出场索引"))
        assertFalse("未索引不开放联网入口", bubble.allowWebSearch)
    }

    // ---------- 3. 边界：章序为 0 的首条记录仍可命中，不判位置缺失 ----------

    @Test
    fun `章序为 0 的首条记录仍命中 不作为位置缺失`() {
        PersonDirectory.register(listOf(profile("w06:ai-c1", "出场丙")))
        record("w06:ai-c1", "w06-ai-book3", "ch1", 0, "卷一", "开篇首段")
        ContextAnchor.bookId = "w06-ai-book3"

        val result = AppearIndexProvider.resolve("出场丙", ContextAnchor)
        val hit = result as AppearIndexResult.Hit
        assertEquals(0, hit.first.order)
        assertEquals("开篇首段", hit.first.line)
        assertEquals(hit.first.personId, hit.last.personId)
    }

    // ---------- 4. 位置缺失：行摘要不可用，无法定位首末位置 ----------

    @Test
    fun `行摘要缺失 返回 PositionMissing 不补章名行序`() {
        PersonDirectory.register(listOf(profile("w06:ai-d1", "出场丁")))
        record("w06:ai-d1", "w06-ai-book4", "ch1", 0, "卷一", "")
        ContextAnchor.bookId = "w06-ai-book4"

        val result = AppearIndexProvider.resolve("出场丁", ContextAnchor)
        assertTrue("行摘要缺失应为 PositionMissing", result is AppearIndexResult.PositionMissing)

        val bubble = AppearIndexProvider.query("出场丁", ContextAnchor)
        assertNotNull(bubble)
        assertTrue(bubble!!.body.contains("位置缺失"))
    }

    // ---------- 5. 跨作品同名：两名同名人且锚点未锁定作品 ----------

    @Test
    fun `跨作品同名且锚点书空 返回 AmbiguousCrossBook 候选全列`() {
        PersonDirectory.register(
            listOf(
                profile("w06:ai-e1", "同名出场"),
                profile("w06:ai-e2", "同名出场"),
            ),
        )
        record("w06:ai-e1", "w06-ai-book5", "ch1", 0, "卷一", "甲书段落")
        record("w06:ai-e2", "w06-ai-book6", "ch1", 0, "卷一", "乙书段落")
        ContextAnchor.bookId = ""

        val result = AppearIndexProvider.resolve("同名出场", ContextAnchor)
        assertTrue("跨作品同名应为 AmbiguousCrossBook", result is AppearIndexResult.AmbiguousCrossBook)
        val ambiguous = result as AppearIndexResult.AmbiguousCrossBook
        assertEquals(2, ambiguous.candidates.size)

        val bubble = AppearIndexProvider.query("同名出场", ContextAnchor)
        assertNotNull(bubble)
        // 跨作品同名标记落在 headline；body 列同名条目与涉及作品清单。
        assertTrue(bubble!!.headline.contains("跨作品同名"))
        assertEquals(2, bubble.candidates.size)
    }

    // ---------- 6. 锚点书空但单档案记录散布多书：跨作品歧义分支 ----------

    @Test
    fun `锚点书空记录散布多书 返回 AmbiguousCrossBook 列涉及作品`() {
        PersonDirectory.register(listOf(profile("w06:ai-f1", "出场戊")))
        record("w06:ai-f1", "w06-ai-book7", "ch1", 0, "卷一", "甲书段")
        record("w06:ai-f1", "w06-ai-book8", "ch2", 1, "卷二", "乙书段")
        ContextAnchor.bookId = ""

        val result = AppearIndexProvider.resolve("出场戊", ContextAnchor)
        assertTrue("多书散布且未锁作品应为 AmbiguousCrossBook", result is AppearIndexResult.AmbiguousCrossBook)
        val ambiguous = result as AppearIndexResult.AmbiguousCrossBook
        assertEquals(2, ambiguous.books.size)
        assertTrue(ambiguous.books.contains("w06-ai-book7"))
        assertTrue(ambiguous.books.contains("w06-ai-book8"))
    }

    // ---------- 7. 边界：人物在档但全表无出场记录 → 作品未索引 ----------

    @Test
    fun `全表无出场记录 返回 BookNotIndexed 不编首末位置`() {
        PersonDirectory.register(listOf(profile("w06:ai-g1", "出场己")))

        val result = AppearIndexProvider.resolve("出场己", ContextAnchor)
        assertTrue("全表无记录应为 BookNotIndexed", result is AppearIndexResult.BookNotIndexed)

        val bubble = AppearIndexProvider.query("出场己", ContextAnchor)
        assertNotNull(bubble)
        assertTrue(bubble!!.body.contains("未建立出场索引"))
        assertNull(AppearIndexProvider.query("w06:ai-无人", ContextAnchor))
    }
}
