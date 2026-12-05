package io.legado.app.core.reading.notes

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注疏锚索引与定位门面单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：五类归档、未知回落训诂且留痕、坏行只计数不抛、缺表空索引并写降级缓冲、
 * 同 lemma 多条按 noteId 稳定排序、区间闭端点、分书不串表、空查询不崩。每条用例标注改坏哪条规则会红。
 */
class NoteIndexLookupTest {

    /** 夹具：甲书训诂二、音注一、异文一；乙书地理一、名物一；丙注本音注一。 */
    private val baseText = """
        entry	chapter	lemma	gloss	type	book	line	confidence
        nt-a-001	一	一	惟初太始	训诂	甲书	5	high
        nt-a-002	一	元	始也	训诂	甲书	6	high
        nt-a-003	一	元	愚袁切	音注	甲书	6	medium
        nt-a-004	一	元	丂	异文	甲书	6	low
        nt-a-005	释天	穹	天也	地理	乙书	850	medium
        nt-a-006	田赋考	粟	黄金一斤易粟一斛	名物	乙书	134	medium
        nt-a-007	一	元	虞袁切	音注	丙注本	6	medium
    """.trimIndent()

    private fun buildIndex(vararg pairs: Pair<String, String>): NoteIndex =
        NoteIndex.build(
            relPaths = pairs.map { it.first },
            load = { p -> pairs.firstOrNull { it.first == p }?.second?.lineSequence() },
        )

    /** ① 五类 kind 正确归档：计数与锚点枚举与源表 type 一一对应。 */
    @Test
    fun `five kinds archive under correct enum`() {
        val lookup = NoteLookup(listOf("nt-a.tsv").let { NoteIndex.build(relPaths = it, load = { baseText.lineSequence() }) })
        val jia = lookup.counts("甲书")
        assertEquals(2, jia.getValue(NoteKind.GLOSS))
        assertEquals(1, jia.getValue(NoteKind.PHONETIC))
        assertEquals(1, jia.getValue(NoteKind.VARIANT))
        val yi = lookup.counts("乙书")
        assertEquals(1, yi.getValue(NoteKind.GEOGRAPHY))
        assertEquals(1, yi.getValue(NoteKind.OBJECT))
    }

    /** ② 未知 kind 归 Gloss 且计数：条目不丢，unknownKind 留痕可对账。 */
    @Test
    fun `unknown kind falls back to gloss and counted`() {
        val text = """
            entry	chapter	lemma	gloss	type	book	line	confidence
            x-1	一	天	苍苍	杂考	甲书	9	low
        """.trimIndent()
        val index = NoteIndex.build(relPaths = listOf("nt-x.tsv"), load = { text.lineSequence() })
        assertEquals(1, index.unknownKind)
        assertEquals(0, index.skipped)
        val anchor = index.anchorsAt("甲书", 9).single()
        assertEquals(NoteKind.GLOSS, anchor.kind)
    }

    /** ③ 畸形行跳过不抛：列数不足、行号非整数、书名空各一条，有效行仍入账。 */
    @Test
    fun `malformed rows skipped without throwing`() {
        val text = """
            entry	chapter	lemma	gloss	type	book	line	confidence
            bad-1	a	b	c	训诂	甲书
            bad-2	a	b	c	训诂	甲书	九	low
            bad-3	a	b	c	训诂		1	low
            ok-1	a	b	c	训诂	甲书	10	high
        """.trimIndent()
        val index = NoteIndex.build(relPaths = listOf("nt-bad.tsv"), load = { text.lineSequence() })
        assertEquals(3, index.skipped)
        assertEquals(1, index.total())
        assertEquals("ok-1", index.anchorsAt("甲书", 10).single().noteId)
    }

    /** ④ 缺文件返空索引并记 DegradationLog：其余表照常入账，全缺也不崩。 */
    @Test
    fun `missing file yields empty entry and degrades log`() {
        val log = DegradationLog()
        val index = NoteIndex.build(
            relPaths = listOf("nt-missing.tsv", "nt-a.tsv"),
            load = { p -> if (p == "nt-missing.tsv") null else baseText.lineSequence() },
            log = log,
        )
        assertTrue(index.degraded.contains("nt-missing.tsv"))
        assertEquals(1, log.size())
        assertTrue(index.anchorsAt("甲书", 5).isNotEmpty())

        val empty = NoteIndex.build(relPaths = listOf("nt-none.tsv"), load = { null })
        assertEquals(0, empty.total())
        assertTrue(empty.anchorsAt("甲书", 1).isEmpty())
    }

    /** ⑤ 同 lemma 多条按 noteId 稳定排序：乱序插入后回读为 noteId 升序。 */
    @Test
    fun `same lemma notes sorted by noteId stably`() {
        val text = """
            entry	chapter	lemma	gloss	type	book	line	confidence
            sort-1	一	元	甲	训诂	甲书	6	low
            sort-3	一	元	丙	训诂	甲书	6	low
            sort-2	一	元	乙	训诂	甲书	6	low
        """.trimIndent()
        val index = NoteIndex.build(relPaths = listOf("nt-sort.tsv"), load = { text.lineSequence() })
        val ids = index.anchorsAt("甲书", 6).map { it.noteId }
        assertEquals(listOf("sort-1", "sort-2", "sort-3"), ids)
    }

    /** ⑥ range 端点含边界：10 与 20 都命中，开区间外不串入。 */
    @Test
    fun `range includes both endpoints`() {
        val text = """
            entry	chapter	lemma	gloss	type	book	line	confidence
            r-1	a	b	c	训诂	甲书	10	high
            r-2	a	b	c	训诂	甲书	20	high
        """.trimIndent()
        val lookup = NoteLookup(NoteIndex.build(relPaths = listOf("nt-r.tsv"), load = { text.lineSequence() }))
        assertEquals(2, lookup.range("甲书", 10, 20).size)
        assertEquals(0, lookup.range("甲书", 11, 19).size)
        assertTrue(lookup.at("甲书", 10).isNotEmpty())
        assertTrue(lookup.at("甲书", 20).isNotEmpty())
    }

    /** 附：未入账书五类计数全零，不返 null。 */
    @Test
    fun `counts for unknown book are all zero`() {
        val lookup = NoteLookup(NoteIndex.build(relPaths = listOf("nt-a.tsv"), load = { baseText.lineSequence() }))
        lookup.counts("不存在的书").values.forEach { assertEquals(0, it) }
    }
}
