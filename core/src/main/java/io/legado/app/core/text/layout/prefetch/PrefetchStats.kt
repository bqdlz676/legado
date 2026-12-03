package io.legado.app.core.text.layout.prefetch

/**
 * 预取调度运行统计只读快照。
 *
 * 〔口径〕[candidateCount] 为进入预算的候选数；[selectedCount] 为入选数；各 flag 计数只记
 * 实际发生一次裁决/截断/取消；[selectedBytes] 为入选总字节。快照与记账同源，导出后不得就地改计数。
 */
data class PrefetchStatsSnapshot(
    val candidateCount: Int,
    val selectedCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val byteCappedCount: Int,
    val pageCappedCount: Int,
    val cancelledCount: Int,
    val startedKeptCount: Int,
    val selectedBytes: Long,
)

/**
 * 预取调度统计记账。
 *
 * 为什么统计与裁决分离：评分、预算、取消、淘汰四处各有入口，分散自报会让口径漂移；
 * 单一计数器集中收口，对外只暴露只读快照，调试与回执不得就地改计数。
 */
class PrefetchStats {

    private var _candidateCount = 0
    private var _selectedCount = 0
    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _byteCappedCount = 0
    private var _pageCappedCount = 0
    private var _cancelledCount = 0
    private var _startedKeptCount = 0
    private var _selectedBytes = 0L

    /** 候选进入预算一次。 */
    fun recordCandidate() { _candidateCount += 1 }

    /** 一页入选；附带该页字节并入入选总字节。 */
    fun recordSelected(bytes: Long) {
        _selectedCount += 1
        _selectedBytes += bytes.coerceAtLeast(0L)
    }

    /** 非法键或非法预算上限一次。 */
    fun recordInvalid() { _invalidCount += 1 }

    /** 负速度被钳 0 一次。 */
    fun recordClamped() { _clampedCount += 1 }

    /** 字节预算先耗尽截断一次。 */
    fun recordByteCapped() { _byteCappedCount += 1 }

    /** 条数预算先耗尽截断一次。 */
    fun recordPageCapped() { _pageCappedCount += 1 }

    /** 一个未开始任务被取消。 */
    fun recordCancelled() { _cancelledCount += 1 }

    /** 一个已开始任务被保留。 */
    fun recordStartedKept() { _startedKeptCount += 1 }

    /** 只读快照。 */
    fun snapshot(): PrefetchStatsSnapshot = PrefetchStatsSnapshot(
        candidateCount = _candidateCount,
        selectedCount = _selectedCount,
        invalidCount = _invalidCount,
        clampedCount = _clampedCount,
        byteCappedCount = _byteCappedCount,
        pageCappedCount = _pageCappedCount,
        cancelledCount = _cancelledCount,
        startedKeptCount = _startedKeptCount,
        selectedBytes = _selectedBytes,
    )
}
