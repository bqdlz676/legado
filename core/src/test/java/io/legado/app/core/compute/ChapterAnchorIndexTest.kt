package io.legado.app.core.compute

import io.legado.app.core.compute.ChapterAnchorIndex.AnchorEntry
import io.legado.app.core.compute.ChapterAnchorIndex.CatalogRevision
import io.legado.app.core.compute.ChapterAnchorIndex.ChapterAnchorResult
import io.legado.app.core.compute.ChapterAnchorIndex.ChapterRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChapterAnchorIndex] 跨书章节锚点索引纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：标题精确 / 前缀模糊查、按锚反查、跨版本标题差异按锚对齐、
 * 增量并入不重建、同名超阈值歧义并列、锚重复 / 标题全空 / 卷次倒序整版拒绝、合并冲突
 * 留痕不覆盖、空目录数据不足、同输入确定性、序号严格单调。每条用例标注「改坏哪条生产
 * 规则会让它红」。
 */
class ChapterAnchorIndexTest {

    /** 构造单章记录（默认卷一）与目录版本；序号由调用方给出。 */
    private fun rec(title: String, volume: String? = "卷一", sequence: Int): ChapterRecord =
        ChapterRecord(title, volume, sequence)
    private fun rev(id: String, vararg records: ChapterRecord): CatalogRevision =
        CatalogRevision(id, records.asList())

    @Test
    fun `按标题精确查命中唯一章并回传稳定锚`() {
        // 红点：精确匹配被改成包含匹配，或命中条目锚丢失，本用例锚相等断言会红。
        val result = ChapterAnchorIndex.index(
            rev("srcA", rec("桃园结义", sequence = 0), rec("操起七星刀", sequence = 1)),
        )
        val found = ChapterAnchorIndex.findByTitle(result, "操起七星刀")
        assertTrue(found is ChapterAnchorResult.Indexed)
        val entry = (found as ChapterAnchorResult.Indexed).entries.single()
        assertEquals("卷一", entry.volume)
        assertEquals(1, entry.sequence)
        assertTrue(entry.anchor.isNotBlank())
    }

    @Test
    fun `前缀模糊查返回全部前缀命中条目`() {
        // 红点：前缀匹配被改成全等匹配，第二条「卷首·诗话二」应命中却落空，列表长度断言会红。
        val result = ChapterAnchorIndex.index(
            rev(
                "srcA",
                rec("卷首·诗话一", sequence = 0),
                rec("卷首·诗话二", sequence = 1),
                rec("正传·开篇", sequence = 2),
            ),
        )
        val found = ChapterAnchorIndex.findByPrefix(result, "卷首")
        assertTrue(found is ChapterAnchorResult.Indexed)
        val hits = (found as ChapterAnchorResult.Indexed).entries
        assertEquals(2, hits.size)
        assertEquals(1, hits[1].sequence)
    }

    @Test
    fun `按稳定锚反查定位卷次与序号位置`() {
        // 红点：锚生成规则漂移，反查找不回原章，或卷次 / 序号错位，相等断言会红。
        val result = ChapterAnchorIndex.index(
            rev("srcA", rec("初入大观园", volume = "卷三", sequence = 4)),
        )
        val indexed = result as ChapterAnchorResult.Indexed
        val anchor = indexed.entries.single().anchor
        val resolved = ChapterAnchorIndex.resolveAnchor(result, anchor)
        assertTrue(resolved is ChapterAnchorResult.Indexed)
        val entry = (resolved as ChapterAnchorResult.Indexed).entries.single()
        assertEquals("卷三", entry.volume)
        assertEquals(4, entry.sequence)
        assertEquals("初入大观园", entry.title)
    }

    @Test
    fun `跨版本标题差异按锚对齐为同一条目并双标题留痕`() {
        // 红点：对齐退化成按标题匹配，第二版新标题会另起一条；锚不等或 revisions 少一条即红。
        val first = ChapterAnchorIndex.index(
            rev("srcA", rec("桃园结义", sequence = 0)),
        )
        val merged = ChapterAnchorIndex.merge(
            first,
            rev("srcB", rec("桃园三结义", sequence = 0)),
        )
        assertTrue(merged is ChapterAnchorResult.Indexed)
        val entry = (merged as ChapterAnchorResult.Indexed).entries.single()
        val byAlias = ChapterAnchorIndex.findByTitle(merged, "桃园三结义")
        val aliasEntry = (byAlias as ChapterAnchorResult.Indexed).entries.single()
        assertEquals(entry.anchor, aliasEntry.anchor)
        assertEquals(2, entry.revisions.size)
        assertEquals("桃园结义", entry.revisions["srcA"])
        assertEquals("桃园三结义", entry.revisions["srcB"])
    }

    @Test
    fun `增量并入保留既有条目锚与留痕且追加新章`() {
        // 红点：并入走全量重建，既有条目锚被重排或首版标题留痕丢失，锚相等断言会红。
        val first = ChapterAnchorIndex.index(
            rev("srcA", rec("初章", sequence = 0), rec("次章", sequence = 1)),
        )
        val firstAnchor = (first as ChapterAnchorResult.Indexed).entries[0].anchor
        val merged = ChapterAnchorIndex.merge(
            first,
            rev("srcB", rec("末章", sequence = 2)),
        )
        assertTrue(merged is ChapterAnchorResult.Indexed)
        val entries = (merged as ChapterAnchorResult.Indexed).entries
        assertEquals(3, entries.size)
        assertEquals(firstAnchor, entries[0].anchor)
        assertEquals("初章", entries[0].title)
        assertEquals("末章", entries[2].title)
        assertEquals(listOf("srcA", "srcB"), merged.revisions)
    }

    @Test
    fun `同名章超阈值返回歧义态并列全部候选`() {
        // 红点：歧义闸被放宽成静默取首条，candidates 不足 4 条或类型不是 Ambiguous 即红。
        val result = ChapterAnchorIndex.index(
            rev(
                "srcA",
                rec("诗话", sequence = 0),
                rec("诗话", sequence = 1),
                rec("诗话", sequence = 2),
                rec("诗话", sequence = 3),
            ),
        )
        assertTrue(result is ChapterAnchorResult.Ambiguous)
        val candidates = (result as ChapterAnchorResult.Ambiguous).candidates
        assertEquals(4, candidates.size)
        assertEquals(3, candidates[3].sequence)
    }

    @Test
    fun `同卷同序号锚重复整版拒绝`() {
        // 红点：锚重复被放行成两条条目，结果类型不是 InsufficientData 即红。
        val result = ChapterAnchorIndex.index(
            rev(
                "srcA",
                rec("甲章", volume = "卷一", sequence = 0),
                rec("乙章", volume = "卷一", sequence = 0),
            ),
        )
        assertTrue(result is ChapterAnchorResult.InsufficientData)
        // 闸序（规格冻结）：序号非单调闸先于锚重复闸命中，理由按序号口径留痕。
        assertTrue((result as ChapterAnchorResult.InsufficientData).reason.contains("序号"))
    }

    @Test
    fun `标题全空落入数据不足分支`() {
        // 红点：空标题被猜默认标题兜底建成索引，类型不是 InsufficientData 即红。
        val result = ChapterAnchorIndex.index(
            rev("srcA", rec("   ", sequence = 0), rec("", sequence = 1)),
        )
        assertTrue(result is ChapterAnchorResult.InsufficientData)
        assertTrue((result as ChapterAnchorResult.InsufficientData).reason.contains("标题全空"))
    }

    @Test
    fun `卷次倒序整版拒绝`() {
        // 红点：倒序卷次被当作新卷追加建成索引，类型不是 InsufficientData 即红。
        val result = ChapterAnchorIndex.index(
            rev(
                "srcA",
                rec("一卷之首", volume = "卷一", sequence = 0),
                rec("二卷之首", volume = "卷二", sequence = 1),
                rec("回卷一章", volume = "卷一", sequence = 2),
            ),
        )
        assertTrue(result is ChapterAnchorResult.InsufficientData)
        assertTrue((result as ChapterAnchorResult.InsufficientData).reason.contains("倒序"))
    }

    @Test
    fun `合并冲突并列留痕且不覆盖既有条目`() {
        // 红点：冲突章覆盖了既有条目，或冲突未进 missing，既有标题被改即红。
        val first = ChapterAnchorIndex.index(
            rev("srcA", rec("卷一初章", volume = "卷一", sequence = 0)),
        )
        val merged = ChapterAnchorIndex.merge(
            first,
            rev("srcB", rec("卷二同序章", volume = "卷二", sequence = 0)),
        )
        assertTrue(merged is ChapterAnchorResult.PartiallyIndexed)
        val partial = merged as ChapterAnchorResult.PartiallyIndexed
        assertEquals(1, partial.entries.size)
        assertEquals("卷一初章", partial.entries.single().title)
        assertEquals(1, partial.missing.size)
        assertTrue(partial.missing.single().reason.contains("冲突"))
    }

    @Test
    fun `空目录落入数据不足分支`() {
        // 红点：空表被建成空索引 Indexed，类型不是 InsufficientData 即红。
        val result = ChapterAnchorIndex.index(rev("srcA"))
        assertTrue(result is ChapterAnchorResult.InsufficientData)
        assertTrue((result as ChapterAnchorResult.InsufficientData).reason.contains("目录为空"))
    }

    @Test
    fun `同输入两次建索引确定性一致`() {
        // 红点：锚或条目顺序含随机 / 时钟成分，两次结果锚列表不等即红。
        val records = listOf(rec("甲", sequence = 0), rec("乙", sequence = 1), rec("丙", sequence = 2))
        val first = ChapterAnchorIndex.index(rev("srcA", *records.toTypedArray()))
        val second = ChapterAnchorIndex.index(rev("srcA", *records.toTypedArray()))
        val firstEntries = (first as ChapterAnchorResult.Indexed).entries
        val secondEntries = (second as ChapterAnchorResult.Indexed).entries
        assertEquals(firstEntries.map(AnchorEntry::anchor), secondEntries.map(AnchorEntry::anchor))
        assertEquals(firstEntries.map(AnchorEntry::title), secondEntries.map(AnchorEntry::title))
    }

    @Test
    fun `建成条目序号严格单调递增`() {
        // 红点：序号闸失守，出现重复 / 倒退序号，递增断言会红。
        val result = ChapterAnchorIndex.index(
            rev("srcA", rec("首", sequence = 0), rec("次", sequence = 3), rec("末", sequence = 7)),
        )
        val entries = (result as ChapterAnchorResult.Indexed).entries
        val sequences = entries.map { it.sequence }
        assertTrue(sequences.zipWithNext { a, b -> b > a }.all { it })
        assertEquals(listOf(0, 3, 7), sequences)
    }

    @Test
    fun `锚反查未命中返回数据不足`() {
        // 红点：未命中锚返回空 Indexed 或 null，类型不是 InsufficientData 即红。
        val result = ChapterAnchorIndex.index(rev("srcA", rec("现存章", sequence = 0)))
        val resolved = ChapterAnchorIndex.resolveAnchor(result, "a卷九-99")
        assertTrue(resolved is ChapterAnchorResult.InsufficientData)
    }

    @Test
    fun `前缀无命中返回数据不足`() {
        // 红点：无命中被静默返回空列表 Indexed，类型不是 InsufficientData 即红。
        val result = ChapterAnchorIndex.index(rev("srcA", rec("现存章", sequence = 0)))
        val found = ChapterAnchorIndex.findByPrefix(result, "不存在的前缀")
        assertTrue(found is ChapterAnchorResult.InsufficientData)
    }

    @Test
    fun `单条缺标题剔入部分建成其余条目入索引`() {
        // 红点：缺标题章被猜默认标题塞进索引，或整版被拒，entries / missing 数量断言会红。
        val result = ChapterAnchorIndex.index(
            rev("srcA", rec("完好一章", sequence = 0), rec("  ", sequence = 1), rec("完好二章", sequence = 2)),
        )
        assertTrue(result is ChapterAnchorResult.PartiallyIndexed)
        val partial = result as ChapterAnchorResult.PartiallyIndexed
        assertEquals(2, partial.entries.size)
        assertEquals(1, partial.missing.size)
        assertEquals(1, partial.missing.single().sequence)
    }

    @Test
    fun `既有歧义态拒绝作为并入基底`() {
        // 红点：歧义基底被强行并入，结果不是 InsufficientData 即红。
        val ambiguous = ChapterAnchorIndex.index(
            rev(
                "srcA",
                rec("重名", sequence = 0),
                rec("重名", sequence = 1),
                rec("重名", sequence = 2),
                rec("重名", sequence = 3),
            ),
        )
        val merged = ChapterAnchorIndex.merge(ambiguous, rev("srcB", rec("新章", sequence = 4)))
        assertTrue(merged is ChapterAnchorResult.InsufficientData)
        assertTrue((merged as ChapterAnchorResult.InsufficientData).reason.contains("歧义"))
    }
}
