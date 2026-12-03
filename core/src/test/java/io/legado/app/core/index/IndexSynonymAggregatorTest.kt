package io.legado.app.core.index

import io.legado.app.core.index.IndexSynonymState.RejectReason
import io.legado.app.core.index.IndexSynonymState.SynonymResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexSynonymAggregator] 同义词聚合纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单 / 多别名聚合、重复别名拒绝并列原文、大小写与空白差异重复、
 * 自并拒绝、超上限拒绝并列超限别名、恰为上限通过、空 / 纯空白键拒绝、单写法态、字典序稳定、
 * 幂等、中文与中英混写别名、两条词条互不串、大样本抽样、确定序、空白别名剔除留痕、事件留痕。
 */
class IndexSynonymAggregatorTest {

    private fun aggregate(key: String, preferred: String, aliases: List<String>) =
        IndexSynonymAggregator.aggregate(key, preferred, aliases)

    private fun aggregatedOf(result: SynonymResult) = when (result) {
        is SynonymResult.Aggregated -> result
        else -> error("预期 Aggregated，实际 $result")
    }

    private fun singleOf(result: SynonymResult) = when (result) {
        is SynonymResult.SingleForm -> result
        else -> error("预期 SingleForm，实际 $result")
    }

    private fun rejectedOf(result: SynonymResult) = when (result) {
        is SynonymResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    @Test
    fun `单别名_聚合态携带词条键与别名数`() {
        val result = aggregatedOf(aggregate("诸葛亮", "诸葛亮", listOf("孔明")))
        assertEquals("诸葛亮", result.entryKey)
        assertEquals("诸葛亮", result.preferred)
        assertEquals(1, result.aliasCount)
        assertEquals(listOf("孔明"), result.aliases)
    }

    @Test
    fun `多别名_聚合态别名清单齐全`() {
        val result = aggregatedOf(aggregate("诸葛亮", "诸葛亮", listOf("卧龙", "孔明")))
        assertEquals(2, result.aliasCount)
        assertTrue(result.aliases.containsAll(listOf("孔明", "卧龙")))
    }

    @Test
    fun `重复别名_整条拒绝并列出重复原文`() {
        val result = rejectedOf(aggregate("诸葛亮", "诸葛亮", listOf("孔明", "孔明")))
        assertEquals(RejectReason.DUPLICATE_ALIAS, result.reason)
        assertEquals(listOf("孔明", "孔明"), result.duplicates)
        assertTrue(result.events.any { it is IndexSynonymState.SynonymEvent.AliasDuplicate })
    }

    @Test
    fun `大小写差异_归一后判重复拒绝`() {
        val result = rejectedOf(
            aggregate("zhuge", "Zhuge", listOf("Zhuge Liang", "ZHUGE LIANG")),
        )
        assertEquals(RejectReason.DUPLICATE_ALIAS, result.reason)
        assertEquals(2, result.duplicates.size)
    }

    @Test
    fun `空白差异_归一后判重复拒绝`() {
        val result = rejectedOf(aggregate("诸葛亮", "诸葛亮", listOf("孔明", " 孔明 ")))
        assertEquals(RejectReason.DUPLICATE_ALIAS, result.reason)
        assertTrue(result.duplicates.contains("孔明"))
        assertTrue(result.duplicates.contains(" 孔明 "))
    }

    @Test
    fun `别名等于首选写法_自并拒绝`() {
        val result = rejectedOf(aggregate("诸葛亮", "诸葛亮", listOf("诸葛亮")))
        assertEquals(RejectReason.ALIAS_EQUALS_PREFERRED, result.reason)
        assertTrue(result.events.any { it is IndexSynonymState.SynonymEvent.AliasEqualsPreferred })
    }

    @Test
    fun `别名数超上限_整条拒绝并列超限别名`() {
        val aliases = (1..17).map { "异称$it" }
        val result = rejectedOf(aggregate("词条", "词条", aliases))
        assertEquals(RejectReason.OVER_LIMIT, result.reason)
        assertEquals(1, result.excessAliases.size)
        assertEquals("异称17", result.excessAliases.first())
        assertTrue(
            result.events.any { it is IndexSynonymState.SynonymEvent.OverLimit && it.aliasCount == 17 },
        )
    }

    @Test
    fun `别名数恰为上限_聚合通过`() {
        val aliases = (1..16).map { "异称$it" }
        val result = aggregatedOf(aggregate("词条", "词条", aliases))
        assertEquals(16, result.aliasCount)
        assertEquals(16, result.aliases.size)
    }

    @Test
    fun `词条键为空串_拒绝`() {
        val result = rejectedOf(aggregate("", "诸葛亮", listOf("孔明")))
        assertEquals(RejectReason.EMPTY_KEY, result.reason)
        assertEquals("", result.rawKey)
        assertTrue(result.events.any { it is IndexSynonymState.SynonymEvent.KeyBlank })
    }

    @Test
    fun `词条键纯空白_拒绝`() {
        val result = rejectedOf(aggregate("   ", "诸葛亮", listOf("孔明")))
        assertEquals(RejectReason.EMPTY_KEY, result.reason)
    }

    @Test
    fun `无别名_落单写法态`() {
        val result = singleOf(aggregate("诸葛亮", "诸葛亮", emptyList()))
        assertEquals("诸葛亮", result.entryKey)
        assertEquals("诸葛亮", result.preferred)
        assertTrue(result.events.any { it is IndexSynonymState.SynonymEvent.SingleForm })
    }

    @Test
    fun `别名乱序_输出按归一字典序稳定排列`() {
        val result = aggregatedOf(aggregate("字母", "字母", listOf("b", "a", "C")))
        assertEquals(listOf("a", "b", "C"), result.aliases)
    }

    @Test
    fun `同输入两次调用_结果幂等逐字段相等`() {
        val first = aggregate("诸葛亮", "诸葛亮", listOf("卧龙", "孔明"))
        val second = aggregate("诸葛亮", "诸葛亮", listOf("卧龙", "孔明"))
        assertEquals(first, second)
    }

    @Test
    fun `中文别名_聚合保留全部异写`() {
        val result = aggregatedOf(aggregate("诸葛亮", "诸葛亮", listOf("卧龙", "孔明", "武侯")))
        assertEquals(3, result.aliasCount)
        assertEquals(listOf("卧龙", "孔明", "武侯"), result.aliases)
    }

    @Test
    fun `中英混写别名_聚合保留且序确定`() {
        val result = aggregatedOf(aggregate("诸葛亮", "诸葛亮", listOf("Kongming", "孔明")))
        assertEquals(2, result.aliasCount)
        assertEquals(result.aliases, result.aliases.sortedWith(compareBy { IndexSynonymAggregator.normalize(it) }))
        assertTrue(result.aliases.contains("孔明"))
        assertTrue(result.aliases.contains("Kongming"))
    }

    @Test
    fun `两条词条_聚合结果互不串`() {
        val left = aggregatedOf(aggregate("甲", "甲", listOf("甲异")))
        val right = aggregatedOf(aggregate("乙", "乙", listOf("乙异")))
        assertEquals(listOf("甲异"), left.aliases)
        assertEquals(listOf("乙异"), right.aliases)
        assertEquals("甲", left.entryKey)
        assertEquals("乙", right.entryKey)
        assertFalse(left.aliases.contains("乙异"))
        assertFalse(right.aliases.contains("甲异"))
    }

    @Test
    fun `大样本批量_三十条抽样断言别名数与键不混`() {
        val results = (1..30).map { i ->
            val key = "词条$i"
            aggregatedOf(aggregate(key, key, listOf("${key}-甲", "${key}-乙")))
        }
        assertEquals(30, results.size)
        results.take(5).forEach { r ->
            assertEquals(2, r.aliasCount)
            assertEquals(2, r.aliases.size)
        }
        val keys = results.map { it.entryKey }.toSet()
        assertEquals(30, keys.size)
    }

    @Test
    fun `确定序_逆序输入两次_别名表一致不依赖输入序`() {
        val forward = aggregatedOf(aggregate("字母", "字母", listOf("a", "b", "c", "d")))
        val reversed = aggregatedOf(aggregate("字母", "字母", listOf("d", "c", "b", "a")))
        assertEquals(forward.aliases, reversed.aliases)
        assertEquals(listOf("a", "b", "c", "d"), forward.aliases)
    }

    @Test
    fun `纯空白别名_剔除后落单写法并逐条留痕`() {
        val result = singleOf(aggregate("诸葛亮", "诸葛亮", listOf("", "  ", "\t")))
        assertEquals("诸葛亮", result.preferred)
        val blankEvents = result.events.filterIsInstance<IndexSynonymState.SynonymEvent.AliasBlank>()
        assertEquals(3, blankEvents.size)
    }

    @Test
    fun `拒绝态_事件留痕非空且可回查`() {
        val result = rejectedOf(aggregate("", "", emptyList()))
        assertTrue(result.events.isNotEmpty())
        assertEquals(RejectReason.EMPTY_KEY, result.reason)
    }

    @Test
    fun `超限拒绝_未触上限前的别名不进超限清单`() {
        val aliases = (1..17).map { "异称$it" }
        val result = rejectedOf(aggregate("词条", "词条", aliases))
        assertEquals(1, result.excessAliases.size)
        assertEquals("异称17", result.excessAliases.first())
        assertFalse(result.excessAliases.contains("异称1"))
    }

    @Test
    fun `归一_空白折叠与大小写折叠后相等`() {
        assertEquals(IndexSynonymAggregator.normalize("  Ab C "), IndexSynonymAggregator.normalize("ab c"))
        assertEquals("kongming", IndexSynonymAggregator.normalize("  Kongming  "))
    }

    @Test
    fun `首选写法原文为空_展示位回退词条键`() {
        val result = aggregatedOf(aggregate("诸葛亮", "", listOf("孔明")))
        assertEquals("诸葛亮", result.preferred)
        assertEquals("诸葛亮", result.entryKey)
    }
}
