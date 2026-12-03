package io.legado.app.core.text.layout.bookear

/**
 * 书耳链路运行统计：书耳数、各裁决标记次数、平均可容字数、被截断数、平均字号。
 *
 * 〔记账口径〕计数与实现分离：规格坏配置、排字降级、镜像互换、叶次降级四类标记
 * 分散在规格与三处裁决里，集中由本件收口，避免各模块自报口径漂移；对外只暴露
 * 只读快照，调试回执不得就地改计数。
 */
class EarStats {

    private var _ears = 0
    private var _invalid = 0
    private var _tooTight = 0
    private var _shrunk = 0
    private var _truncated = 0
    private var _fits = 0
    private var _empty = 0
    private var _mirrored = 0
    private var _fixed = 0
    private var _clamped = 0
    private var _overCap = 0
    private var _tooWide = 0
    private var _capacitySum = 0
    private var _capacityCount = 0
    private var _sizeSum = 0f
    private var _sizeCount = 0

    /**
     * 记一条书耳实例：规格、排字、镜像、叶次四处标记一并入账。
     *
     * @param spec 书耳规格；invalid / tooTight 入账。
     * @param fit 栏内排字结果；shrunk / truncated / fits / empty 入账。
     * @param mirror 镜像裁决；mirrored / fixed / clamped 入账。
     * @param mark 叶次标记；overCap / tooWide 入账。
     */
    fun record(spec: EarSpec, fit: FitResult, mirror: MirrorResult, mark: LeafMarkResult) {
        _ears += 1
        if (spec.invalid) _invalid += 1
        if (spec.tooTight) _tooTight += 1
        when (fit.status) {
            FitStatus.SHRUNK -> _shrunk += 1
            FitStatus.TRUNCATED -> _truncated += 1
            FitStatus.FITS -> _fits += 1
            FitStatus.EMPTY -> _empty += 1
            FitStatus.NONE -> Unit
        }
        if (mirror.mirrored) _mirrored += 1
        if (mirror.fixed) _fixed += 1
        if (mirror.clamped) _clamped += 1
        if (mark.overCap) _overCap += 1
        if (mark.tooWide) _tooWide += 1
        if (fit.capacity > 0) {
            _capacitySum += fit.capacity
            _capacityCount += 1
        }
        if (fit.charSizePx > 0f) {
            _sizeSum += fit.charSizePx
            _sizeCount += 1
        }
    }

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): EarStatsSnapshot = EarStatsSnapshot(
        ears = _ears,
        invalidCount = _invalid,
        tooTightCount = _tooTight,
        shrunkCount = _shrunk,
        truncatedCount = _truncated,
        fitsCount = _fits,
        emptyCount = _empty,
        mirroredCount = _mirrored,
        fixedCount = _fixed,
        clampedCount = _clamped,
        overCapCount = _overCap,
        tooWideCount = _tooWide,
        averageCapacity = if (_capacityCount > 0) _capacitySum.toFloat() / _capacityCount else null,
        averageCharSizePx = if (_sizeCount > 0) _sizeSum / _sizeCount else null,
    )
}

/**
 * 只读统计快照：口径与 [EarStats] 一一对应。
 *
 * @property ears 书耳实例数。
 * @property invalidCount 规格坏配置次数。
 * @property tooTightCount 栏宽不足一字宽次数。
 * @property shrunkCount 缩到下限字号才放下次数。
 * @property truncatedCount 下限仍放不下被截断次数。
 * @property fitsCount 原字号完整放下次数。
 * @property emptyCount 空文字次数。
 * @property mirroredCount 偶数叶互换贴内侧次数。
 * @property fixedCount mirror=false 恒贴外侧次数。
 * @property clampedCount 页号 <0 钳到 0 次数。
 * @property overCapCount 叶次超上限次数。
 * @property tooWideCount 标记过宽只留数字次数。
 * @property averageCapacity 平均可容字数；无有效容量条目时为 null。
 * @property averageCharSizePx 平均落版字号（px）；无有效字号条目时为 null。
 */
data class EarStatsSnapshot(
    val ears: Int,
    val invalidCount: Int,
    val tooTightCount: Int,
    val shrunkCount: Int,
    val truncatedCount: Int,
    val fitsCount: Int,
    val emptyCount: Int,
    val mirroredCount: Int,
    val fixedCount: Int,
    val clampedCount: Int,
    val overCapCount: Int,
    val tooWideCount: Int,
    val averageCapacity: Float?,
    val averageCharSizePx: Float?,
)
