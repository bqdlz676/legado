package io.legado.app.core.notes.tag.index

import io.legado.app.core.notes.tag.model.TagSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 索引层单测：稳定笔记键、倒排快查、两套索引归并计数相加、词云字号档阈值含等号、
 * 零次不出、统计空集兜底不除零。纯 JVM 夹具，只用 org.junit。
 */
class TagIndexTest {

    private fun record(key: String, vararg raw: String): Pair<String, TagSet> =
        key to TagSet.of(raw.toList())

    /** ① 稳定键拼装：章:起:止:摘录，可复现对账。 */
    @Test
    fun `note key is stable colon joined`() {
        assertEquals("0:3:5:文", TagIndex.keyOf(0, 3, 5, "文"))
        assertEquals("1:0:4:段", TagIndex.keyOf(1, 0, 4, "段"))
    }

    /** ② 倒排构建：标签名下挂命中的笔记键，同键重复只留一件。 */
    @Test
    fun `inverted index maps tag to note keys`() {
        val index = TagIndex.build(
            listOf(
                record("0:0:2:甲", "楚辞", "诗经"),
                record("0:3:5:乙", "楚辞"),
            )
        )
        assertEquals(listOf("0:0:2:甲", "0:3:5:乙"), index.lookup("楚辞"))
        assertEquals(listOf("0:0:2:甲"), index.lookup("诗经"))
    }

    /** ③ 未收录标签查不到：返回空表，不返回 null。 */
    @Test
    fun `lookup absent tag returns empty list`() {
        val index = TagIndex.build(listOf(record("0:0:2:甲", "楚辞")))
        assertTrue(index.lookup("尚书").isEmpty())
        assertTrue(TagIndex.Empty.lookup("楚辞").isEmpty())
    }

    /** ④ 索引合并：同名归并，计数按两套相加。 */
    @Test
    fun `merge sums counts for shared tag`() {
        val a = TagIndex.build(listOf(record("k1", "楚辞"), record("k2", "楚辞")))
        val b = TagIndex.build(listOf(record("k3", "楚辞")))
        val merged = TagMerge.merge(a, b)
        val entry = merged.entryFor(io.legado.app.core.notes.tag.model.NoteTag.normalize("楚辞"))
        assertEquals(3, entry?.count)
    }

    /** ⑤ 合并：键列表取并集去重，先 A 后 B。 */
    @Test
    fun `merge unions note keys without duplicate`() {
        val a = TagIndex.build(listOf(record("k1", "楚辞")))
        val b = TagIndex.build(listOf(record("k1", "楚辞"), record("k2", "楚辞")))
        val merged = TagMerge.merge(a, b)
        val entry = merged.entries.values.first()
        assertEquals(listOf("k1", "k2"), entry.keys)
    }

    /** ⑥ 合并：只在一侧出现的标签整条保留。 */
    @Test
    fun `merge keeps tags unique to either side`() {
        val a = TagIndex.build(listOf(record("k1", "楚辞")))
        val b = TagIndex.build(listOf(record("k2", "尚书")))
        val merged = TagMerge.merge(a, b)
        assertEquals(2, merged.tagCount)
        assertTrue(merged.lookup("尚书").contains("k2"))
    }

    /** ⑦ 字号档阈值含等号：40 落 4、39 落 3；10 落 2、9 落 1；80 落 5、20 落 3。 */
    @Test
    fun `cloud tier boundaries inclusive`() {
        assertEquals(5, TagCloud.tier(80))
        assertEquals(4, TagCloud.tier(40))
        assertEquals(3, TagCloud.tier(20))
        assertEquals(2, TagCloud.tier(10))
        assertEquals(1, TagCloud.tier(9))
        assertEquals(3, TagCloud.tier(39))
        assertEquals(4, TagCloud.tier(41))
    }

    /** ⑧ 次数为 0 不出词云；正数按档出条目。 */
    @Test
    fun `zero count excluded from cloud`() {
        val index = TagIndex(
            mapOf(
                "zero" to IndexEntry(emptyList(), 0),
                "one" to IndexEntry(listOf("k1"), 1),
            )
        )
        val cloud = TagCloud.of(index)
        assertEquals(1, cloud.size)
        assertEquals("one", cloud[0].tag)
        assertEquals(1, cloud[0].tier)
    }

    /** ⑨ 统计空集兜底：全零、均值 0.0，不除零。 */
    @Test
    fun `stats empty set divides back to zero`() {
        val stats = TagStats.summarize(emptyList())
        assertEquals(0, stats.tagTotal)
        assertEquals(0, stats.coveredNotes)
        assertEquals(0, stats.minTagsPerNote)
        assertEquals(0, stats.maxTagsPerNote)
        assertEquals(0.0, stats.averagePerNote, 1e-9)
        assertTrue(stats.isEmpty)
    }

    /** ⑩ 标签总数跨笔记按归并键去重。 */
    @Test
    fun `stats tag total distinct across notes`() {
        val stats = TagStats.summarize(
            listOf(
                record("k1", "楚辞", "诗经"),
                record("k2", "楚辞"),
            )
        )
        assertEquals(2, stats.tagTotal)
    }

    /** ⑪ 覆盖笔记只计带标签的；空标签集合不计入覆盖。 */
    @Test
    fun `stats covered notes excludes empty tag sets`() {
        val stats = TagStats.summarize(
            listOf(
                record("k1", "楚辞"),
                record("k2"),
                record("k3", "诗经"),
            )
        )
        assertEquals(2, stats.coveredNotes)
    }

    /** ⑫ 单笔记标签数最值与均值：2 与 1，均值 1.5。 */
    @Test
    fun `stats min max and average per note`() {
        val stats = TagStats.summarize(
            listOf(
                record("k1", "楚辞", "诗经"),
                record("k2", "楚辞"),
            )
        )
        assertEquals(2, stats.maxTagsPerNote)
        assertEquals(1, stats.minTagsPerNote)
        assertEquals(1.5, stats.averagePerNote, 1e-9)
    }
}
