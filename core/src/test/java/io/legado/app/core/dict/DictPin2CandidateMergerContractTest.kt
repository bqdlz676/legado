package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictCandidateMerger] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [DictCandidateMerger] / [DictCandidateState] 既有公开入口
 * 未被既有 [DictCandidateMergerTest] 钉死的决策分支逐条钉住：每条断言注释标注被 pin 的源码文件与行号。
 * 阈值沿用 [DictCandidateLimits] 当前取值，源码常量无注释处注明「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕Submitted 事件回源输入条数、同名被压事件留痕胜者 / 被压来源、全角数字归一、内部空白压一、
 * 多条非法候选逐条记 offense、截断条数守恒、全重复键首现次序、负释义条数拒绝回源。
 */
class DictPin2CandidateMergerContractTest {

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

    // ---- 事件回源 ----

    /** Submitted 事件记录原始输入条数，与批次规模一致。 */
    @Test
    fun pin_submittedEventRecordsInputCount() {
        // DictCandidateMerger.kt:54 events += DictCandidateEvent.Submitted(input.size)
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-a", 1),
                    cand("左传", "src-b", 2),
                    cand("春秋", "src-c", 3),
                ),
            ),
        )
        val submitted = result.events.filterIsInstance<DictCandidateEvent.Submitted>().single()
        assertEquals(3, submitted.inputCount)
    }

    /** 同名被压事件逐条留痕：记下分组键、胜者来源与被压来源，可回源比对。 */
    @Test
    fun pin_sameNameSuppressedEventTracesKeptAndSuppressedSource() {
        // DictCandidateMerger.kt:97-101 SameNameSuppressed(key, keptSource, suppressedSource)
        // DictCandidateMerger.kt:72-75 优先级数字小者胜
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-low", 5),
                    cand("春秋", "src-high", 1),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        val event = result.events
            .filterIsInstance<DictCandidateEvent.SameNameSuppressed>()
            .single()
        assertEquals("春秋", event.key)
        assertEquals("src-high", event.keptSource)
        assertEquals("src-low", event.suppressedSource)
    }

    // ---- 词名归一：全角数字 / 内部空白 ----

    /** 全角数字归一到半角键，与半角写法落到同一分组；全角字母既有件已钉，本件补数字区间。 */
    @Test
    fun pin_fullwidthDigitsMergedAfterNormalization() {
        // DictCandidateMerger.kt:202 全角数字区 0xFF10..0xFF19 减 0xFEE0 转半角
        // DictCandidateMerger.kt:194 归一结果即分组键
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("１２３", "src-a", 1),
                    cand("123", "src-b", 2),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        assertEquals(2, result.candidateCount)
        assertEquals("123", result.candidates.first().normalizedKey)
    }

    /** 内部连续空白压成单空格：多空格与单空格归一后同名合并为一条。 */
    @Test
    fun pin_internalWhitespaceCollapsedKey() {
        // DictCandidateMerger.kt:194 replace(Regex("\\s+"), " ") 内部连续空白压一
        val result = merged(
            DictCandidateMerger.merge(
                listOf(
                    cand("春  秋", "src-a", 1),
                    cand("春 秋", "src-b", 2),
                    cand("晋", "src-car", 1),
                ),
            ),
        )
        assertEquals(2, result.candidateCount)
        assertEquals("春 秋", result.candidates.first().normalizedKey)
    }

    // ---- 拒绝闸：多条非法逐条留痕 ----

    /** 合法 + 多条非法混合：整批拒绝，非法候选逐条记 offense，不偷偷合并合法条目。 */
    @Test
    fun pin_multipleOffensesRecordedPerBadCandidate() {
        // DictCandidateMerger.kt:45 mapNotNull { validate(it) } 逐条收集
        // DictCandidateMerger.kt:47-50 Rejected.offenses 逐条带来源与原始词名
        val long = "字".repeat(DictCandidateLimits.MAX_NAME_LENGTH + 1)
        val result = rejected(
            DictCandidateMerger.merge(
                listOf(
                    cand("春秋", "src-ok", 1),
                    cand("   ", "src-blank", 2),
                    cand(long, "src-long", 3),
                ),
            ),
        )
        assertEquals(2, result.offenses.size)
        assertEquals(setOf("src-blank", "src-long"), result.offenses.map { it.sourceId }.toSet())
    }

    // ---- 上限截断：条数守恒 ----

    /** 截断态 totalCount = 保留条数 + 被截条数；被截候选逐条进截断事件，不静默丢。 */
    @Test
    fun pin_cappedCountConservesTotalCount() {
        // DictCandidateMerger.kt:121-123 take/drop 按首现次序；L125 CandidateTruncated 逐条留痕
        // DictCandidateMerger.kt:132-133 totalCount / cappedCount 与保留清单一致
        val input = (0..DictCandidateLimits.MAX_CANDIDATES).map { cand("词$it", "src-$it", it) }
        val result = capped(DictCandidateMerger.merge(input))
        assertEquals(DictCandidateLimits.MAX_CANDIDATES + 1, result.totalCount)
        assertEquals(DictCandidateLimits.MAX_CANDIDATES, result.candidates.size)
        assertEquals(1, result.cappedCount)
        assertEquals(result.totalCount, result.candidates.size + result.cappedCount)
        assertTrue(
            result.events.any { it is DictCandidateEvent.CandidateTruncated && it.key == "词200" },
        )
    }

    // ---- 全重复态：重复键首现次序 ----

    /** 两组全重复候选：duplicateKeys 按分组首现次序排列，不被 hash 序重排。 */
    @Test
    fun pin_allDuplicateKeysFollowFirstOccurrenceOrder() {
        // DictCandidateMerger.kt:116-118 全重复判定；L140 duplicateKeys 首现次序
        val result = allDuplicates(
            DictCandidateMerger.merge(
                listOf(
                    cand("晋", "src-a", 1),
                    cand("晋", "src-b", 2),
                    cand("甲", "src-c", 1),
                    cand("甲", "src-d", 2),
                ),
            ),
        )
        assertEquals(listOf("晋", "甲"), result.duplicateKeys)
        assertEquals(2, result.candidates.size)
    }

    /** 负释义条数判非法拒绝，offense 回源问题来源；空名 / 超长闸通过后才查条数闸。 */
    @Test
    fun pin_negativeSenseCountRejectedWithSourceTrace() {
        // DictCandidateMerger.kt:176-182 senseCount < 0 落 RejectionOffense，记来源与原始词名
        val bad = rejected(
            DictCandidateMerger.merge(
                listOf(
                    DictCandidate(
                        name = "春秋",
                        sourceId = "src-bad",
                        priority = 1,
                        senseCount = -1,
                        senses = emptyList(),
                    ),
                ),
            ),
        )
        assertEquals(1, bad.offenses.size)
        assertEquals("src-bad", bad.offenses.first().sourceId)
        assertTrue(bad.offenses.first().reason.contains("释义条数"))
    }
}
