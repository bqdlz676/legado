package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictCandidateMerger] 候选聚合单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 覆盖分组归一（首尾空白 / 全角半角 / 大小写折叠）、同名合并、优先级取首与同优先级保首现、
 * 被压计数、上限截断与恰长不截、跨词典同释义去重、全重复态、空集、非法拒绝（空名 / 超长 /
 * 负条数）、幂等、打乱输入结果一致、跨词典多条、首现次序稳定、常量口径；每条用例标注
 * 「改坏哪条规则会红」。
 */
class DictCandidateMergerTest {

    /** 取 Merged 分支；非该态直接红，避免空断言。 */
    private fun merged(state: DictCandidateState): DictCandidateState.Merged {
        assertTrue(state is DictCandidateState.Merged)
        return state as DictCandidateState.Merged
    }

    /** 取 AllDuplicates 分支；非该态直接红。 */
    private fun allDuplicates(state: DictCandidateState): DictCandidateState.AllDuplicates {
        assertTrue(state is DictCandidateState.AllDuplicates)
        return state as DictCandidateState.AllDuplicates
    }

    /** 取 Capped 分支；非该态直接红。 */
    private fun capped(state: DictCandidateState): DictCandidateState.Capped {
        assertTrue(state is DictCandidateState.Capped)
        return state as DictCandidateState.Capped
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(state: DictCandidateState): DictCandidateState.Rejected {
        assertTrue(state is DictCandidateState.Rejected)
        return state as DictCandidateState.Rejected
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(state: DictCandidateState): DictCandidateState.Empty {
        assertTrue(state is DictCandidateState.Empty)
        return state as DictCandidateState.Empty
    }

    /** 构造候选；[senses] 长度即释义条数，保持入参自洽。 */
    private fun cand(
        name: String,
        source: String,
        priority: Int,
        senses: List<String> = emptyList(),
    ): DictCandidate = DictCandidate(
        name = name,
        sourceId = source,
        priority = priority,
        senseCount = senses.size,
        senses = senses,
    )

    // ---- 常量口径 ----

    /** 上限口径与任务书 / 对齐值一致；改坏常量会红。 */
    @Test
    fun constantsMatchSpec() {
        assertEquals(200, DictCandidateLimits.MAX_CANDIDATES)
        assertEquals(60, DictCandidateLimits.MAX_NAME_LENGTH)
    }

    // ---- 空集 ----

    /** 空输入落空态，带原因不返空 list；改坏空集分支会红。 */
    @Test
    fun emptyInputIsEmptyState() {
        val e = empty(DictCandidateMerger.merge(emptyList()))
        assertTrue(e.reason.isNotEmpty())
    }

    // ---- 同名合并与归一 ----

    /** 首尾空白差异归一后同名合并为一条；改坏首尾空白裁剪会红。 */
    @Test
    fun trimVariantsMergeIntoOne() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-a", 1),
                    cand("  春秋 ", "src-b", 2),
                    cand("左传", "src-car", 1),
                ),
            ),
        )
        assertEquals(2, result.candidateCount)
        assertEquals("春秋", result.candidates.first().normalizedKey)
    }

    /** 全角字母 / 半角字母归一后同名；改坏全角转半角会红。 */
    @Test
    fun fullwidthHalfwidthMergeIntoOne() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("Ａｐｐｌｅ", "src-a", 1),
                    cand("Apple", "src-b", 2),
                    cand("左传", "src-car", 1),
                ),
            ),
        )
        assertEquals(2, result.candidateCount)
        assertEquals("apple", result.candidates.first().normalizedKey)
    }

    /** 大小写折叠后同名；改坏大小写折叠会红。 */
    @Test
    fun caseFoldingMergeIntoOne() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("Apple", "src-a", 1),
                    cand("apple", "src-b", 2),
                    cand("APPLE", "src-c", 3),
                    cand("左传", "src-car", 1),
                ),
            ),
        )
        assertEquals(2, result.candidateCount)
        assertEquals("apple", result.candidates.first().normalizedKey)
    }

    // ---- 优先级取首 ----

    /** 同名跨来源：保留优先级数字小者；改坏优先级降序会红。 */
    @Test
    fun keepsHigherPrioritySource() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-low", 5),
                    cand("春秋", "src-high", 1),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        assertEquals("src-high", result.candidates.first().sourceId)
        assertEquals(1, result.candidates.first().priority)
    }

    /** 同优先级保首现者；改坏同优先级稳定口径会红。 */
    @Test
    fun samePriorityKeepsFirstOccurrence() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-first", 2),
                    cand("春秋", "src-second", 2),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        assertEquals("src-first", result.candidates.first().sourceId)
    }

    /** 被压候选计数不丢：三条同名压掉两条，suppressedCount=2；改坏被压计数会红。 */
    @Test
    fun suppressedCountTracked() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-a", 3),
                    cand("春秋", "src-b", 1),
                    cand("春秋", "src-c", 2),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        assertEquals(2, result.candidateCount)
        assertEquals(2, result.suppressedCount)
        assertEquals(setOf("src-a", "src-c"), result.candidates.first().suppressedSources.toSet())
    }

    // ---- 跨词典多条 ----

    /** 三个词典命中同一词条：胜者留、被压来源可回源，释义跨源合并；改坏跨源聚合会红。 */
    @Test
    fun multipleSourcesMergedWithTrace() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("左传", "dict-zuo", 2, listOf("编年体史书")),
                    cand("左传", "dict-bai", 1, listOf("春秋左氏传")),
                    cand("左传", "dict-yu", 3, listOf("儒家十三经之一")),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        val winner = result.candidates.first()
        assertEquals("dict-bai", winner.sourceId)
        assertEquals(3, winner.senseCount)
        assertEquals(
            listOf("春秋左氏传", "编年体史书", "儒家十三经之一"),
            winner.senses,
        )
        assertEquals(2, result.suppressedCount)
    }

    // ---- 同释义去重 ----

    /** 跨词典释义文本完全相同：只留首现，释义去重事件留痕；改坏同释义去重会红。 */
    @Test
    fun identicalSenseDeduplicatedAcrossSources() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("晋", "dict-a", 1, listOf("诸侯国名", "山西省简称")),
                    cand("晋", "dict-b", 2, listOf("诸侯国名")),
                    cand("左传", "src-car", 1),
                ),
            ),
        )
        val winner = result.candidates.first()
        assertEquals(2, winner.senseCount)
        assertEquals(listOf("诸侯国名", "山西省简称"), winner.senses)
        assertTrue(
            result.events.any { it is DictCandidateEvent.SenseSuppressed && it.senseText == "诸侯国名" },
        )
    }

    /** 去重后释义条数与清单长度一致；改坏 senseCount 同步会红。 */
    @Test
    fun senseCountMatchesSurvivingSenses() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("抽", "dict-a", 1, listOf("拔出", "引出")),
                    cand("抽", "dict-b", 2, listOf("拔出")),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        val winner = result.candidates.first()
        assertEquals(winner.senses.size, winner.senseCount)
        assertEquals(2, winner.senseCount)
    }

    // ---- 上限截断 ----

    /** 201 条不同候选超 200 上限：保留前 200，第 201 条落截断态并进事件；改坏截断闸会红。 */
    @Test
    fun overLimitCappedAndTraced() {
        val input = (0..200).map { cand("词$it", "src-$it", it) }
        val result = capped(DictCandidateMerger.merge(input))
        assertEquals(201, result.totalCount)
        assertEquals(DictCandidateLimits.MAX_CANDIDATES, result.candidates.size)
        assertEquals(1, result.cappedCount)
        assertTrue(
            result.events.any { it is DictCandidateEvent.CandidateTruncated && it.key == "词200" },
        )
    }

    /** 恰好 200 条不截断，落合并态；边界放宽 / 收紧会红。 */
    @Test
    fun exactlyLimitNotCapped() {
        val input = (0 until DictCandidateLimits.MAX_CANDIDATES).map { cand("词$it", "src-$it", it) }
        val result = merged(DictCandidateMerger.merge(input))
        assertEquals(DictCandidateLimits.MAX_CANDIDATES, result.candidateCount)
    }

    // ---- 全重复态 ----

    /** 整批仅一个重复词名 → 全重复态，携带重复键；改坏全重复判定会红。 */
    @Test
    fun allDuplicatesStateCarriesKeys() {
        val result = allDuplicates(
            DictCandidateMerger.merge(
                listOf(
                    cand("apple", "src-a", 1),
                    cand("Apple", "src-b", 2),
                ),
            ),
        )
        assertEquals(listOf("apple"), result.duplicateKeys)
        assertEquals(1, result.candidates.size)
        assertEquals(1, result.suppressedCount)
    }

    /** 重复词 + 单现词混合 → 落普通合并态，不落全重复；改坏全重复边界会红。 */
    @Test
    fun mixedRepeatedAndSingletonIsMerged() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("apple", "src-a", 1),
                    cand("apple", "src-b", 2),
                    cand("banana", "src-c", 1),
                ),
            ),
        )
        assertEquals(2, result.candidateCount)
    }

    // ---- 非法拒绝 ----

    /** 空名（纯空白）整批拒绝，逐条记原因；改坏空名闸会红。 */
    @Test
    fun blankNameRejected() {
        val bad = rejected(
            DictCandidateMerger.merge(listOf(cand("   ", "src-a", 1))),
        )
        assertEquals(1, bad.offenses.size)
        assertTrue(bad.offenses.first().reason.contains("空名"))
    }

    /** 超长名（归一后 61 字符）整批拒绝，记录实际长度；改坏长度闸会红。 */
    @Test
    fun overlongNameRejected() {
        val long = "字".repeat(DictCandidateLimits.MAX_NAME_LENGTH + 1)
        val bad = rejected(DictCandidateMerger.merge(listOf(cand(long, "src-a", 1))))
        assertEquals(1, bad.offenses.size)
        assertTrue(bad.offenses.first().reason.contains("超长名"))
    }

    /** 恰好上限长度不拒绝；边界放宽 / 收紧会红。 */
    @Test
    fun nameExactlyLimitNotRejected() {
        val exact = "字".repeat(DictCandidateLimits.MAX_NAME_LENGTH)
        val result = merged(DictCandidateMerger.merge(listOf(cand(exact, "src-a", 1))))
        assertEquals(1, result.candidateCount)
    }

    /** 负释义条数判非法拒绝；改坏负条数防御会红。 */
    @Test
    fun negativeSenseCountRejected() {
        val bad = rejected(
            DictCandidateMerger.merge(
                listOf(DictCandidate("春秋", "src-a", 1, senseCount = -1, senses = emptyList())),
            ),
        )
        assertTrue(bad.offenses.first().reason.contains("释义条数"))
    }

    /** 合法 + 非法混合：整批拒绝，不偷偷合并合法条目；改坏整批拒绝口径会红。 */
    @Test
    fun mixedValidAndInvalidWholeBatchRejected() {
        val bad = rejected(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-a", 1),
                    cand("", "src-b", 2),
                ),
            ),
        )
        assertEquals(1, bad.offenses.size)
        assertEquals("src-b", bad.offenses.first().sourceId)
    }

    // ---- 确定性 / 稳定性 ----

    /** 同输入两次调用结论逐字段一致；引入随机 / 可变状态会红。 */
    @Test
    fun repeatedCallIsIdempotent() {
        val input = listOf(
            cand("晋", "dict-a", 2, listOf("诸侯国名")),
            cand("晋", "dict-b", 1, listOf("山西省简称")),
            cand("左传", "dict-c", 1, listOf("编年体史书")),
            cand("抽", "dict-d", 3, listOf("拔出")),
        )
        assertEquals(DictCandidateMerger.merge(input), DictCandidateMerger.merge(input))
    }

    /** 打乱输入次序：胜者与存活集合一致（顺序按首现键，不依赖 hash 序）；改坏稳定性会红。 */
    @Test
    fun shuffledInputGivesSameResult() {
        val orderA = listOf(
            cand("晋", "dict-a", 2, listOf("诸侯国名")),
            cand("晋", "dict-b", 1, listOf("山西省简称")),
            cand("左传", "dict-c", 1, listOf("编年体史书")),
        )
        val orderB = listOf(
            cand("左传", "dict-c", 1, listOf("编年体史书")),
            cand("晋", "dict-b", 1, listOf("山西省简称")),
            cand("晋", "dict-a", 2, listOf("诸侯国名")),
        )
        val resultA = merged(DictCandidateMerger.merge(orderA))
        val resultB = merged(DictCandidateMerger.merge(orderB))
        // prod KDoc〔稳定性〕：打乱输入次序，胜者与存活集合一致；输出次序随首现，跨输入不比序。
        assertEquals(
            resultA.candidates.map { it.normalizedKey }.toSet(),
            resultB.candidates.map { it.normalizedKey }.toSet(),
        )
        assertEquals(
            resultA.candidates.map { it.sourceId }.toSet(),
            resultB.candidates.map { it.sourceId }.toSet(),
        )
        assertEquals(resultA.suppressedCount, resultB.suppressedCount)
    }

    /** 输出分组键按首现次序排列，不被 hash 序重排；改坏稳定排序会红。 */
    @Test
    fun groupOrderFollowsFirstOccurrence() {
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("丙", "src-c", 1),
                    cand("甲", "src-a", 1),
                    cand("乙", "src-b", 1),
                ),
            ),
        )
        assertEquals(listOf("丙", "甲", "乙"), result.candidates.map { it.normalizedKey })
    }
}
