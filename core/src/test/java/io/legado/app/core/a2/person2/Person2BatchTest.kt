package io.legado.app.core.a2.person2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物聚合纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按标识归并、别名并集、出场累加、稳定排序、脏条目剔除、
 * 同名消歧唯一命中 / 并列 / 失败三态。非法类用例断言「不抛异常且落到 Invalid 或
 * Clamped」。每条标注改坏哪条规则会让它红。
 */
class Person2BatchTest {

    private fun entry(id: String, name: String, appearances: Int, aliases: List<String> = emptyList(), faction: String = "") =
        PersonMerger.PersonEntry(id = id, name = name, aliases = aliases, appearances = appearances, faction = faction)

    @Test
    fun `①同标识条目别名取并集出场次数相加`() {
        // 红点：合并丢别名或不加出场，断言会红。
        val left = entry("p1", "林冲", 3, listOf("豹子头"))
        val right = entry("p1", "林冲", 5, listOf("林教头"))
        val merged = PersonMerger.mergeDuplicates(left, right)
        assertEquals(8, merged.appearances)
        assertEquals(listOf("豹子头", "林教头"), merged.aliases)
    }

    @Test
    fun `②归并结果按出场次数降序`() {
        // 红点：排序方向反了，首条不是出场最多者，断言会红。
        val items = listOf(entry("a", "宋江", 2), entry("b", "李逵", 9), entry("c", "吴用", 5))
        val outcome = PersonMerger.merge(items)
        val merged = (outcome as PersonMerger.MergeOutcome.Assumed).merged
        assertEquals("李逵", merged.first().name)
        assertEquals(9, merged.first().appearances)
    }

    @Test
    fun `③同出场按姓名升序稳定排序`() {
        // 红点：同出场次序没按姓名升序，断言会红。
        val items = listOf(entry("z", "赵云", 4), entry("a", "阿斗", 4), entry("m", "马超", 4))
        val sorted = PersonMerger.stableSort(items)
        // core 层排序按 Unicode 码点序（不引拼音字典，对齐 MultiKeySorter / ShelfOrderPolicy 口径）：
        // 赵 U+8D75 < 阿 U+963F < 马 U+9A6C。
        assertEquals(listOf("赵云", "阿斗", "马超"), sorted.map { it.name })
    }

    @Test
    fun `④空条目表返回 Invalid 兜底空表`() {
        // 红点：空表走进归并循环出空组，断言会红。
        val outcome = PersonMerger.merge(emptyList())
        assertTrue(outcome is PersonMerger.MergeOutcome.Invalid)
        assertTrue((outcome as PersonMerger.MergeOutcome.Invalid).fallback.isEmpty())
    }

    @Test
    fun `⑤全部条目缺标识或姓名返回 Invalid`() {
        // 红点：全脏条目仍产出空分组，断言会红。
        val dirty = listOf(entry("", "武松", 1), entry("x", "", 2))
        val outcome = PersonMerger.merge(dirty)
        assertTrue(outcome is PersonMerger.MergeOutcome.Invalid)
    }

    @Test
    fun `⑥部分脏条目被剔除且回执 Clamped 带剔条数`() {
        // 红点：脏条目未剔除，或剔条数没进回执，断言会红。
        val items = listOf(entry("a", "鲁智深", 3), entry("", "武松", 2), entry("b", "", 1))
        val outcome = PersonMerger.merge(items)
        assertTrue(outcome is PersonMerger.MergeOutcome.Clamped)
        assertEquals(2, (outcome as PersonMerger.MergeOutcome.Clamped).droppedCount)
    }

    @Test
    fun `⑦合并阵营保留出场较多一方`() {
        // 红点：阵营被低出场方覆盖，断言会红。
        val left = entry("p2", "曹操", 4, faction = "魏")
        val right = entry("p2", "曹操", 9, faction = "汉")
        val merged = PersonMerger.mergeDuplicates(left, right)
        assertEquals("汉", merged.faction)
    }

    @Test
    fun `⑧代表人物取出场最高者空表返回 null`() {
        // 红点：空表猜人物，或代表项取错，断言会红。
        val items = listOf(entry("a", "宋江", 2), entry("b", "李逵", 9))
        assertEquals("李逵", PersonMerger.topCharacter(items)?.name)
        assertNull(PersonMerger.topCharacter(emptyList()))
    }

    @Test
    fun `⑨出场总人次求和且负数不计`() {
        // 红点：负数被累加，或分母口径错，断言会红。
        val items = listOf(entry("a", "甲", 3), entry("b", "乙", -2), entry("c", "丙", 5))
        assertEquals(8, PersonMerger.totalAppearances(items))
        assertEquals(0, PersonMerger.totalAppearances(emptyList()))
    }

    @Test
    fun `⑩消歧唯一命中返回 Assumed`() {
        // 红点：唯一命中被判并列，断言会红。
        val candidates = listOf(
            PersonNameResolver.NamedPerson("李白", "n1", ""),
            PersonNameResolver.NamedPerson("杜甫", "n2", ""),
        )
        val outcome = PersonNameResolver.resolve("李白", candidates)
        assertTrue(outcome is PersonNameResolver.ResolveOutcome.Assumed)
        assertEquals("n1", (outcome as PersonNameResolver.ResolveOutcome.Assumed).winner.id)
    }

    @Test
    fun `⑪同名并列返回 Clamped 带候选表`() {
        // 红点：并列被当成唯一命中，断言会红。
        val candidates = listOf(
            PersonNameResolver.NamedPerson("王维", "n3", ""),
            PersonNameResolver.NamedPerson("王维", "n4", ""),
        )
        val outcome = PersonNameResolver.resolve("王维", candidates)
        assertTrue(outcome is PersonNameResolver.ResolveOutcome.Clamped)
        assertEquals(2, (outcome as PersonNameResolver.ResolveOutcome.Clamped).tied.size)
    }

    @Test
    fun `⑫无匹配返回 Invalid 显式失败态`() {
        // 红点：落空被误判并列，断言会红。
        val candidates = listOf(PersonNameResolver.NamedPerson("韩愈", "n5", ""))
        val outcome = PersonNameResolver.resolve("柳宗元", candidates)
        assertTrue(outcome is PersonNameResolver.ResolveOutcome.Invalid)
        assertEquals("no-match", (outcome as PersonNameResolver.ResolveOutcome.Invalid).field)
    }

    @Test
    fun `⑬空名称或空候选表返回 Invalid 不抛异常`() {
        // 红点：坏请求走进匹配分支穿出异常，断言会红。
        val byBlankName = PersonNameResolver.resolve("  ", emptyList())
        assertTrue(byBlankName is PersonNameResolver.ResolveOutcome.Invalid)
        val byEmptyCandidates = PersonNameResolver.resolve("李白", emptyList())
        assertTrue(byEmptyCandidates is PersonNameResolver.ResolveOutcome.Invalid)
    }

    @Test
    fun `⑭姓名归一去空白转小写且同人物判定`() {
        // 红点：归一未去空白或未小写，同人物误判不重合，断言会红。
        assertEquals("libai", PersonNameResolver.normalizeName("  LiBai "))
        val first = PersonNameResolver.NamedPerson("林冲", "p1", "")
        val second = PersonNameResolver.NamedPerson("林冲", "p1", "")
        val third = PersonNameResolver.NamedPerson("鲁智深", "p2", "")
        assertTrue(PersonNameResolver.samePerson(first, second))
        assertFalse(PersonNameResolver.samePerson(first, third))
    }

    @Test
    fun `⑮记录器按三态分桶归集`() {
        // 红点：归并 / 消歧回执混桶计数，快照各桶对不上，断言会红。
        val recorder = PersonAggregateStats.Recorder()
        recorder.recordMerge(PersonMerger.merge(listOf(entry("a", "宋江", 2))))
        recorder.recordMerge(PersonMerger.merge(emptyList()))
        recorder.recordAppearances(7)
        val hit = PersonNameResolver.resolve("李白", listOf(PersonNameResolver.NamedPerson("李白", "n1", "")))
        recorder.recordResolve(hit)
        val snapshot = recorder.snapshot()
        assertEquals(2, snapshot.mergeCount)
        assertEquals(1, snapshot.entryCount)
        assertEquals(1, snapshot.resolvedCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(7, snapshot.appearanceTotal)
        assertTrue(recorder.hasValidEntry())
    }
}
