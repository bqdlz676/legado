package io.legado.app.core.a2.topic2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 专题聚合纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按主题归并、组内权重降序与标识升序稳定排序、脏条目剔除、
 * 去重合并权重与备注口径、同名消歧唯一命中 / 并列 / 落空三态。非法类用例断言
 * 「不抛异常且落到 Invalid 或 Clamped」。每条标注改坏哪条规则会让它红。
 */
class Topic2BatchTest {

    private fun item(id: String, topic: String, weight: Int, note: String = "") =
        TopicGrouper.TopicItem(id = id, topic = topic, weight = weight, note = note)

    @Test
    fun `①条目按主题归并到不同分组`() {
        // 红点：分组键选错，两条同主题被拆开，断言会红。
        val items = listOf(
            item("a1", "spring", 3),
            item("b1", "autumn", 2),
            item("a2", "spring", 5),
        )
        val outcome = TopicGrouper.group(items)
        assertTrue(outcome is TopicGrouper.GroupOutcome.Assumed)
        val groups = (outcome as TopicGrouper.GroupOutcome.Assumed).groups
        assertEquals(2, groups.size)
    }

    @Test
    fun `②组内按权重降序排列`() {
        // 红点：排序方向反了，首条不是最重条目，断言会红。
        val items = listOf(item("a", "t", 1), item("b", "t", 9), item("c", "t", 5))
        val outcome = TopicGrouper.group(items)
        val groups = (outcome as TopicGrouper.GroupOutcome.Assumed).groups
        assertEquals("b", groups.first().first().id)
        assertEquals(9, groups.first().first().weight)
    }

    @Test
    fun `③同权重按标识升序稳定排序`() {
        // 红点：同权重次序没按 id 升序，断言会红。
        val items = listOf(item("z", "t", 4), item("a", "t", 4), item("m", "t", 4))
        val sorted = TopicGrouper.stableSort(items)
        assertEquals(listOf("a", "m", "z"), sorted.map { it.id })
    }

    @Test
    fun `④空条目表返回 Invalid 兜底空表`() {
        // 红点：空表走进分组循环出空组，断言会红。
        val outcome = TopicGrouper.group(emptyList())
        assertTrue(outcome is TopicGrouper.GroupOutcome.Invalid)
        assertTrue((outcome as TopicGrouper.GroupOutcome.Invalid).fallback.isEmpty())
    }

    @Test
    fun `⑤全部条目缺标识或主题返回 Invalid`() {
        // 红点：全脏条目仍产出空分组，断言会红。
        val dirty = listOf(item("", "t", 1), item("x", "", 2))
        val outcome = TopicGrouper.group(dirty)
        assertTrue(outcome is TopicGrouper.GroupOutcome.Invalid)
    }

    @Test
    fun `⑥部分脏条目被剔除且回执 Clamped 带剔条数`() {
        // 红点：脏条目未剔除，或剔条数没进回执，断言会红。
        val items = listOf(
            item("a", "t", 3),
            item("", "t", 2),
            item("b", "", 1),
        )
        val outcome = TopicGrouper.group(items)
        assertTrue(outcome is TopicGrouper.GroupOutcome.Clamped)
        assertEquals(2, (outcome as TopicGrouper.GroupOutcome.Clamped).droppedCount)
    }

    @Test
    fun `⑦合并重复条目权重相加备注并集`() {
        // 红点：合并不加权重，或备注覆盖丢失，断言会红。
        val left = item("x", "t", 4, "左注")
        val right = item("y", "t", 6, "右注")
        val merged = TopicGrouper.mergeDuplicates(left, right)
        assertEquals(10, merged.weight)
        assertEquals("左注；右注", merged.note)
        assertEquals("y", merged.id)
    }

    @Test
    fun `⑧代表项取各分组首条`() {
        // 红点：代表项漏取或取错分组，断言会红。
        val groups = listOf(
            listOf(item("a", "t", 1)),
            listOf(item("b", "u", 2), item("c", "u", 3)),
        )
        val reps = TopicGrouper.representatives(groups)
        assertEquals(2, reps.size)
        assertEquals("a", reps.first().id)
    }

    @Test
    fun `⑨覆盖率按有效条目占比计算`() {
        // 红点：覆盖率分母 / 分子口径错，断言会红。
        val items = listOf(item("a", "t", 1), item("", "t", 2), item("b", "u", 3))
        assertEquals(2.0 / 3.0, TopicGrouper.coverageRatio(items), 1e-9)
        assertEquals(0.0, TopicGrouper.coverageRatio(emptyList()), 1e-9)
    }

    @Test
    fun `⑩消歧唯一命中返回 Assumed`() {
        // 红点：唯一命中被判并列，断言会红。
        val candidates = listOf(
            AliasDisambiguator.Candidate("李白", "tang", "ref-1"),
            AliasDisambiguator.Candidate("杜甫", "tang", "ref-2"),
        )
        val outcome = AliasDisambiguator.resolve("李白", candidates)
        assertTrue(outcome is AliasDisambiguator.DisambigOutcome.Assumed)
        assertEquals("ref-1", (outcome as AliasDisambiguator.DisambigOutcome.Assumed).winner.ref)
    }

    @Test
    fun `⑪同名并列返回 Clamped 带候选表`() {
        // 红点：并列被当成唯一命中，断言会红。
        val candidates = listOf(
            AliasDisambiguator.Candidate("王维", "tang", "ref-3"),
            AliasDisambiguator.Candidate("王维", "song", "ref-4"),
        )
        val outcome = AliasDisambiguator.resolve("王维", candidates)
        assertTrue(outcome is AliasDisambiguator.DisambigOutcome.Clamped)
        assertEquals(2, (outcome as AliasDisambiguator.DisambigOutcome.Clamped).tied.size)
    }

    @Test
    fun `⑫无匹配返回 Clamped 空表`() {
        // 红点：落空被误判非法，断言会红。
        val candidates = listOf(AliasDisambiguator.Candidate("韩愈", "tang", "ref-5"))
        val outcome = AliasDisambiguator.resolve("柳宗元", candidates)
        assertTrue(outcome is AliasDisambiguator.DisambigOutcome.Clamped)
        assertTrue((outcome as AliasDisambiguator.DisambigOutcome.Clamped).tied.isEmpty())
    }

    @Test
    fun `⑬空名称或空候选表返回 Invalid`() {
        // 红点：坏请求走进匹配分支穿出异常，断言会红。
        val byBlankName = AliasDisambiguator.resolve("  ", emptyList())
        assertTrue(byBlankName is AliasDisambiguator.DisambigOutcome.Invalid)
        val byEmptyCandidates = AliasDisambiguator.resolve("李白", emptyList())
        assertTrue(byEmptyCandidates is AliasDisambiguator.DisambigOutcome.Invalid)
    }

    @Test
    fun `⑭别名归一去空白转小写且同实体判定`() {
        // 红点：归一未去空白或未小写，同实体误判不重合，断言会红。
        assertEquals("libai", AliasDisambiguator.normalizeAlias("  LiBai "))
        val first = AliasDisambiguator.Candidate("李白", "tang", "ref-1")
        val second = AliasDisambiguator.Candidate("李白", "tang", "ref-1")
        val third = AliasDisambiguator.Candidate("杜甫", "tang", "ref-2")
        assertTrue(AliasDisambiguator.sameEntity(first, second))
        assertFalse(AliasDisambiguator.sameEntity(first, third))
    }

    @Test
    fun `⑮记录器按三态分桶归集`() {
        // 红点：归并 / 消歧回执混桶计数，快照各桶对不上，断言会红。
        val recorder = TopicGroupStats.Recorder()
        recorder.recordGroup(TopicGrouper.group(listOf(item("a", "t", 1))))
        recorder.recordGroup(TopicGrouper.group(emptyList()))
        recorder.recordMerge()
        val hit = AliasDisambiguator.resolve("李白", listOf(AliasDisambiguator.Candidate("李白", "tang", "r1")))
        recorder.recordDisambig(hit)
        val snapshot = recorder.snapshot()
        assertEquals(2, snapshot.groupCount)
        assertEquals(1, snapshot.mergedCount)
        assertEquals(1, snapshot.disambiguatedCount)
        assertEquals(1, snapshot.invalidCount)
        assertTrue(recorder.hasValidEntry())
    }
}
