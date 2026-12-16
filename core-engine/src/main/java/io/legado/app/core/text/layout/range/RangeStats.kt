package io.legado.app.core.text.layout.range

/**
 * 选区几何一趟运行的计数回放：输入 / 合并后区间数，各类留痕次数，字数与长度口径。
 *
 * 〔记账口径〕计数与实现分离：区间构造、逐行拆分、合并三个动作散在本包三件，
 * 集中由本件收口，避免各模块自报口径漂移；对外只暴露只读快照，回执不得就地改计数。
 * 纯 JVM，不持平台句柄。
 *
 * 〔长度口径〕区间字数由逐行片段长度回灌（[recordRangeLength]）；平均长度 =
 * 总字数 / 合并后区间数，合并后为空表时平均与最长均为 0。
 */
class RangeStats {

    private var _inputRanges = 0
    private var _mergedRanges = 0
    private var _invalid = 0
    private var _reversed = 0
    private var _collapsed = 0
    private var _overEnd = 0
    private var _merged = 0
    private var _duplicate = 0
    private var _empty = 0
    private var _overCap = 0
    private var _totalChars = 0
    private var _maxLength = 0

    /** 记录输入区间条数。 */
    fun recordInputRanges(count: Int) {
        _inputRanges = count
    }

    /** 记录合并后区间条数。 */
    fun recordMergedRanges(count: Int) {
        _mergedRanges = count
    }

    /** 记录一条任一端锚点无效的区间。 */
    fun recordInvalid() {
        _invalid += 1
    }

    /** 记录一次起止颠倒换位。 */
    fun recordReversed() {
        _reversed += 1
    }

    /** 记录一次点选（两端重合）。 */
    fun recordCollapsed() {
        _collapsed += 1
    }

    /** 记录一次末片段尾偏移超行末钳制。 */
    fun recordOverEnd() {
        _overEnd += 1
    }

    /** 记录一条被并入既有区间的输入。 */
    fun recordMerged() {
        _merged += 1
    }

    /** 记录一条与既有区间完全重合的重复输入。 */
    fun recordDuplicate() {
        _duplicate += 1
    }

    /** 记录一次空输入。 */
    fun recordEmpty() {
        _empty += 1
    }

    /** 记录一次输入条数超上限。 */
    fun recordOverCap() {
        _overCap += 1
    }

    /** 回灌一条区间（或片段）的字数；累计总字数并抬升最长记录。非正长度不计。 */
    fun recordRangeLength(length: Int) {
        if (length <= 0) return
        _totalChars += length
        if (length > _maxLength) _maxLength = length
    }

    /** 取当前计数快照；返回值与内部计数脱钩，后续累加不回改快照。 */
    fun snapshot(): RangeStatsSnapshot = RangeStatsSnapshot(
        inputRanges = _inputRanges,
        mergedRanges = _mergedRanges,
        invalid = _invalid,
        reversed = _reversed,
        collapsed = _collapsed,
        overEnd = _overEnd,
        merged = _merged,
        duplicate = _duplicate,
        empty = _empty,
        overCap = _overCap,
        totalChars = _totalChars,
        avgLength = if (_mergedRanges > 0) _totalChars.toDouble() / _mergedRanges else 0.0,
        maxLength = _maxLength,
    )
}

/** 计数快照：口径与 [RangeStats] 内部逐项对齐；快照后再记账不回改本对象。 */
data class RangeStatsSnapshot(
    val inputRanges: Int,
    val mergedRanges: Int,
    val invalid: Int,
    val reversed: Int,
    val collapsed: Int,
    val overEnd: Int,
    val merged: Int,
    val duplicate: Int,
    val empty: Int,
    val overCap: Int,
    val totalChars: Int,
    val avgLength: Double,
    val maxLength: Int,
)
