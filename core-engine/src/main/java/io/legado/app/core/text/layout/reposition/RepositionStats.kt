package io.legado.app.core.text.layout.reposition

/**
 * 锚点重定位链路记账：各口径命中次数、平均 / 最大漂移比例、钳制章末次数。
 *
 * 〔记账口径〕锚、落点、一致性、比对四类结果集中在本件收口，避免各环节自报口径漂移；
 * 对外只暴露只读快照，回执不得就地改计数。空记录时平均 / 最大漂移记 0.0。
 */
class RepositionStats {

    private var _anchorCount = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _charPrimary = 0
    private var _charHit = 0
    private var _overLength = 0
    private var _ratioFallback = 0
    private var _invalidHome = 0
    private var _stable = 0
    private var _drifted = 0
    private var _assumed = 0
    private var _diffChapter = 0
    private var _sameSpot = 0
    private var _nearSpot = 0
    private var _missing = 0
    private var _chapterEndClamps = 0
    private var _preserveCount = 0
    private var _driftSum = 0.0
    private var _driftMax = 0.0

    /** 记录一个锚：无效 / 钳制 / 字符主备三口径分别记账。 */
    fun recordAnchor(anchor: Anchor) {
        _anchorCount += 1
        if (anchor.invalid) _invalid += 1
        if (anchor.clamped) _clamped += 1
        if (anchor.charPrimary) _charPrimary += 1
    }

    /** 记录一次重定位落点；章末钳制同时累加 [_chapterEndClamps]。 */
    fun recordRelocation(rel: Relocation) {
        if (rel.charHit) _charHit += 1
        if (rel.overLength) {
            _overLength += 1
            _chapterEndClamps += 1
        }
        if (rel.ratioFallback) _ratioFallback += 1
        if (rel.invalidHome) _invalidHome += 1
    }

    /** 记录一次一致性校验：稳定 / 漂移 / 容差兜底分账，漂移量累加并取峰值。 */
    fun recordPreserve(result: PreserveResult) {
        _preserveCount += 1
        if (result.stable) _stable += 1
        if (result.drifted) _drifted += 1
        if (result.assumed) _assumed += 1
        _driftSum += result.drift
        if (result.drift > _driftMax) _driftMax = result.drift
    }

    /** 记录一次两锚比对：四态分账。 */
    fun recordCompare(result: CompareResult) {
        when (result.status) {
            CompareStatus.DIFF_CHAPTER -> _diffChapter += 1
            CompareStatus.SAME_SPOT -> _sameSpot += 1
            CompareStatus.NEAR_SPOT -> _nearSpot += 1
            CompareStatus.MISSING -> _missing += 1
        }
    }

    /** 平均漂移比例；无一致性记录记 0.0，不除零。 */
    val averageDrift: Double
        get() = if (_preserveCount == 0) 0.0 else _driftSum / _preserveCount

    /** 只读快照：跨线程 / 回执带走当前计数，不保留对本记账类的可变引用。 */
    fun snapshot(): RepositionStatsSnapshot =
        RepositionStatsSnapshot(
            anchorCount = _anchorCount,
            invalid = _invalid,
            clamped = _clamped,
            charPrimary = _charPrimary,
            charHit = _charHit,
            overLength = _overLength,
            ratioFallback = _ratioFallback,
            invalidHome = _invalidHome,
            stable = _stable,
            drifted = _drifted,
            assumed = _assumed,
            diffChapter = _diffChapter,
            sameSpot = _sameSpot,
            nearSpot = _nearSpot,
            missing = _missing,
            chapterEndClamps = _chapterEndClamps,
            averageDrift = averageDrift,
            maxDrift = _driftMax,
        )
}

/**
 * 只读统计快照：各口径与 [RepositionStats] 一一对应。
 *
 * @property anchorCount 记账锚总数。
 * @property invalid 无效锚次数。
 * @property clamped 分量被钳制次数。
 * @property charPrimary 字符为主、比例兜底的锚次数。
 * @property charHit 按字符偏移命中次数。
 * @property overLength 偏移超新章长、钳章末次数。
 * @property ratioFallback 比例兜底折算次数。
 * @property invalidHome 比例也坏、回首章首次数。
 * @property stable 一致性容差内次数。
 * @property drifted 超容差漂移次数。
 * @property assumed 容差非法回落默认值次数。
 * @property diffChapter 章不同比对次数。
 * @property sameSpot 同处比对次数。
 * @property nearSpot 同章近邻比对次数。
 * @property missing 缺锚比对次数。
 * @property chapterEndClamps 钳制章末次数（与 overLength 同口径）。
 * @property averageDrift 平均漂移比例。
 * @property maxDrift 最大漂移比例。
 */
data class RepositionStatsSnapshot(
    val anchorCount: Int,
    val invalid: Int,
    val clamped: Int,
    val charPrimary: Int,
    val charHit: Int,
    val overLength: Int,
    val ratioFallback: Int,
    val invalidHome: Int,
    val stable: Int,
    val drifted: Int,
    val assumed: Int,
    val diffChapter: Int,
    val sameSpot: Int,
    val nearSpot: Int,
    val missing: Int,
    val chapterEndClamps: Int,
    val averageDrift: Double,
    val maxDrift: Double,
)
