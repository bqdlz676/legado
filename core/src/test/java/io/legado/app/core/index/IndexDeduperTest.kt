package io.legado.app.core.index

import io.legado.app.core.index.IndexDedupState.COLUMN_KEY_UNKNOWN
import io.legado.app.core.index.IndexDedupState.DedupVerdict
import io.legado.app.core.index.IndexDedupState.IndexTerm
import io.legado.app.core.index.IndexDedupState.RejectReason
import io.legado.app.core.index.IndexDedupState.RegistryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexDeduper] 名物索引去重与分栏裁决纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同名同源合并、同名异源并列不替选、别名互指同族、大小写与
 * 全半角归一、空词条 / 超别名拒绝、分栏键稳定、重复登记幂等、单字与复姓词条各走对应分支。
 */
class IndexDeduperTest {

    private fun term(
        head: String,
        aliases: List<String> = emptyList(),
        source: String = "正文",
        weight: Int = 0,
        strokeCount: Int? = null,
    ) = IndexTerm(head = head, aliases = aliases, source = source, weight = weight, strokeCount = strokeCount)

    /** 登记一条：接纳 / 并入则回写下一轮登记表，并列 / 拒绝不改表；返回裁决与下一轮表。 */
    private fun register(
        term: IndexTerm,
        registry: Map<String, RegistryEntry>,
    ): Pair<DedupVerdict, Map<String, RegistryEntry>> {
        val verdict = IndexDeduper.adjudicate(term, registry)
        val next = when (verdict) {
            is DedupVerdict.Accepted -> registry + (verdict.entry.key to verdict.entry)
            is DedupVerdict.MergedInto -> registry + (verdict.existingKey to verdict.merged)
            is DedupVerdict.Conflict -> registry,
            is DedupVerdict.Rejected -> registry,
        }
        return verdict to next
    }

    private fun mergedOf(v: DedupVerdict) = when (v) {
        is DedupVerdict.MergedInto -> v
        else -> error("预期 MergedInto，实际 $v")
    }

    private fun conflictOf(v: DedupVerdict) = when (v) {
        is DedupVerdict.Conflict -> v
        else -> error("预期 Conflict，实际 $v")
    }

    private fun rejectedOf(v: DedupVerdict) = when (v) {
        is DedupVerdict.Rejected -> v
        else -> error("预期 Rejected，实际 $v")
    }

    private fun acceptedOf(v: DedupVerdict) = when (v) {
        is DedupVerdict.Accepted -> v
        else -> error("预期 Accepted，实际 $v")
    }

    @Test
    fun `空词条拒绝_原因码EMPTY_TERM且留原始正条`() {
        val verdict = rejectedOf(IndexDeduper.adjudicate(term(head = "   "), emptyMap()))
        assertEquals(RejectReason.EMPTY_TERM, verdict.reason)
        assertEquals("   ", verdict.rawHead)
        assertTrue(verdict.rawAliases.isEmpty())
    }

    @Test
    fun `全角空白词条归一后为空拒绝`() {
        val verdict = rejectedOf(IndexDeduper.adjudicate(term(head = "　　　"), emptyMap()))
        assertEquals(RejectReason.EMPTY_TERM, verdict.reason)
    }

    @Test
    fun `超别名拒绝_原因码TOO_MANY_ALIASES且别名表留痕`() {
        val aliases = (1..13).map { "别称$it" }
        val verdict = rejectedOf(IndexDeduper.adjudicate(term(head = "正条", aliases = aliases), emptyMap()))
        assertEquals(RejectReason.TOO_MANY_ALIASES, verdict.reason)
        assertEquals(13, verdict.rawAliases.size)
        assertTrue(verdict.message.contains("超上限"))
    }

    @Test
    fun `同名同源合并_别名来源取并集权重累加`() {
        val (first, reg1) = register(term(head = "葫芦", aliases = listOf("葫"), weight = 1), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(
            term(head = "葫芦", aliases = listOf("葫卢"), source = "正文", weight = 2),
            reg1,
        )
        val merged = mergedOf(second)
        assertEquals("葫芦", merged.merged.head)
        assertEquals(setOf("葫", "葫卢"), merged.merged.aliases)
        assertEquals(1, merged.merged.sources.size)
        assertEquals(3, merged.merged.weight)
        assertEquals(1, reg2.size)
    }

    @Test
    fun `同名异源并列_Conflict两键并列不替选`() {
        val (first, reg1) = register(term(head = "红楼", source = "正文"), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "红楼", source = "批注"), reg1)
        val conflict = conflictOf(second)
        assertEquals("红楼", conflict.firstKey)
        assertEquals("红楼", conflict.secondKey)
        assertEquals("红楼", conflict.head)
        // 并列不改表：既有条目原样保留，不挂候选键。
        assertEquals(1, reg2.size)
        assertFalse(reg2.containsKey("批注"))
    }

    @Test
    fun `候选正条命中既有别名_并入同族`() {
        val (first, reg1) = register(term(head = "曹操", aliases = listOf("孟德")), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "孟德"), reg1)
        val merged = mergedOf(second)
        assertEquals("曹操", merged.existingKey)
        assertEquals("曹操", merged.merged.head)
        assertEquals(1, reg2.size)
    }

    @Test
    fun `候选别名命中既有正条_并入同族`() {
        val (first, reg1) = register(term(head = "诸葛亮"), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "孔明", aliases = listOf("诸葛亮")), reg1)
        val merged = mergedOf(second)
        assertEquals("诸葛亮", merged.existingKey)
        assertTrue(merged.merged.aliases.contains("孔明"))
        assertEquals(1, reg2.size)
    }

    @Test
    fun `候选别名命中既有别名_别名互指并入同族`() {
        val (first, reg1) = register(term(head = "刘备", aliases = listOf("玄德")), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "刘玄德", aliases = listOf("玄德")), reg1)
        val merged = mergedOf(second)
        assertEquals("刘备", merged.existingKey)
        assertTrue(merged.merged.aliases.contains("刘玄德"))
    }

    @Test
    fun `大小写归一_同名词条判同源合并`() {
        val (first, reg1) = register(term(head = "LaoZi", source = "正文"), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "laozi", source = "正文"), reg1)
        val merged = mergedOf(second)
        assertEquals("laozi", merged.existingKey)
        assertEquals(1, reg2.size)
    }

    @Test
    fun `全半角归一_全角正条并入半角既有`() {
        val (first, reg1) = register(term(head = "laozi", source = "正文"), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "ＬＡＯＺＩ", source = "正文"), reg1)
        val merged = mergedOf(second)
        assertEquals("laozi", merged.existingKey)
        assertEquals(1, reg2.size)
    }

    @Test
    fun `分栏键稳定_同笔画重复一致且档位可区分`() {
        assertEquals(IndexDeduper.columnKey(4), IndexDeduper.columnKey(4))
        assertEquals("栏1", IndexDeduper.columnKey(4))
        assertEquals("栏2", IndexDeduper.columnKey(8))
        assertEquals("栏3", IndexDeduper.columnKey(12))
        assertEquals("栏4", IndexDeduper.columnKey(15))
        assertTrue(IndexDeduper.columnKey(4) != IndexDeduper.columnKey(8))
    }

    @Test
    fun `笔画缺失或非正_落显式缺档键不返回null`() {
        assertEquals(COLUMN_KEY_UNKNOWN, IndexDeduper.columnKey(null))
        assertEquals(COLUMN_KEY_UNKNOWN, IndexDeduper.columnKey(0))
        assertEquals(COLUMN_KEY_UNKNOWN, IndexDeduper.columnKey(-3))
    }

    @Test
    fun `重复登记幂等_二次登记不新增条目`() {
        val (first, reg1) = register(term(head = "玉环", source = "正文", weight = 1), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "玉环", source = "正文", weight = 1), reg1)
        assertTrue(second is DedupVerdict.MergedInto)
        assertEquals(1, reg2.size)
        assertEquals(1, reg2.getValue("玉环").sources.size)
    }

    @Test
    fun `单字词条_接纳且键为归一单字`() {
        val verdict = acceptedOf(IndexDeduper.adjudicate(term(head = "剑", strokeCount = 9), emptyMap()))
        assertEquals("剑", verdict.entry.key)
        assertEquals("剑", verdict.entry.head)
        assertEquals("栏3", verdict.entry.columnKey)
    }

    @Test
    fun `复姓词条_字号别名互指并入既有正条`() {
        val (first, reg1) = register(term(head = "司马睿", aliases = listOf("晋元帝")), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "晋元帝"), reg1)
        val merged = mergedOf(second)
        assertEquals("司马睿", merged.existingKey)
        assertEquals("司马睿", merged.merged.head)
        assertEquals(1, reg2.size)
    }

    @Test
    fun `全新词条接纳_分栏键写入条目且非空`() {
        val verdict = acceptedOf(IndexDeduper.adjudicate(term(head = "太阿", strokeCount = 7), emptyMap()))
        assertEquals("太阿", verdict.entry.key)
        assertEquals("栏2", verdict.entry.columnKey)
        assertTrue(verdict.entry.columnKey.isNotEmpty())
    }

    @Test
    fun `归一后空别名被剔除_不计入别名上限`() {
        val verdict = acceptedOf(
            IndexDeduper.adjudicate(
                term(head = "干将", aliases = listOf("", "　", "干将")),
                emptyMap(),
            ),
        )
        assertEquals(setOf("干将"), verdict.entry.aliases)
    }

    @Test
    fun `大小写与全半角混合归一_并入同族`() {
        val (first, reg1) = register(term(head = "Apple", source = "正文"), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "ａｐｐｌｅ", source = "正文"), reg1)
        val merged = mergedOf(second)
        assertEquals("apple", merged.existingKey)
        assertEquals(1, reg2.size)
    }

    @Test
    fun `拒绝分支不污染登记表`() {
        val (first, reg1) = register(term(head = " intact", source = "正文"), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val rejected = IndexDeduper.adjudicate(term(head = "   "), reg1)
        assertTrue(rejected is DedupVerdict.Rejected)
        assertEquals(1, reg1.size)
        assertTrue(reg1.containsKey("intact"))
    }

    @Test
    fun `异源并列后同源第三路并入既有来源`() {
        val (first, reg1) = register(term(head = "牡丹", source = "正文"), emptyMap())
        assertTrue(first is DedupVerdict.Accepted)

        val (second, reg2) = register(term(head = "牡丹", source = "批注"), reg1)
        assertTrue(second is DedupVerdict.Conflict)

        val (third, reg3) = register(term(head = "牡丹", source = "正文", weight = 2), reg2)
        val merged = mergedOf(third)
        assertEquals("牡丹", merged.existingKey)
        assertTrue(merged.merged.sources.contains("正文"))
        assertEquals(1, reg3.size)
    }
}
