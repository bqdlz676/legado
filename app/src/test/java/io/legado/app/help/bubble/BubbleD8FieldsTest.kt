package io.legado.app.help.bubble

import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.ConfidenceTier
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * D8 三字段 + 年号对照时间轴挂载验收（问题清单 D8：同场人物 / 常见词前缀 / 首末次出场；
 * 缺项清单 :29 年号气泡对照时间轴）。
 *
 * 覆盖：
 *  1. 同场人物名单落到 [BubbleContent.coPresence]；
 *  2. 首末次出场摘要落到 [BubbleContent.appearance]；
 *  3. 指称回指词条落到 [BubbleContent.prefix]；
 *  4. 人名主气泡经两个独立槽位解析器挂带上同场名单与首末出场；
 *  5. 年号气泡挂带 [BubbleContent.timeline] 对照快照。
 *
 * 隔离口径：人物档案表 / 出场表为单例内存态；每用例用独立 `d8:*` / `d8-book-*` 前缀，
 * 断言按前缀读取，不读全表总数。
 */
class BubbleD8FieldsTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
        CoPresenceProvider.clearRoster()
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

    // ---------- 1. 同场人物名单挂到气泡 coPresence ----------

    @Test
    fun `同场人物气泡 coPresence 带名册内他人 本人剔除`() {
        PersonDirectory.register(
            listOf(
                profile("d8:p-a1", "同场甲"),
                profile("d8:p-a2", "同场乙"),
            ),
        )
        CoPresenceProvider.bindRoster(listOf("同场甲", "同场乙"))

        val bubble = CoPresenceProvider.query("同场甲", ContextAnchor)
        assertNotNull(bubble)
        assertEquals(1, bubble!!.coPresence.size)
        assertEquals("同场乙", bubble.coPresence.first().display)
        assertNull("同场名单不夹带首末出场字段", bubble.appearance)
        assertNull("同场名单不夹带前缀回指字段", bubble.prefix)
    }

    // ---------- 2. 首末次出场摘要挂到气泡 appearance ----------

    @Test
    fun `首末出场气泡 appearance 带首末标签与段数书数`() {
        PersonDirectory.register(listOf(profile("d8:p-b1", "出场甲")))
        record("d8:p-b1", "d8-book-1", "ch1", 0, "卷一", "首次段落")
        record("d8:p-b1", "d8-book-1", "ch2", 2, "卷三", "末次段落")
        ContextAnchor.bookId = "d8-book-1"

        val bubble = AppearIndexProvider.query("出场甲", ContextAnchor)
        assertNotNull(bubble)
        val appearance = bubble!!.appearance
        assertNotNull(appearance)
        assertEquals(2, appearance!!.recordCount)
        assertEquals(1, appearance.bookCount)
        assertTrue(appearance.firstLabel.contains("卷一"))
        assertTrue(appearance.lastLabel.contains("卷三"))
        assertEquals(emptyList<CoPresentPerson>(), bubble.coPresence)
    }

    // ---------- 3. 指称回指词条挂到气泡 prefix ----------

    @Test
    fun `前缀回指气泡 prefix 携带锁定历史词条`() {
        val pool = listOf(PrefixEntry(query = "论语", display = "论语（典籍）", kind = BubbleKind.ALLUSION))
        val result = CommonPrefixProvider.resolve("上一句的论语", pool)
        assertTrue(result is PrefixResolveResult.Matched)

        val bubble = matchedContent(result as PrefixResolveResult.Matched)
        assertEquals(BubbleKind.ALLUSION, bubble.kind)
        assertNotNull(bubble.prefix)
        assertEquals("论语", bubble.prefix!!.query)
        assertEquals("论语（典籍）", bubble.prefix.display)
        assertTrue(bubble.body.contains("回指"))
    }

    // ---------- 4. 人名主气泡挂带同场名单 + 首末出场 ----------

    @Test
    fun `人名气泡 coPresence 与 appearance 同时挂带 边界回退空值`() {
        PersonDirectory.register(
            listOf(
                profile("d8:p-c1", "附场甲"),
                profile("d8:p-c2", "附场乙"),
            ),
        )
        CoPresenceProvider.bindRoster(listOf("附场甲", "附场乙"))
        record("d8:p-c1", "d8-book-2", "ch1", 0, "卷一", "附场甲首段")
        ContextAnchor.bookId = "d8-book-2"

        val bubble = PersonProvider.query("附场甲", ContextAnchor)
        assertNotNull(bubble)

        assertEquals(1, bubble!!.coPresence.size)
        assertEquals("附场乙", bubble.coPresence.first().display)

        val appearance = bubble.appearance
        assertNotNull(appearance)
        assertEquals(1, appearance!!.recordCount)
        assertTrue(appearance.firstLabel.contains("卷一"))
    }

    @Test
    fun `人名气泡 名册未注入且出场表未索引 附加字段回退空值`() {
        PersonDirectory.register(listOf(profile("d8:p-d1", "独行甲")))

        val bubble = PersonProvider.query("独行甲", ContextAnchor)
        assertNotNull(bubble)
        assertEquals(emptyList<CoPresentPerson>(), bubble!!.coPresence)
        assertNull(bubble.appearance)
    }

    // ---------- 5. 年号气泡挂带对照时间轴快照 ----------

    @Test
    fun `年号气泡 timeline 携带前722 多政权对照与己未干支`() {
        val bubble = DateProvider.query("鲁隐公元年", ContextAnchor)
        assertNotNull(bubble)
        val timeline = bubble!!.timeline
        assertNotNull(timeline)
        assertEquals(-722, timeline!!.year)
        assertEquals("己未", timeline.ganzhi)

        val lu = timeline.entries.firstOrNull { it.state == "鲁" }
        val zhou = timeline.entries.firstOrNull { it.state == "周" }
        val zheng = timeline.entries.firstOrNull { it.state == "郑" }
        assertNotNull(lu)
        assertNotNull(zhou)
        assertNotNull(zheng)
        assertEquals(1, lu!!.nth)
        assertEquals(49, zhou!!.nth)
        assertEquals(22, zheng!!.nth)
    }
}
