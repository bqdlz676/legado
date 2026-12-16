package io.legado.app.core.text.layout.frame2

/**
 * 版框四面线型链路运行统计：框数、四体例各自次数、各留痕次数、线宽均值 / 最大、双线框数。
 *
 * 〔记账口径〕面级留痕归输入单面，体例 / 补齐 / 空框留痕归组合结果，角级留痕归角结果，
 * 过细 / 过浓归上墨结果；对外只暴露只读快照，调试回执不得就地改计数。
 */
class FrameStats {

    private var _frameCount = 0
    private var _quadrupleCount = 0
    private var _doubleLeftRightCount = 0
    private var _singleCount = 0
    private var _noneCount = 0
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _clampedCount = 0
    private var _tooCloseCount = 0
    private var _filledCount = 0
    private var _bareCount = 0
    private var _mismatchCount = 0
    private var _insetDiffCount = 0
    private var _noCornerCount = 0
    private var _invisibleCount = 0
    private var _dominantCount = 0
    private var _widthSum = 0.0
    private var _widthCount = 0
    private var _maxWidth: Double = 0.0
    private var _doubleFrameCount = 0

    /**
     * 记一份版框：体例计数、面级 / 角级 / 墨级留痕逐项累加，并维护线宽均值与最大。
     */
    fun recordFrame(
        rawBorders: List<Border>,
        frame: ComposedFrame,
        corners: Map<CornerKind, CornerResult>,
        inked: InkResult,
    ) {
        _frameCount += 1
        when (frame.style) {
            FrameStyle.QUADRUPLE -> _quadrupleCount += 1
            FrameStyle.DOUBLE_LEFT_RIGHT -> _doubleLeftRightCount += 1
            FrameStyle.SINGLE -> _singleCount += 1
            FrameStyle.NONE -> _noneCount += 1
            FrameStyle.UNKNOWN -> Unit
        }

        for (border in rawBorders) {
            if (border.invalid) _invalidCount += 1
            if (border.assumed) _assumedCount += 1
            if (border.clamped) _clampedCount += 1
            if (border.tooClose) _tooCloseCount += 1
        }
        if (frame.assumed) _assumedCount += 1
        if (frame.filled) _filledCount += 1
        if (frame.bare) _bareCount += 1

        for (corner in corners.values) {
            if (corner.mismatch) _mismatchCount += 1
            if (corner.insetDiff) _insetDiffCount += 1
            if (corner.noCorner) _noCornerCount += 1
        }

        _invisibleCount += inked.invisibleCount
        _dominantCount += inked.dominantCount

        for (inkedBorder in inked.borders) {
            _widthSum += inkedBorder.thicknessPx
            _widthCount += 1
            if (inkedBorder.thicknessPx > _maxWidth) _maxWidth = inkedBorder.thicknessPx
        }

        if (frame.borders.any { it.doubleLine }) _doubleFrameCount += 1
    }

    /** 只读快照，各口径逐项对齐本类计数；无线宽记录时均值为 0。 */
    fun snapshot(): FrameStatsSnapshot =
        FrameStatsSnapshot(
            frameCount = _frameCount,
            quadrupleCount = _quadrupleCount,
            doubleLeftRightCount = _doubleLeftRightCount,
            singleCount = _singleCount,
            noneCount = _noneCount,
            invalidCount = _invalidCount,
            assumedCount = _assumedCount,
            clampedCount = _clampedCount,
            tooCloseCount = _tooCloseCount,
            filledCount = _filledCount,
            bareCount = _bareCount,
            mismatchCount = _mismatchCount,
            insetDiffCount = _insetDiffCount,
            noCornerCount = _noCornerCount,
            invisibleCount = _invisibleCount,
            dominantCount = _dominantCount,
            avgLineWidthPx = if (_widthCount == 0) 0.0 else _widthSum / _widthCount,
            maxLineWidthPx = _maxWidth,
            doubleFrameCount = _doubleFrameCount,
        )

    companion object {
        /** 空统计：全部口径归零，线宽均值 / 最大为 0。 */
        val Empty: FrameStatsSnapshot =
            FrameStatsSnapshot(
                frameCount = 0,
                quadrupleCount = 0,
                doubleLeftRightCount = 0,
                singleCount = 0,
                noneCount = 0,
                invalidCount = 0,
                assumedCount = 0,
                clampedCount = 0,
                tooCloseCount = 0,
                filledCount = 0,
                bareCount = 0,
                mismatchCount = 0,
                insetDiffCount = 0,
                noCornerCount = 0,
                invisibleCount = 0,
                dominantCount = 0,
                avgLineWidthPx = 0.0,
                maxLineWidthPx = 0.0,
                doubleFrameCount = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [FrameStats] 一一对应。
 *
 * @property frameCount 已记版框份数。
 * @property quadrupleCount 四周双边体例份数。
 * @property doubleLeftRightCount 左右双边体例份数。
 * @property singleCount 四周单边体例份数。
 * @property noneCount 无框体例份数。
 * @property invalidCount 脏方位 / 脏墨阶留痕次数。
 * @property assumedCount 方位 / 线宽 / 体例回落默认档的次数。
 * @property clampedCount 内缩为负钳到 0 的次数。
 * @property tooCloseCount 双线间距过近抬到两倍线宽的次数。
 * @property filledCount 缺面补默认面的份数。
 * @property bareCount 无框空框份数。
 * @property mismatchCount 角上线宽不齐、取大者对齐的角数。
 * @property insetDiffCount 角上内缩不齐、取小者对齐的角数。
 * @property noCornerCount 两面皆无、不出角的角数。
 * @property invisibleCount 过细托底 1px 的面数。
 * @property dominantCount 墨阶超上限的面数。
 * @property avgLineWidthPx 已记线宽均值；无记录为 0。
 * @property maxLineWidthPx 已记线宽最大值；无记录为 0。
 * @property doubleFrameCount 含双线的框数。
 */
data class FrameStatsSnapshot(
    val frameCount: Int,
    val quadrupleCount: Int,
    val doubleLeftRightCount: Int,
    val singleCount: Int,
    val noneCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val tooCloseCount: Int,
    val filledCount: Int,
    val bareCount: Int,
    val mismatchCount: Int,
    val insetDiffCount: Int,
    val noCornerCount: Int,
    val invisibleCount: Int,
    val dominantCount: Int,
    val avgLineWidthPx: Double,
    val maxLineWidthPx: Double,
    val doubleFrameCount: Int,
)
