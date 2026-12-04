package io.legado.app.core.text.layout.bookmark

/**
 * 书签表统计只读快照。
 *
 * @property bookmarkCount 当前书签数（最近一次采样）。
 * @property invalidCount 章序 <0 被跳过次数。
 * @property clampedCount 偏移为负钳 0 的书签数。
 * @property autoTitledCount 标题空白自动命名的书签数。
 * @property titleTrimmedCount 标题超长截断次数。
 * @property mergedCount 同位置合并次数。
 * @property addedCount 新位置追加次数。
 * @property evictedCount 被淘汰书签条数。
 * @property assumedCount 上限不可信回落默认值次数。
 * @property notFoundCount 定位 id 不存在次数。
 * @property emptyTitleCount 改名空白标题拒绝次数。
 * @property renamedCount 改名成功次数。
 * @property movedCount 排序后位置变化的书签条数累计。
 * @property undoableCount 删除入撤销槽次数。
 * @property nothingToUndoCount 撤销槽空尝试撤销次数。
 * @property restoredCount 撤销插回成功次数。
 * @property averagePerChapter 每章平均书签数；无采样记 0.0。
 * @property longestTitleLength 最长标题字数；无书签记 0。
 */
data class BookmarkStatsSnapshot(
    val bookmarkCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val autoTitledCount: Int,
    val titleTrimmedCount: Int,
    val mergedCount: Int,
    val addedCount: Int,
    val evictedCount: Int,
    val assumedCount: Int,
    val notFoundCount: Int,
    val emptyTitleCount: Int,
    val renamedCount: Int,
    val movedCount: Int,
    val undoableCount: Int,
    val nothingToUndoCount: Int,
    val restoredCount: Int,
    val averagePerChapter: Double,
    val longestTitleLength: Int,
)

/**
 * 书签统计记账；对外只暴露只读快照，计数不可就地回改。
 *
 * 为什么统计与裁决分离：增改、改名、排序、删除撤销四处各有入口，分散自报会让
 * 口径漂移；单一计数器集中收口，供调试与上层提示同源取数。
 */
class BookmarkStats {

    private var _bookmarkCount = 0
    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _autoTitledCount = 0
    private var _titleTrimmedCount = 0
    private var _mergedCount = 0
    private var _addedCount = 0
    private var _evictedCount = 0
    private var _assumedCount = 0
    private var _notFoundCount = 0
    private var _emptyTitleCount = 0
    private var _renamedCount = 0
    private var _movedCount = 0
    private var _undoableCount = 0
    private var _nothingToUndoCount = 0
    private var _restoredCount = 0
    private var _chapterCount = 0
    private var _longestTitleLength = 0

    /** 非法输入一次：章序 <0 跳过。 */
    fun recordInvalid() { _invalidCount += 1 }

    /** 入表书签偏移曾为负一次。 */
    fun recordClamped() { _clampedCount += 1 }

    /** 入表书签标题曾为空白一次。 */
    fun recordAutoTitled() { _autoTitledCount += 1 }

    /** 标题超长截断一次。 */
    fun recordTitleTrimmed() { _titleTrimmedCount += 1 }

    /** 同位置合并一次。 */
    fun recordMerged() { _mergedCount += 1 }

    /** 新位置追加一次。 */
    fun recordAdded() { _addedCount += 1 }

    /** 一批书签被淘汰 n 条。 */
    fun recordEvicted(n: Int) { _evictedCount += n.coerceAtLeast(0) }

    /** 上限不可信回落默认值一次。 */
    fun recordAssumed() { _assumedCount += 1 }

    /** 定位 id 不存在一次。 */
    fun recordNotFound() { _notFoundCount += 1 }

    /** 改名空白标题拒绝一次。 */
    fun recordEmptyTitle() { _emptyTitleCount += 1 }

    /** 改名成功一次。 */
    fun recordRenamed() { _renamedCount += 1 }

    /** 排序后位置变化书签 n 条入账。 */
    fun recordMoved(n: Int) { _movedCount += n.coerceAtLeast(0) }

    /** 删除入撤销槽一次。 */
    fun recordUndoable() { _undoableCount += 1 }

    /** 撤销槽空尝试撤销一次。 */
    fun recordNothingToUndo() { _nothingToUndoCount += 1 }

    /** 撤销插回成功一次。 */
    fun recordRestored() { _restoredCount += 1 }

    /** 入表书签自带标志入账（clamped / autoTitled / titleTrimmed）。 */
    fun recordMark(mark: Mark) {
        if (mark.clamped) recordClamped()
        if (mark.autoTitled) recordAutoTitled()
        if (mark.titleTrimmed) recordTitleTrimmed()
    }

    /** 采样一次当前表：书签数、涉及章数、最长标题字数；供均值口径。 */
    fun sample(list: List<Mark>) {
        _bookmarkCount = list.size
        _chapterCount = list.map { it.chapterIndex }.distinct().size
        _longestTitleLength = list.maxOfOrNull { it.title.length } ?: 0
    }

    /** 只读快照。 */
    fun snapshot(): BookmarkStatsSnapshot {
        val average = if (_bookmarkCount > 0 && _chapterCount > 0) {
            _bookmarkCount.toDouble() / _chapterCount
        } else {
            0.0
        }
        return BookmarkStatsSnapshot(
            bookmarkCount = _bookmarkCount,
            invalidCount = _invalidCount,
            clampedCount = _clampedCount,
            autoTitledCount = _autoTitledCount,
            titleTrimmedCount = _titleTrimmedCount,
            mergedCount = _mergedCount,
            addedCount = _addedCount,
            evictedCount = _evictedCount,
            assumedCount = _assumedCount,
            notFoundCount = _notFoundCount,
            emptyTitleCount = _emptyTitleCount,
            renamedCount = _renamedCount,
            movedCount = _movedCount,
            undoableCount = _undoableCount,
            nothingToUndoCount = _nothingToUndoCount,
            restoredCount = _restoredCount,
            averagePerChapter = average,
            longestTitleLength = _longestTitleLength,
        )
    }

    companion object {
        /** 归零快照口径：全新记账器未采样前各计数均为 0。 */
        val EMPTY: BookmarkStats = BookmarkStats()
    }
}
