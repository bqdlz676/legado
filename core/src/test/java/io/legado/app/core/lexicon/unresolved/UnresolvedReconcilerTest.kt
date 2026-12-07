package io.legado.app.core.lexicon.unresolved

import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.text.glossary.GlossaryCatalog
import io.legado.app.core.text.glossary.GlossaryScanner
import io.legado.app.core.text.match.MatchBudget
import io.legado.app.core.text.match.TermDictionary
import io.legado.app.core.text.match.TermIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [UnresolvedReconciler] 纯 JVM 单测：扫描器与读取器均由测试侧内存装配注入，不触资产磁盘。
 *
 * 锁定口径：主表已解区间原样圈定；已解区间之外按 2–4 字窗口最长优先匹配台账；
 * EXEMPT / NOISE 压制不标，SOLVED-CANDIDATE 候选照标；预算截断标记原样透传；
 * 扫描器 / 读取器缺件对应一侧静默落空，不抛穿透。测试只写不跑，编译真值走云端 CI。
 */
class UnresolvedReconcilerTest {

    private fun source(assets: Map<String, String>): MapAssetSource = MapAssetSource { path ->
        assets[path]?.toByteArray(Charsets.UTF_8)
    }

    private fun row(
        id: String,
        subject: String,
        status: String,
        attempts: String = "0",
        note: String = "",
    ): String = listOf(id, "lex", subject, "", "", "", "", attempts, "", status, note)
        .joinToString("\t")

    /** 内存台账读取器：单域扁平 TSV，行由用例按需给。 */
    private fun ledgerReader(vararg rows: String): UnresolvedLedgerReader? {
        val tsv = listOf(
            "id\tdomain\tsubject\tmissingFields\ttriedSources\tnextSources\tretryPolicy\tattempts\tlastAttemptUtc\tstatus\tnote",
        ) + rows
        return UnresolvedLedgerReader.from(
            source(
                mapOf(
                    UnresolvedLedgerReader.INDEX_PATH to """{ "domains": { "lex": { "form": "flat" } } }""",
                    "_unresolved/lex.tsv" to tsv.joinToString("\n"),
                ),
            ),
        )
    }

    /** 内存扫描器：直建引擎索引，绕过磁盘台账装载；budget 可压到极小触发截断标记。 */
    private fun scanner(
        terms: List<Pair<String, String>>,
        budget: MatchBudget = MatchBudget.Default,
    ): GlossaryScanner {
        val resolved = terms.map { (id, term) ->
            TermDictionary.ResolvedTerm(
                termId = id,
                term = term,
                folded = TermDictionary.fold(term),
                kind = TermDictionary.TermKind.PLACE,
            )
        }
        val index = TermIndex.build(resolved, budget)
        val bundle = GlossaryCatalog.GlossaryBundle(
            index = index,
            stats = GlossaryCatalog.CatalogStats(
                totalEntries = resolved.size,
                kinds = emptyList(),
                indexStats = index.stats(),
            ),
            errors = GlossaryCatalog.CatalogErrors(0, 0, emptyList()),
        )
        return GlossaryScanner(bundle)
    }

    private fun pendingOf(result: UnresolvedReconcileResult): List<PendingSpan> =
        result.segments.filter { it.kind == UnresolvedSegmentKind.PENDING }.map { it.pending!! }

    @Test
    fun `solvedRanges maps scanner hits to half-open ranges`() {
        val sc = scanner(listOf("gz" to "古城"))
        assertEquals(listOf(0 until 2), UnresolvedReconciler.solvedRanges("古城青龙山", sc))
        assertTrue("扫描器缺件返空序列", UnresolvedReconciler.solvedRanges("古城青龙山", null).isEmpty())
    }

    @Test
    fun `reconcile keeps solved segment and matches ledger outside solved range`() {
        val sc = scanner(listOf("gz" to "古城"))
        val reader = ledgerReader(row("p-1", "青龙山", "NEW"))

        val result = UnresolvedReconciler.reconcile("古城青龙山", sc, reader)

        val solved = result.segments.filter { it.kind == UnresolvedSegmentKind.SOLVED }
        assertEquals(listOf(0 until 2), solved.map { it.start until it.end })
        val pending = pendingOf(result)
        assertEquals(1, pending.size)
        assertEquals(2, pending.first().start)
        assertEquals(5, pending.first().end)
        assertEquals("青龙山", pending.first().entry.subject)
        assertFalse("普通文本行不应带截断标记", result.truncated)
    }

    @Test
    fun `longest window wins over shorter ledger entry`() {
        val reader = ledgerReader(
            row("p-1", "青龙", "NEW"),
            row("p-2", "青龙山", "NEW"),
        )

        val result = UnresolvedReconciler.reconcile("青龙山", null, reader)
        val pending = pendingOf(result)

        assertEquals(1, pending.size)
        assertEquals(0, pending.first().start)
        assertEquals(3, pending.first().end)
        assertEquals("青龙山", pending.first().entry.subject)
    }

    @Test
    fun `exempt and noise entries are suppressed while candidate stays marked`() {
        val reader = ledgerReader(
            row("p-1", "白石洞", "NOT-PERSON", note = "官署机构"),
            row("p-2", "噪声词", "NOISE", note = "非专名泛称"),
            row("p-3", "候选词", "SOLVED-CANDIDATE", note = "证据待复核"),
        )

        val result = UnresolvedReconciler.reconcile("白石洞噪声词候选词", null, reader)
        val pending = pendingOf(result)

        assertEquals(listOf("候选词"), pending.map { it.entry.subject })
        assertEquals(6, pending.first().start)
        assertEquals(9, pending.first().end)
        val plain = result.segments.filter { it.kind == UnresolvedSegmentKind.PLAIN }
        assertTrue("压制段回落纯文本", plain.any { it.start == 0 && it.end == 6 })
    }

    @Test
    fun `truncated budget flag passes through untouched`() {
        val tight = MatchBudget(maxHits = 1, softLimitMillis = MatchBudget.DEFAULT_SOFT_LIMIT_MILLIS)
        val sc = scanner(listOf("a" to "山甲", "b" to "水乙"), tight)

        val result = UnresolvedReconciler.reconcile("山甲水乙", sc, null)
        assertTrue("扫描预算截断标记应透传", result.truncated)

        val clean = UnresolvedReconciler.reconcile("山甲水乙", null, null)
        assertFalse("扫描器缺件时截断标记回落 false", clean.truncated)
    }

    @Test
    fun `null reader yields no pending spans and whole row falls back to plain`() {
        val result = UnresolvedReconciler.reconcile("一段没有台账也没有主表的普通文本", null, null)

        assertTrue("无台账时待考段为空", pendingOf(result).isEmpty())
        assertEquals(1, result.segments.size)
        val only = result.segments.first()
        assertEquals(UnresolvedSegmentKind.PLAIN, only.kind)
        assertEquals(0, only.start)
        assertEquals("一段没有台账也没有主表的普通文本".length, only.end)
        assertNull(only.pending)
    }

    @Test
    fun `null scanner leaves solved ranges empty while ledger matching still runs`() {
        val reader = ledgerReader(row("p-1", "青龙山", "NEW"))
        val result = UnresolvedReconciler.reconcile("青龙山", null, reader)

        assertTrue(result.segments.none { it.kind == UnresolvedSegmentKind.SOLVED })
        assertEquals(listOf("青龙山"), pendingOf(result).map { it.entry.subject })
    }
}
