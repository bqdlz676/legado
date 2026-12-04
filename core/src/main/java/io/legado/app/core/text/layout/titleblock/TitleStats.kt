package io.legado.app.core.text.layout.titleblock

import kotlin.math.max

/**
 * 章首题链路运行统计：题数、七类裁决标记次数、平均 / 最大题行数、平均留白高。
 *
 * 〔记账口径〕规格坏配置、排行超行、单行题、留白三级压缩标记分散在三件裁决里，
 * 集中由本件收口，避免各模块自报口径漂移；对外只暴露只读快照，调试回执不得就地改计数。
 */
class TitleStats {

    private var _titles = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _tooManyLines = 0
    private var _singleLine = 0
    private var _snapped = 0
    private var _squeezed = 0
    private var _starved = 0
    private var _lineSum = 0
    private var _lineCount = 0
    private var _maxLines = 0
    private var _spaceSum = 0f
    private var _spaceCount = 0

    /**
     * 记一条题实例：规格、排行、居中、留白四处标记一并入账。
     *
     * @param spec 题规格；invalid / clamped 入账。
     * @param wrap 排行结果；tooManyLines 入账，行数计入均值与最大。
     * @param center 居中结果；singleLine 入账。
     * @param space 留白结果；snapped / squeezed / starved 入账，留白高计入均值。
     */
    fun record(
        spec: TitleSpec,
        wrap: WrapResult,
        center: CenterResult,
        space: SpaceResult,
    ) {
        _titles += 1
        if (spec.invalid) _invalid += 1
        if (spec.clamped) _clamped += 1
        if (wrap.tooManyLines) _tooManyLines += 1
        if (center.singleLine) _singleLine += 1
        if (space.snapped) _snapped += 1
        if (space.squeezed) _squeezed += 1
        if (space.starved) _starved += 1

        if (!wrap.invalid) {
            _lineSum += wrap.lineCount
            _lineCount += 1
            _maxLines = max(_maxLines, wrap.lineCount)
        }
        if (space.spacePx > 0f) {
            _spaceSum += space.spacePx
            _spaceCount += 1
        }
    }

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): TitleStatsSnapshot = TitleStatsSnapshot(
        titles = _titles,
        invalidCount = _invalid,
        clampedCount = _clamped,
        tooManyLinesCount = _tooManyLines,
        singleLineCount = _singleLine,
        snappedCount = _snapped,
        squeezedCount = _squeezed,
        starvedCount = _starved,
        averageLines = if (_lineCount > 0) _lineSum.toFloat() / _lineCount else null,
        maxLines = _maxLines,
        averageSpacePx = if (_spaceCount > 0) _spaceSum / _spaceCount else null,
    )
}

/**
 * 只读统计快照：口径与 [TitleStats] 一一对应。
 *
 * @property titles 题实例数。
 * @property invalidCount 规格坏配置次数。
 * @property clampedCount 字距负值钳 0 次数。
 * @property tooManyLinesCount 行数超可注入上限次数。
 * @property singleLineCount 单行题次数。
 * @property snappedCount 留白吸附整行高次数。
 * @property squeezedCount 留白压到 1 行次数。
 * @property starvedCount 压后正文仍不足次数。
 * @property averageLines 平均题行数；无有效排行条目时为 null。
 * @property maxLines 最大题行数。
 * @property averageSpacePx 平均留白高（px）；无有效留白条目时为 null。
 */
data class TitleStatsSnapshot(
    val titles: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val tooManyLinesCount: Int,
    val singleLineCount: Int,
    val snappedCount: Int,
    val squeezedCount: Int,
    val starvedCount: Int,
    val averageLines: Float?,
    val maxLines: Int,
    val averageSpacePx: Float?,
)
