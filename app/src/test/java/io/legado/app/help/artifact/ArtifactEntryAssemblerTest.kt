package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物条目详情装配纯 JVM 验收（只用 org.junit + JDK，不依赖 Android / Compose / 资源）。
 *
 * 覆盖四态：Assembled（五块齐全 / 概览正名别名类目 / 出处章 / 出现次数 / 相关条目）；
 * PartialAssembled（单块缺失只标该块 / 空块兜底文案 / 非空块优先）；Collapsed（超上限合并
 * 次要块）；InsufficientData（正名空 / 出现次数负 / 块上限 0 / 相关条目超上限 / 来源全缺）。
 * 另含确定性回归：同一快照两次装配逐块一致。W58 建议契约与 W77 图谱查询只读参考，本测试不改。
 */
class ArtifactEntryAssemblerTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun snapshot(
        id: String = "e1",
        name: String = "桃花",
        aliases: List<String> = emptyList(),
        taxonomy: ArtifactTaxonomy? = ArtifactTaxonomy.PLANT,
        chapter: String? = "第一回 · 甄士隐梦幻识通灵",
        count: Int = 3,
        related: List<RelatedEntryRef> = emptyList(),
        annotations: List<String> = emptyList(),
    ) = ArtifactEntrySnapshot(
        id = id,
        primaryName = name,
        aliases = aliases,
        taxonomy = taxonomy,
        firstSeenChapter = chapter,
        occurrenceCount = count,
        relatedEntries = related,
        annotations = annotations,
    )

    private fun ref(id: String, name: String, relation: String? = "同地") =
        RelatedEntryRef(id, name, relation)

    private fun assembled(r: ArtifactEntryAssembly) = r as ArtifactEntryAssembly.Assembled

    private fun partial(r: ArtifactEntryAssembly) = r as ArtifactEntryAssembly.PartialAssembled

    private fun collapsed(r: ArtifactEntryAssembly) = r as ArtifactEntryAssembly.Collapsed

    private fun insufficient(r: ArtifactEntryAssembly) =
        r as ArtifactEntryAssembly.InsufficientData

    private fun blockOf(blocks: List<DetailBlock>, kind: ArtifactBlockKind) =
        blocks.first { it.kind == kind }

    /** 从任一装配结论态回读块序列；InsufficientData 态无块序列，返回空清单供兜底断言。 */
    private fun blocksOf(r: ArtifactEntryAssembly): List<DetailBlock> = when (r) {
        is ArtifactEntryAssembly.Assembled -> r.blocks
        is ArtifactEntryAssembly.PartialAssembled -> r.blocks
        is ArtifactEntryAssembly.Collapsed -> r.blocks
        is ArtifactEntryAssembly.InsufficientData -> emptyList()
    }

    @Test
    fun `五块齐全进Assembled且filled为5`() {
        val snap = snapshot(
            aliases = listOf("桃华"),
            related = listOf(ref("e2", "大观园")),
            annotations = listOf("桃花喻薄命"),
        )

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 5)

        assertInstanceOf(ArtifactEntryAssembly.Assembled::class.java, result)
        val out = assembled(result)
        assertEquals(5, out.filled)
        assertEquals(5, out.blocks.size)
        assertTrue(out.blocks.all { !it.isEmpty })
    }

    @Test
    fun `概览块装配正名别名类目`() {
        val snap = snapshot(
            aliases = listOf("桃华", "玄都花"),
            taxonomy = ArtifactTaxonomy.PLANT,
            related = listOf(ref("e2", "大观园")),
            annotations = listOf("注一条"),
        )

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 5)

        val overview = blockOf(blocksOf(result), ArtifactBlockKind.OVERVIEW)
        assertEquals(3, overview.itemCount)
        val joined = overview.lines.joinToString("\n")
        assertTrue(joined.contains("正名：桃花"))
        assertTrue(joined.contains("别名：桃华、玄都花"))
        assertTrue(joined.contains("类目：草木"))
    }

    @Test
    fun `出处首见章装配进出处块`() {
        val snap = snapshot(
            chapter = "第三十七回 · 秋爽斋偶结海棠社",
            related = listOf(ref("e2", "大观园")),
            annotations = listOf("注一条"),
        )

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 5)

        val provenance = blockOf(blocksOf(result), ArtifactBlockKind.PROVENANCE)
        assertFalse(provenance.isEmpty)
        assertEquals(1, provenance.itemCount)
        assertEquals("首见：第三十七回 · 秋爽斋偶结海棠社", provenance.lines.single())
    }

    @Test
    fun `出现次数装配进出现块且计数回读`() {
        val snap = snapshot(
            count = 12,
            related = listOf(ref("e2", "大观园")),
            annotations = listOf("注一条"),
        )

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 5)

        val occurrence = blockOf(blocksOf(result), ArtifactBlockKind.OCCURRENCE)
        assertFalse(occurrence.isEmpty)
        assertEquals(12, occurrence.itemCount)
        assertEquals("正文出现 12 次", occurrence.lines.single())
    }

    @Test
    fun `相关条目装配进关系块并按entryId确定性排序`() {
        val snap = snapshot(
            related = listOf(
                ref("e9", "潇湘馆", "所在处"),
                ref("e2", "林黛玉", "吟咏者"),
            ),
            annotations = listOf("注一条"),
        )

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 5)

        val relations = blockOf(blocksOf(result), ArtifactBlockKind.RELATIONS)
        assertEquals(2, relations.itemCount)
        assertEquals("· 林黛玉（e2，吟咏者）", relations.lines.first())
        assertEquals("· 潇湘馆（e9，所在处）", relations.lines.last())
    }

    @Test
    fun `单块缺失只标该块其余块在位`() {
        val snap = snapshot(
            chapter = null,
            related = listOf(ref("e2", "大观园")),
            annotations = listOf("注一条"),
        )

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 5)

        assertInstanceOf(ArtifactEntryAssembly.PartialAssembled::class.java, result)
        val out = partial(result)
        assertEquals(listOf(ArtifactBlockKind.PROVENANCE), out.missing)
        val provenance = blockOf(out.blocks, ArtifactBlockKind.PROVENANCE)
        assertTrue(provenance.isEmpty)
        assertNotNull(provenance.missingReason)
        assertTrue(out.blocks.count { !it.isEmpty } == 4)
    }

    @Test
    fun `空块标注兜底文案与缺失原因`() {
        val snap = snapshot(chapter = null, annotations = emptyList())

        val result = ArtifactEntryAssembler.assemble(snap)

        val out = partial(result)
        val provenance = blockOf(out.blocks, ArtifactBlockKind.PROVENANCE)
        assertEquals(ArtifactEntryAssembler.FALLBACK_PROVENANCE, provenance.fallbackText)
        assertNotNull(provenance.missingReason)
        val annotations = blockOf(out.blocks, ArtifactBlockKind.ANNOTATIONS)
        assertEquals(ArtifactEntryAssembler.FALLBACK_ANNOTATIONS, annotations.fallbackText)
        assertNotNull(annotations.missingReason)
    }

    @Test
    fun `非空块排在空块之前固定次序`() {
        val snap = snapshot(
            chapter = null,
            related = emptyList(),
            annotations = emptyList(),
        )

        val result = ArtifactEntryAssembler.assemble(snap)

        val blocks = partial(result).blocks
        val firstEmptyIndex = blocks.indexOfFirst { it.isEmpty }
        assertTrue(firstEmptyIndex > 0)
        blocks.take(firstEmptyIndex).forEach { assertFalse(it.isEmpty) }
        blocks.drop(firstEmptyIndex).forEach { assertTrue(it.isEmpty) }
    }

    @Test
    fun `非空块超上限合并次要块进Collapsed`() {
        val snap = snapshot(
            related = listOf(ref("e2", "大观园"), ref("e3", "林黛玉")),
            annotations = listOf("桃花喻薄命", "花签典出"),
        )

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 3)

        assertInstanceOf(ArtifactEntryAssembly.Collapsed::class.java, result)
        val out = collapsed(result)
        val merged = out.blocks.firstOrNull { it.kind == ArtifactBlockKind.MERGED }
        assertNotNull(merged)
        assertEquals(2 + 2, merged!!.itemCount)
        assertTrue(out.reason.contains("合并"))
    }

    @Test
    fun `正名为空拒绝进InsufficientData`() {
        val snap = snapshot(name = "   ")

        val result = ArtifactEntryAssembler.assemble(snap)

        assertInstanceOf(ArtifactEntryAssembly.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("正名"))
    }

    @Test
    fun `出现次数为负拒绝`() {
        val snap = snapshot(count = -1)

        val result = ArtifactEntryAssembler.assemble(snap)

        assertInstanceOf(ArtifactEntryAssembly.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("出现次数为负"))
    }

    @Test
    fun `块上限0拒绝`() {
        val snap = snapshot()

        val result = ArtifactEntryAssembler.assemble(snap, maxBlocks = 0)

        assertInstanceOf(ArtifactEntryAssembly.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("块上限"))
    }

    @Test
    fun `相关条目超上限拒绝`() {
        val many = (1..ArtifactEntryAssembler.MAX_RELATED_ENTRIES + 1)
            .map { ref("e$it", "条目$it") }
        val snap = snapshot(related = many)

        val result = ArtifactEntryAssembler.assemble(snap)

        assertInstanceOf(ArtifactEntryAssembly.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("相关条目超出上限"))
    }

    @Test
    fun `除正名外来源全缺拒绝`() {
        val snap = snapshot(
            aliases = emptyList(),
            taxonomy = null,
            chapter = null,
            count = 0,
            related = emptyList(),
            annotations = emptyList(),
        )

        val result = ArtifactEntryAssembler.assemble(snap)

        assertInstanceOf(ArtifactEntryAssembly.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("来源全缺"))
    }

    @Test
    fun `同一快照两次装配结果确定性一致`() {
        val snap = snapshot(
            aliases = listOf("桃华"),
            related = listOf(ref("e9", "潇湘馆"), ref("e2", "林黛玉")),
            annotations = listOf("注一条"),
        )

        val first = ArtifactEntryAssembler.assemble(snap)
        val second = ArtifactEntryAssembler.assemble(snap)

        assertEquals(first, second)
    }
}
