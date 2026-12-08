package io.legado.app.core.host.dianstep

/**
 * 墨色浓度五阶 · 宿主状态机与计算层。
 * 职责：校验浓度 → 落阶 → 计算阶内位置与相邻阶余量 → 产出只读快照；
 * 同时记录上一帧阶位与浓度，供趋势与差值判定。
 */

/** 切阶结果包装：错误码与快照同出，快照永不为 null。 */
data class StepResult(
    val code: StepErrorCode,
    val stats: InkGradeStats
)

class InkGradeHost {

    /** 贴界阈值：距任一阶界 ≤ 0.02 视为贴界，供界面警示落阶可能翻转。 */
    private val nearBoundary = 0.02

    /** 最近一次快照；初始为非法空态，保证 currentStats() 任何时刻有确定返回。 */
    private var snapshot: InkGradeStats = InkGradeStats.invalid(StepErrorCode.VALUE_NAN)

    /** 上一帧阶位；首帧无前值，趋势记 SAME。 */
    private var previousGrade: InkGrade? = null

    /** 上一帧浓度；首帧无前值，差值记 0。 */
    private var previousConcentration: Double? = null

    /**
     * 落阶判定：上闭下开，边界值归属高阶。
     * 判定顺序从浓到淡：≥0.85 焦；否则 ≥0.65 浓；否则 ≥0.45 重；否则 ≥0.25 淡；其余清。
     * 为什么写死边界：等值归属是规格契约，不允许插值或四舍五入把边界值挪阶。
     */
    fun gradeOf(value: Double): InkGrade = when {
        value >= StepThreshold.JIAO_LOW -> InkGrade.JIAO
        value >= StepThreshold.NONG_LOW -> InkGrade.NONG
        value >= StepThreshold.ZHONG_LOW -> InkGrade.ZHONG
        value >= StepThreshold.DAN_LOW -> InkGrade.DAN
        else -> InkGrade.QING
    }

    /**
     * 主入口：分析一帧浓度。
     * 校验失败写非法快照并返回错误码；成功则落阶、算阶内位置、更新趋势与上一帧。
     * 为什么失败也写快照：保证 currentStats() 任何时刻有确定返回，上层不必判空。
     */
    fun analyze(input: ConcentrationInput): StepResult {
        val code = input.validate()
        if (code != StepErrorCode.OK) {
            snapshot = InkGradeStats.invalid(code)
            return StepResult(code, snapshot)
        }
        val grade = gradeOf(input.value)
        val inBand = positionInBand(grade, input.value)
        val margin = marginToDenser(grade, input.value)
        val trend = trendOf(grade)
        val position = positionOf(inBand)
        val delta = concentrationDelta(input.value)
        snapshot = InkGradeStats(
            valid = true,
            errorCode = StepErrorCode.OK,
            grade = grade,
            label = grade.label,
            bandLow = grade.bandLow(),
            bandHigh = grade.bandHigh(),
            bandWidth = grade.bandWidth(),
            concentration = input.value,
            positionInBand = inBand,
            marginToDenser = margin,
            trend = trend,
            bandPosition = position,
            distanceToBoundary = distanceToNearestBoundary(grade, input.value),
            denserLabel = grade.nextDenser()?.label ?: "",
            lighterLabel = grade.nextLighter()?.label ?: "",
            concentrationDelta = delta,
            ordinal = grade.ord,
            bandCenter = grade.bandCenter(),
            nearBoundary = distanceToNearestBoundary(grade, input.value) <= nearBoundary,
            extreme = input.isExtreme()
        )
        previousGrade = grade
        previousConcentration = input.value
        return StepResult(StepErrorCode.OK, snapshot)
    }

    /**
     * 阶内位置：(当前值 - 下边界) / 带宽，归一到 [0,1]。
     * 为什么归一：不同阶带宽不同，归一后阶位条可等长绘制；带宽为 0 时退 0 兜底。
     */
    private fun positionInBand(grade: InkGrade, value: Double): Double {
        val low = grade.bandLow()
        val width = grade.bandWidth()
        if (width <= 0.0) return 0.0
        val raw = (value - low) / width
        return clamp01(raw)
    }

    /** 按阶内归一值分低 / 中 / 高三段；三等分带宽。 */
    private fun positionOf(inBand: Double): BandPosition = when {
        inBand >= 2.0 / 3.0 -> BandPosition.HIGH
        inBand >= 1.0 / 3.0 -> BandPosition.MID
        else -> BandPosition.LOW
    }

    /** 距更浓一阶的余量：焦阶到 1.0 的余量；其余为本阶上边界减当前值。 */
    private fun marginToDenser(grade: InkGrade, value: Double): Double {
        val high = grade.bandHigh()
        return if (high <= value) 0.0 else high - value
    }

    /** 距最近阶界的距离：下边界与上边界取小；焦阶上边界即区间顶。 */
    private fun distanceToNearestBoundary(grade: InkGrade, value: Double): Double {
        val toLow = Math.abs(value - grade.bandLow())
        val toHigh = Math.abs(grade.bandHigh() - value)
        return Math.min(toLow, toHigh)
    }

    /** 趋势：与上一帧阶位比浓淡；首帧无前值记 SAME。 */
    private fun trendOf(current: InkGrade): GradeTrend {
        val prev = previousGrade ?: return GradeTrend.SAME
        return when {
            current.denserThan(prev) -> GradeTrend.DENSER
            prev.denserThan(current) -> GradeTrend.LIGHTER
            else -> GradeTrend.SAME
        }
    }

    /** 浓度差值：当前帧减上一帧；首帧记 0。 */
    private fun concentrationDelta(current: Double): Double {
        val prev = previousConcentration ?: return 0.0
        return current - prev
    }

    /** 钳到 [0,1]：阶内位置是归一量，越界值不允许流出计算层。 */
    private fun clamp01(v: Double): Double {
        if (v.isNaN()) return 0.0
        if (v < 0.0) return 0.0
        if (v > 1.0) return 1.0
        return v
    }

    /** 只读快照：外部只能取当前快照引用；快照字段全为 val，引用透出后内部帧不会被外部改乱。 */
    fun currentStats(): InkGradeStats = snapshot

    /** 上一帧阶位；首帧返回 null，由调用方按无前值兜底。 */
    fun lastGrade(): InkGrade? = previousGrade

    /** 阶数总数；刻度条数取自枚举表，避免界面硬编码阶数与枚举漂移。 */
    fun gradeCount(): Int = InkGrade.ordered().size

    /** 阶界条数；竖线位置取自边界表，避免绘制层另抄一份界值。 */
    fun boundaryCount(): Int = InkGrade.boundaries().size

    /** 由浓到淡的阶名序列；顺序取自枚举序，阶位条标签按同一序列铺设，不会左右颠倒。 */
    fun gradeSequence(): List<String> = InkGrade.ordered().map { it.label }

    /** 当前是否落在最浓焦阶；非法快照按否处理。 */
    fun isTopGrade(): Boolean = snapshot.valid && snapshot.grade == InkGrade.JIAO

    /** 当前是否落在最淡清阶；非法快照按否处理。 */
    fun isBottomGrade(): Boolean = snapshot.valid && snapshot.grade == InkGrade.QING

    /** 当前帧浓度透传；非法快照返回 0。 */
    fun currentConcentration(): Double = if (snapshot.valid) snapshot.concentration else 0.0

    /** 当前阶序号加阶名；非法快照返回空串。 */
    fun currentOrdinalName(): String = if (snapshot.valid) snapshot.grade.ordinalName() else ""
}
