package io.legado.app.core.text.layout.excerpt

/**
 * 书摘归并链路运行统计：输入 / 输出条数、非法与钳制次数、去重丢弃数、合并组数、
 * 含批注条数、输出总字数。
 *
 * 〔记账口径〕计数与实现分离：合并、去重、排序三层各自出结果，集中由本件收口，避免各模块
 * 自报口径漂移；对外只暴露只读快照，回执不得就地改计数。空输入给全零，不抛空指针。
 */
class ExcerptStats {

    private var _inputCount = 0
    private var _outputCount = 0
    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _dedupDropped = 0
    private var _mergeGroupCount = 0
    private var _annotatedCount = 0
    private var _outputChars = 0

    /** 原始输入一条；同时判非法区间，非法计入 [invalidCount]。 */
    fun recordInput(mark: Mark) {
        _inputCount += 1
        if (mark.invalid) _invalidCount += 1
    }

    /** 记一次合并调用：阈值被钳制累加 1，合并组数并入总账。 */
    fun recordMergeCall(clamped: Boolean, mergeGroupCount: Int) {
        if (clamped) _clampedCount += 1
        _mergeGroupCount += mergeGroupCount
    }

    /** 记去重丢弃条数（批量传入，与 [MarkDedupResult.dropped] 对账）。 */
    fun recordDedupDropped(count: Int) {
        _dedupDropped += count
    }

    /** 记一条最终输出：含批注计数 +1，输出字数按半开区间长度累加；非法长度不计负字。 */
    fun recordOutput(mark: Mark) {
        _outputCount += 1
        if (mark.hasNote) _annotatedCount += 1
        _outputChars += maxOf(0, mark.length)
    }

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): ExcerptStatsSnapshot =
        ExcerptStatsSnapshot(
            inputCount = _inputCount,
            outputCount = _outputCount,
            invalidCount = _invalidCount,
            clampedCount = _clampedCount,
            dedupDropped = _dedupDropped,
            mergeGroupCount = _mergeGroupCount,
            annotatedCount = _annotatedCount,
            outputChars = _outputChars,
        )
}

/**
 * 只读统计快照：八个口径与 [ExcerptStats] 一一对应。
 *
 * @property inputCount 原始输入条数。
 * @property outputCount 最终输出条数。
 * @property invalidCount 非法区间条数（`end ≤ start`）。
 * @property clampedCount 合并阈值被钳制（`maxGapChars < 0`）的调用次数。
 * @property dedupDropped 去重丢弃条数。
 * @property mergeGroupCount 发生合并的组数（每组 ≥2 条并成 1 条）。
 * @property annotatedCount 输出中带批注的条数。
 * @property outputChars 输出总字数（半开区间长度之和，非法长度不计负字）。
 */
data class ExcerptStatsSnapshot(
    val inputCount: Int,
    val outputCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val dedupDropped: Int,
    val mergeGroupCount: Int,
    val annotatedCount: Int,
    val outputChars: Int,
)
