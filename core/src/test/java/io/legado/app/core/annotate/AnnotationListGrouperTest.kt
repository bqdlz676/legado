package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationListState.AnnotationEntry
import io.legado.app.core.annotate.AnnotationListState.AnnotationGroup
import io.legado.app.core.annotate.AnnotationListState.AnnotationTier
import io.legado.app.core.annotate.AnnotationListState.GroupKey
import io.legado.app.core.annotate.AnnotationListState.ListState
import io.legado.app.core.annotate.AnnotationListState.MAX_ENTRY_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationListGrouper] 列表分组与排序单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：章节 / 作者 / 不分组三键建组，组内时间升序、同时间按标识字典序，
 * 组间章节下标 / 作者字典序，花名册空组过滤计数，脏字段整批拒绝带条目 id，超上限截断标
 * capped，同输入幂等稳定；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationListGrouperTest {

    /** 夹具快捷构造条目；默认第 0 章、作者「砚秋」、创建时刻 1000ms、普通档。 */
    private fun entry(
        id: String,
        chapterIndex: Int = 0,
        author: String = "砚秋",
        createdAt: Long = 1000L,
        tier: AnnotationTier = AnnotationTier.Normal,
    ): AnnotationEntry = AnnotationEntry(
        id = id,
        chapterIndex = chapterIndex,
        author = author,
        createdAt = createdAt,
        tier = tier,
    )

    /** 取已分组结果的展示组清单；非已分组态直接判红。 */
    private fun groupedGroups(state: ListState): List<AnnotationGroup> = when (state) {
        is ListState.Grouped -> state.groups
        is ListState.EmptyGroupsFiltered -> state.groups
        else -> error("期望已分组态，实际 $state")
    }

    @Test
    fun `按章节分组同章条目进同一组`() {
        // 红点：章节键未参与归并、或同章被拆成多组，组数 / 成员断言会红。
        val entries = listOf(
            entry("c0-1", chapterIndex = 0),
            entry("c0-2", chapterIndex = 0),
            entry("c1-1", chapterIndex = 1),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val groups = groupedGroups(state)
        assertEquals(2, groups.size)
        assertEquals(2, groups.first { it.chapterIndex == 0 }.memberCount)
        assertEquals(1, groups.first { it.chapterIndex == 1 }.memberCount)
    }

    @Test
    fun `按作者分组同人条目进同一组`() {
        // 红点：作者键未参与归并、或同人被拆多组，组数 / 成员断言会红。
        val entries = listOf(
            entry("y1", author = "砚秋"),
            entry("y2", author = "砚秋"),
            entry("s1", author = "松云"),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByAuthor)
        val groups = groupedGroups(state)
        assertEquals(2, groups.size)
        assertEquals(2, groups.first { it.author == "砚秋" }.memberCount)
        assertEquals(1, groups.first { it.author == "松云" }.memberCount)
    }

    @Test
    fun `不分组全部条目进单一线性组`() {
        // 红点：不分组被按章节 / 作者拆组，或组清单多于一条，组数断言会红。
        val entries = listOf(
            entry("a", chapterIndex = 2, author = "松云"),
            entry("b", chapterIndex = 0, author = "砚秋"),
            entry("c", chapterIndex = 5, author = "白露"),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.None)
        val groups = groupedGroups(state)
        assertEquals(1, groups.size)
        assertEquals("全部批注", groups.single().label)
        assertEquals(3, groups.single().memberCount)
    }

    @Test
    fun `组内按创建时间升序排`() {
        // 红点：时间键未参与组内定序，或方向取反，成员 id 次序断言会红。
        val entries = listOf(
            entry("late", createdAt = 3000L),
            entry("early", createdAt = 1000L),
            entry("mid", createdAt = 2000L),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val members = groupedGroups(state).single().members
        assertEquals(listOf("early", "mid", "late"), members.map { it.id })
    }

    @Test
    fun `同时间条目按标识字典序兜底`() {
        // 红点：同时间回退到输入原序或 hash 序，标识次序断言会红。
        val entries = listOf(
            entry("b", createdAt = 1000L),
            entry("a", createdAt = 1000L),
            entry("c", createdAt = 1000L),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val members = groupedGroups(state).single().members
        assertEquals(listOf("a", "b", "c"), members.map { it.id })
    }

    @Test
    fun `章节组间按章节下标升序`() {
        // 红点：组间按 hash 序或输入原序排，组标签次序断言会红。
        val entries = listOf(
            entry("ch2", chapterIndex = 2),
            entry("ch0", chapterIndex = 0),
            entry("ch1", chapterIndex = 1),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val labels = groupedGroups(state).map { it.label }
        assertEquals(listOf("章节 0", "章节 1", "章节 2"), labels)
    }

    @Test
    fun `作者组间按作者字典序升序`() {
        // 红点：作者组间未按字典序、或依赖 hash 序，组标签次序断言会红。
        val entries = listOf(
            entry("cara", author = "cara"),
            entry("anna", author = "anna"),
            entry("bob", author = "bob"),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByAuthor)
        val labels = groupedGroups(state).map { it.label }
        assertEquals(listOf("anna", "bob", "cara"), labels)
    }

    @Test
    fun `章节花名册空组被过滤并回报计数`() {
        // 红点：空组进展示清单、或被过滤组数漏报，状态类型 / 计数断言会红。
        val entries = listOf(
            entry("c0", chapterIndex = 0),
            entry("c1", chapterIndex = 1),
        )
        val state = AnnotationListGrouper.group(
            entries,
            GroupKey.ByChapter,
            expectedChapters = listOf(0, 1, 5),
        )
        val filtered = state as ListState.EmptyGroupsFiltered
        assertEquals(1, filtered.filteredEmptyGroupCount)
        assertEquals(2, filtered.groupCount)
        assertEquals(2, filtered.totalCount)
        assertEquals(listOf("章节 0", "章节 1"), filtered.groups.map { it.label })
    }

    @Test
    fun `作者花名册空组被过滤并回报计数`() {
        // 红点：作者空组未被计数，或陌生作者混进展示组，计数 / 标签断言会红。
        val entries = listOf(entry("y1", author = "砚秋"))
        val state = AnnotationListGrouper.group(
            entries,
            GroupKey.ByAuthor,
            expectedAuthors = listOf("砚秋", "松云", "陌生作者"),
        )
        val filtered = state as ListState.EmptyGroupsFiltered
        assertEquals(2, filtered.filteredEmptyGroupCount)
        assertEquals(1, filtered.groupCount)
        assertEquals(listOf("砚秋"), filtered.groups.map { it.label })
    }

    @Test
    fun `缺字段整批拒绝并报出全部脏条目标识`() {
        // 红点：脏条目被补默认值照常分组，或拒绝清单漏报 id，状态类型 / id 清单断言会红。
        val entries = listOf(
            entry("bad-ch", chapterIndex = -1),
            entry("bad-author", author = "  "),
            entry("bad-time", createdAt = 0L),
            entry("good", chapterIndex = 3, author = "松云", createdAt = 2000L),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val rejected = state as ListState.RejectedInvalidEntry
        assertEquals(
            listOf("bad-ch", "bad-author", "bad-time"),
            rejected.offendingIds,
        )
        assertTrue(rejected.reason.contains("整批拒绝"))
    }

    @Test
    fun `负章节拒绝原因点出章节值`() {
        // 红点：负章节被静默截断、或原因不带越界值，原因文案断言会红。
        val state = AnnotationListGrouper.group(
            listOf(entry("bad", chapterIndex = -3)),
            GroupKey.ByChapter,
        )
        val rejected = state as ListState.RejectedInvalidEntry
        assertTrue(rejected.reason.contains("-3"))
        assertEquals(listOf("bad"), rejected.offendingIds)
    }

    @Test
    fun `条目超上限截断并标注 capped 与截断条数`() {
        // 红点：超限被静默丢尾、或未标 capped / 漏报截断条数，总数 / 标志断言会红。
        val entries = (0..MAX_ENTRY_COUNT).map { index ->
            entry(id = "id-$index", chapterIndex = 0, createdAt = (index + 1).toLong())
        }
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val grouped = state as ListState.Grouped
        assertTrue(grouped.capped)
        assertEquals(1, grouped.droppedCount)
        assertEquals(MAX_ENTRY_COUNT, grouped.totalCount)
        assertEquals(MAX_ENTRY_COUNT, grouped.groups.single().memberCount)
    }

    @Test
    fun `截断保留前 N 条入参原序丢弃尾部`() {
        // 红点：截断保留了尾部条目、或按时间重排后截断，末条标识断言会红。
        val entries = (0..MAX_ENTRY_COUNT).map { index ->
            entry(id = "id-$index", chapterIndex = 0, createdAt = (index + 1).toLong())
        }
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val members = (state as ListState.Grouped).groups.single().members
        assertEquals("id-499", members.last().id)
        assertFalse(members.any { it.id == "id-500" })
    }

    @Test
    fun `同输入两次分组结果一致幂等`() {
        // 红点：两次调用次序漂移、或组清单不一致，深比较断言会红。
        val entries = listOf(
            entry("x1", chapterIndex = 1, author = "松云", createdAt = 300L),
            entry("x2", chapterIndex = 0, author = "砚秋", createdAt = 100L),
            entry("x3", chapterIndex = 1, author = "松云", createdAt = 200L),
        )
        val first = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val second = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        assertEquals(groupedGroups(first).map { it.members.map { m -> m.id } },
            groupedGroups(second).map { it.members.map { m -> m.id } })
    }

    @Test
    fun `空输入落空态不建组`() {
        // 红点：空列表被落已分组空组、或条目非法拒绝态，状态类型断言会红。
        val state = AnnotationListGrouper.group(emptyList(), GroupKey.ByChapter)
        assertTrue(state is ListState.Empty)
    }

    @Test
    fun `单条条目成单组单成员`() {
        // 红点：单条被拆组、或成员丢失，组数 / 成员断言会红。
        val state = AnnotationListGrouper.group(
            listOf(entry("only", chapterIndex = 4, author = "白露", createdAt = 800L)),
            GroupKey.ByChapter,
        )
        val grouped = state as ListState.Grouped
        assertEquals(1, grouped.groupCount)
        assertEquals(1, grouped.totalCount)
        assertEquals("only", grouped.groups.single().members.single().id)
    }

    @Test
    fun `同作者跨章节在章节分组下落入多个章节组`() {
        // 红点：章节分组把同人跨章并成一组，组数断言会红。
        val entries = listOf(
            entry("y-a", chapterIndex = 0, author = "砚秋"),
            entry("y-b", chapterIndex = 2, author = "砚秋"),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val groups = groupedGroups(state)
        assertEquals(2, groups.size)
        assertTrue(groups.all { it.author == null })
    }

    @Test
    fun `同时间同键次序不随输入原序漂移`() {
        // 红点：稳定排序失效，反转输入原序后成员次序不同，次序断言会红。
        val entries = listOf(
            entry("b", createdAt = 1000L),
            entry("a", createdAt = 1000L),
            entry("c", createdAt = 1000L),
        )
        val forward = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val reversed = AnnotationListGrouper.group(entries.reversed(), GroupKey.ByChapter)
        assertEquals(
            groupedGroups(forward).single().members.map { it.id },
            groupedGroups(reversed).single().members.map { it.id },
        )
    }

    @Test
    fun `未登记排序键识别码落非法拒绝`() {
        // 红点：未知键被猜默认值照常分组，状态类型 / 触发码断言会红。
        val state = AnnotationListGrouper.group(
            listOf(entry("a1")),
            GroupKey.ByChapter,
            sortKeyCode = "time-desc",
        )
        val rejected = state as ListState.RejectedInvalidSortKey
        assertEquals("time-desc", rejected.offendingCode)
        assertTrue(rejected.reason.contains("未登记"))
    }

    @Test
    fun `标识字典序键组内按 id 排平局按时间兜底`() {
        // 红点：IdAsc 键走错时间序，或平局兜底键失效，成员次序断言会红。
        val entries = listOf(
            entry("b", createdAt = 1000L),
            entry("a", createdAt = 3000L),
            entry("c", createdAt = 2000L),
        )
        val state = AnnotationListGrouper.group(
            entries,
            GroupKey.ByChapter,
            sortKeyCode = "id-asc",
        )
        val members = groupedGroups(state).single().members
        assertEquals(listOf("a", "b", "c"), members.map { it.id })
    }

    @Test
    fun `不分组忽略章节与作者花名册`() {
        // 红点：不分组态仍按花名册计空组，状态类型 / 计数断言会红。
        val entries = listOf(entry("a", chapterIndex = 0, author = "砚秋"))
        val state = AnnotationListGrouper.group(
            entries,
            GroupKey.None,
            expectedChapters = listOf(9),
            expectedAuthors = listOf("陌生"),
        )
        val grouped = state as ListState.Grouped
        assertEquals(1, grouped.groupCount)
        assertFalse(grouped.capped)
    }
}
