package io.legado.app.core.text.layout.readpos

/**
 * 阅读位置台账统计只读快照。
 *
 * @property entryCount 当前台账条目数（最近一次采样）。
 * @property invalidCount 非法输入次数（台账 null 或槽非法跳过）。
 * @property assumedCount 时间戳不可信（≤0 归 0）的入册槽数。
 * @property noPageCount 只知章不知页的入册槽数。
 * @property replacedCount 同书顶替次数。
 * @property appendedCount 新书追加次数。
 * @property evictedCount 被淘汰条目次数。
 * @property hitCount 取回命中次数。
 * @property missCount 取回未命中次数。
 * @property chapterOnlyCount 命中但只能落章首次数。
 * @property staleStampCount 命中但时间戳为 0 次数。
 * @property otherBookCount 跨书对比次数。
 * @property sameSpotCount 同页对比次数。
 * @property sameChapterCount 同章跨页对比次数。
 * @property otherChapterCount 跨章对比次数。
 * @property averageEntries 历次采样台账条目数的均值；无采样记 0.0。
 * @property evictedBookCount 被淘汰书号去重数。
 */
data class ReadPosStatsSnapshot(
    val entryCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val noPageCount: Int,
    val replacedCount: Int,
    val appendedCount: Int,
    val evictedCount: Int,
    val hitCount: Int,
    val missCount: Int,
    val chapterOnlyCount: Int,
    val staleStampCount: Int,
    val otherBookCount: Int,
    val sameSpotCount: Int,
    val sameChapterCount: Int,
    val otherChapterCount: Int,
    val averageEntries: Double,
    val evictedBookCount: Int,
)

/**
 * 阅读位置统计记账；对外只暴露只读快照，计数不可就地回改。
 *
 * 为什么统计与裁决分离：记账、取回、对比三处各有入口，分散自报会让口径漂移；
 * 单一计数器集中收口，供调试、回执与「上次读到别处」提示同源取数。
 */
class ReadPosStats {

    private var _entryCount = 0
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _noPageCount = 0
    private var _replacedCount = 0
    private var _appendedCount = 0
    private var _evictedCount = 0
    private var _hitCount = 0
    private var _missCount = 0
    private var _chapterOnlyCount = 0
    private var _staleStampCount = 0
    private var _otherBookCount = 0
    private var _sameSpotCount = 0
    private var _sameChapterCount = 0
    private var _otherChapterCount = 0
    private var _sampleSum = 0L
    private var _sampleCount = 0L
    private val _evictedBooks = mutableSetOf<String>()

    /** 非法输入一次：台账 null 或槽非法。 */
    fun recordInvalid() { _invalidCount += 1 }

    /** 入册槽时间戳不可信一次。 */
    fun recordAssumed() { _assumedCount += 1 }

    /** 入册槽只知章不知页一次。 */
    fun recordNoPage() { _noPageCount += 1 }

    /** 同书旧条目被顶替一次。 */
    fun recordReplaced() { _replacedCount += 1 }

    /** 新书追加入册一次。 */
    fun recordAppended() { _appendedCount += 1 }

    /** 一条目被淘汰；书号并入去重集。 */
    fun recordEvicted(bookKey: String) {
        _evictedCount += 1
        if (bookKey.isNotBlank()) _evictedBooks += bookKey
    }

    /** 取回命中一次。 */
    fun recordHit() { _hitCount += 1 }

    /** 取回未命中一次。 */
    fun recordMiss() { _missCount += 1 }

    /** 命中但只能落章首一次。 */
    fun recordChapterOnly() { _chapterOnlyCount += 1 }

    /** 命中但时间戳为 0 一次。 */
    fun recordStaleStamp() { _staleStampCount += 1 }

    /** 跨书对比一次。 */
    fun recordOtherBook() { _otherBookCount += 1 }

    /** 同页对比一次。 */
    fun recordSameSpot() { _sameSpotCount += 1 }

    /** 同章跨页对比一次。 */
    fun recordSameChapter() { _sameChapterCount += 1 }

    /** 跨章对比一次。 */
    fun recordOtherChapter() { _otherChapterCount += 1 }

    /** 入册槽自带标志入账（assumed / noPage）。 */
    fun recordSlot(slot: Slot) {
        if (slot.assumed) recordAssumed()
        if (slot.noPage) recordNoPage()
    }

    /** 采样一次当前台账条目数；供均值口径。 */
    fun sampleEntries(entryCount: Int) {
        _entryCount = entryCount
        _sampleSum += entryCount.coerceAtLeast(0).toLong()
        _sampleCount += 1
    }

    /** 只读快照。 */
    fun snapshot(): ReadPosStatsSnapshot {
        val average = if (_sampleCount > 0) _sampleSum.toDouble() / _sampleCount else 0.0
        return ReadPosStatsSnapshot(
            entryCount = _entryCount,
            invalidCount = _invalidCount,
            assumedCount = _assumedCount,
            noPageCount = _noPageCount,
            replacedCount = _replacedCount,
            appendedCount = _appendedCount,
            evictedCount = _evictedCount,
            hitCount = _hitCount,
            missCount = _missCount,
            chapterOnlyCount = _chapterOnlyCount,
            staleStampCount = _staleStampCount,
            otherBookCount = _otherBookCount,
            sameSpotCount = _sameSpotCount,
            sameChapterCount = _sameChapterCount,
            otherChapterCount = _otherChapterCount,
            averageEntries = average,
            evictedBookCount = _evictedBooks.size,
        )
    }
}
