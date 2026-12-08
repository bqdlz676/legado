package io.legado.app.core.search.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SuggestionMerger] 跨域合并 / 去重 / 排序 / 裁剪单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件口径：同 (kind,id) 取最高分并留压制痕；跨域同 label 双保留；同分按 kind
 * 固定序；limit 截断但每 kind 保底 1；provider 抛异常被吞且计 failures；超预算 skip 不调用；
 * explain 报来源与被压制项；空 providers 返空表不抛。每条用例标注「改坏哪条规则会红」。
 */
class SuggestionMergerTest {

    private fun ref(name: String, entries: List<Suggestion>) =
        SuggestionProviderRef(name, SuggestionProvider { _, _ -> entries })

    private fun s(
        kind: SuggestKind,
        id: String,
        label: String,
        score: Int,
        anchor: String? = null,
    ) = Suggestion(kind = kind, id = id, label = label, score = score, anchor = anchor)

    /** ① 同 kind 同 id 跨 provider 重复：取最高分，来源记胜出方，低分进压制痕。 */
    @Test
    fun dedup_sameKindSameId_keepsHighestScore() {
        val result = SuggestionMerger.merge(
            query = "仁",
            providers = listOf(
                ref("字库", listOf(s(SuggestKind.Char, "ren", "仁", 700))),
                ref("字库补", listOf(s(SuggestKind.Char, "ren", "仁", 900))),
            ),
        )
        assertEquals(1, result.entries.size)
        val top = result.entries.single()
        assertEquals(900, top.score)
        assertEquals("字库补", top.source)

        val trace = result.traces[SuggestionMerger.traceKey(SuggestKind.Char, "ren")]
        assertNotNull("跨域压制痕", trace)
        assertEquals(1, trace!!.suppressed.size)
        assertEquals("字库", trace.suppressed.single().source)
        assertEquals(700, trace.suppressed.single().score)
    }

    /** ② 跨域同 label（人物 / 典故同词）：不合并，两条都保留。 */
    @Test
    fun crossDomain_sameLabel_bothRetained() {
        val result = SuggestionMerger.merge(
            query = "周公",
            providers = listOf(
                ref("人物库", listOf(s(SuggestKind.Person, "zhougong", "周公", 800))),
                ref("典故库", listOf(s(SuggestKind.Allusion, "zhougong-meng", "周公", 700))),
            ),
        )
        assertEquals(2, result.entries.size)
        assertTrue(result.entries.any { it.kind == SuggestKind.Person })
        assertTrue(result.entries.any { it.kind == SuggestKind.Allusion })
    }

    /** ③ 同分按 kind 固定序：字 > 词 > 人物（地名 / 典故 / 专题顺位同枚举声明）。 */
    @Test
    fun tieScore_fixedKindOrder() {
        val result = SuggestionMerger.merge(
            query = "春",
            providers = listOf(
                ref("词库", listOf(s(SuggestKind.Ci, "ci1", "春秋", 500))),
                ref("人物库", listOf(s(SuggestKind.Person, "p1", "春申君", 500))),
                ref("字库", listOf(s(SuggestKind.Char, "c1", "春", 500))),
            ),
        )
        assertEquals(
            listOf(SuggestKind.Char, SuggestKind.Ci, SuggestKind.Person),
            result.entries.map { it.kind },
        )
    }

    /** ④ limit 截断：四类候选各有命中时，裁剪后每类至少留 1 条，不被高分同类挤空。 */
    @Test
    fun limitTruncation_eachKindKeepsAtLeastOne() {
        val providers = listOf(
            ref("字库", listOf(s(SuggestKind.Char, "c1", "甲", 950), s(SuggestKind.Char, "c2", "乙", 940))),
            ref("词库", listOf(s(SuggestKind.Ci, "w1", "丙", 900))),
            ref("人物库", listOf(s(SuggestKind.Person, "p1", "丁", 880))),
            ref("地名库", listOf(s(SuggestKind.Place, "l1", "戊", 860))),
        )
        val result = SuggestionMerger.merge(query = "x", providers = providers, limit = 4)
        assertEquals(4, result.entries.size)
        assertEquals(
            setOf(SuggestKind.Char, SuggestKind.Ci, SuggestKind.Person, SuggestKind.Place),
            result.entries.map { it.kind }.toSet(),
        )
        // 保底生效：地名 860 分低于字库次条 940，仍须在屏；字库只留首条。
        assertTrue(result.entries.any { it.kind == SuggestKind.Place })
        assertEquals(1, result.entries.count { it.kind == SuggestKind.Char })
    }

    /** ⑤ provider 抛异常：被吞掉计入 failures，其余 provider 结果照常上屏。 */
    @Test
    fun providerThrows_swallowedAndCountedFailures() {
        val boom = SuggestionProviderRef(
            "炸库",
            SuggestionProvider { _, _ -> throw RuntimeException("boom") },
        )
        val ok = ref("字库", listOf(s(SuggestKind.Char, "c1", "仁", 800)))
        val result = SuggestionMerger.merge(query = "x", providers = listOf(boom, ok))

        assertEquals(1, result.failures.size)
        assertEquals("炸库", result.failures.single().source)
        assertEquals("RuntimeException", result.failures.single().errorType)
        assertEquals(1, result.entries.size)
    }

    /** ⑥ 超预算 provider：被 skip 且根本不被调用，结果不缺该域，skipped 留痕。 */
    @Test
    fun overBudgetProvider_skippedNotInvoked() {
        var invoked = false
        val lazy = SuggestionProviderRef(
            "慢库",
            SuggestionProvider { _, _ -> invoked = true; emptyList() },
        )
        val ok = ref("字库", listOf(s(SuggestKind.Char, "c1", "仁", 800)))
        val result = SuggestionMerger.merge(
            query = "x",
            providers = listOf(lazy, ok),
            maxElapsedMs = 200,
            elapsedMs = mapOf("慢库" to 300L),
        )

        assertEquals(false, invoked)
        assertEquals(1, result.skipped.size)
        assertEquals(SuggestionBudget.RejectReason.TIMEOUT, result.skipped.single().reason)
        assertEquals(1, result.entries.size)
    }

    /** ⑦ explain：来源域名、胜出原始分、被压制方来源与分数都出现在一句话说明里。 */
    @Test
    fun explain_reportsSourceAndSuppressed() {
        val result = SuggestionMerger.merge(
            query = "仁",
            providers = listOf(
                ref("字库", listOf(s(SuggestKind.Char, "ren", "仁", 700))),
                ref("字库补", listOf(s(SuggestKind.Char, "ren", "仁", 900))),
            ),
        )
        val trace = result.traces.values.single()
        val text = SuggestionExplain.explain(trace)

        assertTrue(text.contains("字库补"))
        assertTrue(text.contains("900"))
        assertTrue(text.contains("字库"))
        assertTrue(text.contains("700"))
    }

    /** ⑧ 空 providers：返空表与空留痕，不抛异常。 */
    @Test
    fun emptyProviders_returnsEmptyNoThrow() {
        val result = SuggestionMerger.merge(query = "x", providers = emptyList())
        assertEquals(0, result.entries.size)
        assertEquals(0, result.failures.size)
        assertEquals(0, result.skipped.size)
        assertEquals(0, result.traces.size)
    }

    /** 预算配额：已用次数达配额 → QUOTA_EXHAUSTED 拒绝。 */
    @Test
    fun budget_quotaExhausted_rejected() {
        val verdict = SuggestionBudget.evaluate(maxElapsedMs = 200, maxCalls = 1, elapsedMs = 0L, callsUsed = 1)
        assertEquals(true, verdict is SuggestionBudget.Verdict.Rejected)
        assertEquals(
            SuggestionBudget.RejectReason.QUOTA_EXHAUSTED,
            (verdict as SuggestionBudget.Verdict.Rejected).reason,
        )
    }

    /** 预算放行：耗时与次数均在配额内 → Allow。 */
    @Test
    fun budget_withinBudget_allowed() {
        assertEquals(true,
            SuggestionBudget.evaluate(maxElapsedMs = 200, maxCalls = 1, elapsedMs = 199L, callsUsed = 0)
                    is SuggestionBudget.Verdict.Allow,
        )
    }

    /** 越界分数夹回 0..1000，脏分不冲垮排序。 */
    @Test
    fun outOfRangeScore_clampedIntoRange() {
        val result = SuggestionMerger.merge(
            query = "x",
            providers = listOf(ref("字库", listOf(s(SuggestKind.Char, "c1", "仁", 5000)))),
        )
        assertEquals(1000, result.entries.single().score)
    }

    /** 确定性：同输入两次合并，条目分数次序与留痕逐字段一致。 */
    @Test
    fun deterministic_twoCallsEqual() {
        val providers = listOf(
            ref("字库", listOf(s(SuggestKind.Char, "c1", "春", 500))),
            ref("词库", listOf(s(SuggestKind.Ci, "w1", "春秋", 500))),
            ref("人物库", listOf(s(SuggestKind.Person, "p1", "春申君", 400))),
        )
        val first = SuggestionMerger.merge("春", providers)
        val second = SuggestionMerger.merge("春", providers)
        assertEquals(first.entries.map { it.id to it.score }, second.entries.map { it.id to it.score })
        assertEquals(first.traces.keys, second.traces.keys)
    }

    /** 空 label / 空 id 条目防御性丢弃，不计失败。 */
    @Test
    fun blankIdOrLabel_droppedQuietly() {
        val result = SuggestionMerger.merge(
            query = "x",
            providers = listOf(
                ref("字库", listOf(
                    s(SuggestKind.Char, "", "空id", 800),
                    s(SuggestKind.Char, "c2", "   ", 800),
                    s(SuggestKind.Char, "c3", "仁", 800),
                )),
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals("c3", result.entries.single().id)
        assertEquals(0, result.failures.size)
    }

    /** explain 无压制时只报来源与原始分，不出现压制分句。 */
    @Test
    fun explain_noSuppressed_simpleSentence() {
        val result = SuggestionMerger.merge(
            query = "x",
            providers = listOf(ref("字库", listOf(s(SuggestKind.Char, "c1", "仁", 800)))),
        )
        val text = SuggestionExplain.explain(result.traces.values.single())
        assertTrue(text.contains("字库"))
        assertFalse(text.contains("压制"))
    }
}
