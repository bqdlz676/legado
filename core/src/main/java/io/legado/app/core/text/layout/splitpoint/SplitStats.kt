package io.legado.app.core.text.layout.splitpoint

/**
 * 分卷切点统计：章数、份数、各标记次数、平均每份章数、最大 / 最小份字数与极差比例。
 *
 * 〔口径〕计数器只在本类内部累加，对外只暴露只读快照，回执不得就地改计数；空输入全零。
 * 标记口径与 [Chapter] / [Target] / Split.SplitResult / Balance.BalanceReport 同系。
 */
class SplitStats {

    private var _chapterCount = 0
    private var _partCount = 0
    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _emptyChapterCount = 0
    private var _assumedCount = 0
    private var _tooManyPartsCount = 0
    private var _emptyBookCount = 0
    private var _cutCount = 0
    private var _unevenCount = 0
    private var _emptyPieceCount = 0
    private var _singleCount = 0
    private var _chapterTotal = 0
    private var _maxPieceChars = 0
    private var _minPieceChars = -1
    private var _spreadRatio = 0.0

    /** 记录一趟切分：章表、目标、切点回执与校对回执逐项累加。 */
    fun record(
        chapters: List<Chapter>,
        target: Target,
        result: Split.SplitResult,
        report: Balance.BalanceReport,
    ) {
        _chapterCount += chapters.size
        _partCount += result.parts
        for (chapter in chapters) {
            if (chapter.invalid) _invalidCount += 1
            if (chapter.clamped) _clampedCount += 1
            if (chapter.emptyChapter) _emptyChapterCount += 1
        }
        if (target.assumed) _assumedCount += 1
        if (result.tooManyParts) _tooManyPartsCount += 1
        if (result.emptyBook) _emptyBookCount += 1
        _cutCount += result.cutCount
        if (report.uneven) _unevenCount += 1
        if (report.emptyPiece) _emptyPieceCount += 1
        if (report.single) _singleCount += 1

        if (!result.emptyBook) {
            _chapterTotal += result.pieces.sumOf { it.lastChapter - it.firstChapter + 1 }
            _maxPieceChars = maxOf(_maxPieceChars, report.maxChars)
            _minPieceChars = if (_minPieceChars < 0) {
                report.minChars
            } else {
                minOf(_minPieceChars, report.minChars)
            }
            _spreadRatio = report.spreadRatio
        }
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): SplitStatsSnapshot {
        val avg = if (_partCount > 0) {
            _chapterTotal.toDouble() / _partCount
        } else {
            0.0
        }
        return SplitStatsSnapshot(
            chapterCount = _chapterCount,
            partCount = _partCount,
            invalidCount = _invalidCount,
            clampedCount = _clampedCount,
            emptyChapterCount = _emptyChapterCount,
            assumedCount = _assumedCount,
            tooManyPartsCount = _tooManyPartsCount,
            emptyBookCount = _emptyBookCount,
            cutCount = _cutCount,
            unevenCount = _unevenCount,
            emptyPieceCount = _emptyPieceCount,
            singleCount = _singleCount,
            avgChaptersPerPiece = avg,
            maxPieceChars = _maxPieceChars,
            minPieceChars = if (_minPieceChars < 0) 0 else _minPieceChars,
            spreadRatio = _spreadRatio,
        )
    }

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无章」。 */
        val Empty: SplitStatsSnapshot = SplitStatsSnapshot(
            chapterCount = 0,
            partCount = 0,
            invalidCount = 0,
            clampedCount = 0,
            emptyChapterCount = 0,
            assumedCount = 0,
            tooManyPartsCount = 0,
            emptyBookCount = 0,
            cutCount = 0,
            unevenCount = 0,
            emptyPieceCount = 0,
            singleCount = 0,
            avgChaptersPerPiece = 0.0,
            maxPieceChars = 0,
            minPieceChars = 0,
            spreadRatio = 0.0,
        )
    }
}

/**
 * 只读统计快照：口径与 [SplitStats] 一一对应。
 *
 * @property chapterCount 入参章数（含被跳过的非法章）。
 * @property partCount 累计实际份数。
 * @property invalidCount 非法章 / 非法目标次数。
 * @property clampedCount 字数负钳回 0 次数。
 * @property emptyChapterCount 空章次数（含钳回 0 与原本 0）。
 * @property assumedCount 目标回落假设采用次数。
 * @property tooManyPartsCount 申请份数超章数、压到章数次数。
 * @property emptyBookCount 全书字数为 0 返空次数。
 * @property cutCount 累计切点数。
 * @property unevenCount 校对悬殊超上限次数。
 * @property emptyPieceCount 出现空份次数。
 * @property singleCount 单份（不切）次数。
 * @property avgChaptersPerPiece 平均每份章数。
 * @property maxPieceChars 各份最大字数。
 * @property minPieceChars 各份最小字数。
 * @property spreadRatio 最近一趟极差比例。
 */
data class SplitStatsSnapshot(
    val chapterCount: Int,
    val partCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val emptyChapterCount: Int,
    val assumedCount: Int,
    val tooManyPartsCount: Int,
    val emptyBookCount: Int,
    val cutCount: Int,
    val unevenCount: Int,
    val emptyPieceCount: Int,
    val singleCount: Int,
    val avgChaptersPerPiece: Double,
    val maxPieceChars: Int,
    val minPieceChars: Int,
    val spreadRatio: Double,
)
