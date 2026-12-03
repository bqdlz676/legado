package io.legado.app.core.text.layout.folded

/**
 * 筒子页对位记账：各类标记次数、平均中缝占比、最大对位偏差、被补偿叶数。
 *
 * 〔记账口径〕invalid 来自规格非法，clamped 含负中缝钳制与负叶序钳制，tooTight 来自中缝
 * 超三成压窄，vanished 来自中缝让出后版心归零，capped 来自爬移触顶，gatherStart 来自
 * 帖首页归零，aligned/misaligned/oneSide 来自对位校验。计数器只在本类内部，对外只暴露
 * 只读快照，回执不得就地改计数。
 *
 * 〔占比口径〕中缝占比 = gutterW / sheetW，钳在 [0,1]；平均按有效规格样本均分，非法规格
 * 不入样本。最大对位偏差取历次对位结果的最大差，无样本时留 0。
 */
class FoldStats {

    private var _leafCount = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _tooTight = 0
    private var _vanished = 0
    private var _capped = 0
    private var _gatherStart = 0
    private var _aligned = 0
    private var _misaligned = 0
    private var _oneSide = 0
    private var _gutterRatioSum = 0.0
    private var _gutterRatioSamples = 0
    private var _maxAlignmentDeviation = 0.0
    private var _compensatedLeaves = 0

    /** 记录一条规格：非法记 invalid；否则记钳制 / 过紧标记，并累加中缝占比样本。 */
    fun recordSpec(spec: FoldSpec) {
        if (spec.invalid) {
            _invalid += 1
            return
        }
        if (spec.clamped) _clamped += 1
        if (spec.tooTight) _tooTight += 1
        if (spec.sheetW > 0.0) {
            val ratio = (spec.gutterW / spec.sheetW).coerceIn(0.0, 1.0)
            _gutterRatioSum += ratio
            _gutterRatioSamples += 1
        }
    }

    /** 记录一摊开幅面：叶数 +1；负叶序钳制记 clamped；版心归零记 vanished。 */
    fun recordSpread(result: SpreadResult) {
        _leafCount += 1
        if (result.clamped) _clamped += 1
        if (result.vanished) _vanished += 1
    }

    /** 记录一次爬移：触顶记 capped，帖首页记 gatherStart，补偿量 >0 计入被补偿叶数。 */
    fun recordCreep(result: CreepResult) {
        if (result.capped) _capped += 1
        if (result.gatherStart) _gatherStart += 1
        if (result.compensation > 0.0) _compensatedLeaves += 1
    }

    /** 记录一次对位：单侧为空记 oneSide；否则按齐 / 错位记账，并回写最大偏差。 */
    fun recordAlign(result: AlignResult) {
        when {
            result.oneSide -> _oneSide += 1
            result.aligned -> _aligned += 1
            else -> _misaligned += 1
        }
        if (result.maxDiff > _maxAlignmentDeviation) _maxAlignmentDeviation = result.maxDiff
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): FoldStatsSnapshot =
        FoldStatsSnapshot(
            leafCount = _leafCount,
            invalid = _invalid,
            clamped = _clamped,
            tooTight = _tooTight,
            vanished = _vanished,
            capped = _capped,
            gatherStart = _gatherStart,
            aligned = _aligned,
            misaligned = _misaligned,
            oneSide = _oneSide,
            avgGutterRatio = if (_gutterRatioSamples == 0) 0.0 else _gutterRatioSum / _gutterRatioSamples,
            maxAlignmentDeviation = _maxAlignmentDeviation,
            compensatedLeaves = _compensatedLeaves,
        )

    companion object {

        /** 空统计：所有计数归零，占比与偏差为 0。 */
        val Empty: FoldStatsSnapshot =
            FoldStatsSnapshot(
                leafCount = 0,
                invalid = 0,
                clamped = 0,
                tooTight = 0,
                vanished = 0,
                capped = 0,
                gatherStart = 0,
                aligned = 0,
                misaligned = 0,
                oneSide = 0,
                avgGutterRatio = 0.0,
                maxAlignmentDeviation = 0.0,
                compensatedLeaves = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [FoldStats] 一一对应。
 *
 * @property leafCount 已记录的摊开叶数
 * @property invalid 规格非法次数
 * @property clamped 钳制次数（负中缝 / 负叶序）
 * @property tooTight 中缝超三成压窄次数
 * @property vanished 版心让出后归零次数
 * @property capped 爬移触顶次数
 * @property gatherStart 帖首页归零次数
 * @property aligned 对位齐平次数
 * @property misaligned 对位错位次数
 * @property oneSide 单侧为空次数
 * @property avgGutterRatio 平均中缝占比（0..1 小数）
 * @property maxAlignmentDeviation 历次对位最大偏差（px）
 * @property compensatedLeaves 被爬移补偿的叶数
 */
data class FoldStatsSnapshot(
    val leafCount: Int,
    val invalid: Int,
    val clamped: Int,
    val tooTight: Int,
    val vanished: Int,
    val capped: Int,
    val gatherStart: Int,
    val aligned: Int,
    val misaligned: Int,
    val oneSide: Int,
    val avgGutterRatio: Double,
    val maxAlignmentDeviation: Double,
    val compensatedLeaves: Int,
)
