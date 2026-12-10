package io.legado.app.core.host.earthenjarstep

/**
 * 落阶结果：阶名、阶序、所在区间上下界与错误码。
 * 上界为无穷大时用 [Double.POSITIVE_INFINITY] 表示；非法度数上下界回落 NaN。
 */
data class EarthenjarStepResult(
    val tier: EarthenjarStepTier,
    val order: Int,
    val lowerBound: Double,
    val upperBound: Double,
    val label: String,
    val errorCode: EarthenjarStepErrorCode,
    /** 边界归属注记：说明左闭右开、边界值归高阶的写死规则。 */
    val boundaryNote: String
)

/**
 * 分阶 Host：把酒度映射到醴 / 浆 / 酤 / 醇 / 酎五阶。
 * 为什么左闭右开：相邻两阶在边界值上只能归属一阶，写死归高阶可避免 4.0 这样的
 * 点同时落入两阶造成计数重复；测试按同一归属断言。
 * 适用条件：度数按体积百分比（度）计量；超出五阶历史语感的极高度数仍归酎并在注记标明。
 */
class EarthenjarStepHost {

    /** 区间归属注记，固定文案，便于跨样本对照。 */
    private val boundaryNote = "左闭右开；边界值归入高一阶：4.0归浆、10.0归酤、18.0归醇、28.0归酎"

    /**
     * 落阶判定；负值与非有限数返回 INVALID 结果，不抛异常。
     * 判定顺序：先非有限，再负值，最后按四档边界依次落阶。
     */
    fun classify(degree: Double): EarthenjarStepResult {
        if (!degree.isFinite()) {
            return EarthenjarStepResult(
                tier = EarthenjarStepTier.INVALID,
                order = 0,
                lowerBound = Double.NaN,
                upperBound = Double.NaN,
                label = EarthenjarStepTier.INVALID.label,
                errorCode = EarthenjarStepErrorCode.NOT_FINITE,
                boundaryNote = boundaryNote
            )
        }
        if (degree < EarthenjarStepModel.MIN_DEGREE) {
            return EarthenjarStepResult(
                tier = EarthenjarStepTier.INVALID,
                order = 0,
                lowerBound = Double.NaN,
                upperBound = Double.NaN,
                label = EarthenjarStepTier.INVALID.label,
                errorCode = EarthenjarStepErrorCode.NEGATIVE,
                boundaryNote = boundaryNote
            )
        }
        return when {
            degree < EarthenjarStepModel.BOUND_LI_JIANG -> tierResult(
                EarthenjarStepTier.LI, 0.0, EarthenjarStepModel.BOUND_LI_JIANG
            )
            degree < EarthenjarStepModel.BOUND_JIANG_GU -> tierResult(
                EarthenjarStepTier.JIANG, EarthenjarStepModel.BOUND_LI_JIANG,
                EarthenjarStepModel.BOUND_JIANG_GU
            )
            degree < EarthenjarStepModel.BOUND_GU_CHUN -> tierResult(
                EarthenjarStepTier.GU, EarthenjarStepModel.BOUND_JIANG_GU,
                EarthenjarStepModel.BOUND_GU_CHUN
            )
            degree < EarthenjarStepModel.BOUND_CHUN_ZHOU -> tierResult(
                EarthenjarStepTier.CHUN, EarthenjarStepModel.BOUND_GU_CHUN,
                EarthenjarStepModel.BOUND_CHUN_ZHOU
            )
            else -> tierResult(
                EarthenjarStepTier.ZHOU, EarthenjarStepModel.BOUND_CHUN_ZHOU,
                Double.POSITIVE_INFINITY
            )
        }
    }

    /** 由标本落阶：委托 [classify]，保留原始度数标本供 Stats 汇总。 */
    fun classifyModel(degree: Double): EarthenjarStepModel {
        val result = classify(degree)
        return EarthenjarStepModel.of(degree, result.tier, result.errorCode)
    }

    /** 四档阶边界值，固定顺序返回；边界值归属规则与 [classify] 一致。 */
    fun boundaryDegrees(): List<Double> = listOf(
        EarthenjarStepModel.BOUND_LI_JIANG,
        EarthenjarStepModel.BOUND_JIANG_GU,
        EarthenjarStepModel.BOUND_GU_CHUN,
        EarthenjarStepModel.BOUND_CHUN_ZHOU
    )

    /** 判断度数是否恰好落在某档边界上；非有限数返回 false，避免 NaN 等值比较失真。 */
    fun isBoundary(degree: Double): Boolean {
        if (!degree.isFinite()) return false
        return boundaryDegrees().any { boundary -> degree == boundary }
    }

    /** 离给定度数最近的边界值；非法度数回落第一档边界 4.0，保证返回确定值。 */
    fun nearestBoundary(degree: Double): Double {
        if (!degree.isFinite() || degree < EarthenjarStepModel.MIN_DEGREE) return EarthenjarStepModel.BOUND_LI_JIANG
        var nearest = boundaryDegrees().first()
        for (boundary in boundaryDegrees()) {
            if (kotlin.math.abs(boundary - degree) < kotlin.math.abs(nearest - degree)) nearest = boundary
        }
        return nearest
    }

    /** 批量落阶：逐条委托 [classify]，保持入参顺序；空列表返回空列表。 */
    fun classifyAll(degrees: List<Double>): List<EarthenjarStepResult> = degrees.map { classify(it) }

    /** 取某一阶的区间上下界；INVALID 阶返回 NaN 对。 */
    fun rangeOf(tier: EarthenjarStepTier): Pair<Double, Double> = when (tier) {
        EarthenjarStepTier.LI -> Pair(0.0, EarthenjarStepModel.BOUND_LI_JIANG)
        EarthenjarStepTier.JIANG -> Pair(EarthenjarStepModel.BOUND_LI_JIANG, EarthenjarStepModel.BOUND_JIANG_GU)
        EarthenjarStepTier.GU -> Pair(EarthenjarStepModel.BOUND_JIANG_GU, EarthenjarStepModel.BOUND_GU_CHUN)
        EarthenjarStepTier.CHUN -> Pair(EarthenjarStepModel.BOUND_GU_CHUN, EarthenjarStepModel.BOUND_CHUN_ZHOU)
        EarthenjarStepTier.ZHOU -> Pair(EarthenjarStepModel.BOUND_CHUN_ZHOU, Double.POSITIVE_INFINITY)
        EarthenjarStepTier.INVALID -> Pair(Double.NaN, Double.NaN)
    }

    /** 结果注记拼装：阶名 + 区间 + 边界归属说明，供注记行直接取用。 */
    fun describe(result: EarthenjarStepResult): String {
        val range = if (result.upperBound.isInfinite()) "≥${result.lowerBound}"
        else "[${result.lowerBound}, ${result.upperBound})"
        return "${result.label} ${range}；${result.boundaryNote}"
    }

    /** 拼装某一阶的结果对象；阶序取自枚举，避免两处写死不一致。 */
    private fun tierResult(
        tier: EarthenjarStepTier,
        lower: Double,
        upper: Double
    ): EarthenjarStepResult = EarthenjarStepResult(
        tier = tier,
        order = tier.order,
        lowerBound = lower,
        upperBound = upper,
        label = tier.label,
        errorCode = EarthenjarStepErrorCode.OK,
        boundaryNote = boundaryNote
    )
}
