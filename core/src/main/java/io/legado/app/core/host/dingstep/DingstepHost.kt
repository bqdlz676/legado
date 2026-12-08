package io.legado.app.core.host.dingstep

/**
 * dingstep 等级判定宿主：把规格分落进五阶区间。
 * 适用条件：规格分非负且不超量程；阶界下界含、上界不含，等值归上一阶。
 * 设计约束：非法分返回带错误码的 StepResult，不抛异常；边界常量只引用模型层。
 */
class DingstepHost {

    /** 主入口：先校验缺失与量程，再按闭开区间落阶，踩界标记单独计算。 */
    fun resolve(score: Double): StepResult {
        if (score.isNaN()) {
            return fail(score, StepError.NAN_INPUT)
        }
        if (score < STEP_MIN_SCORE) {
            return fail(score, StepError.NEGATIVE)
        }
        if (score > STEP_MAX_SCORE) {
            return fail(score, StepError.OUT_OF_RANGE)
        }
        val tier = tierOfScore(score)
        val range = tierRanges().first { it.tier == tier }
        val onBoundary = isOnBoundary(score)
        val note = if (onBoundary) {
            "恰踩阶界，按等值归属落入${tier.label}阶"
        } else {
            "规格分落在${tier.label}阶区间"
        }
        return StepResult(
            score = score,
            tier = tier,
            lowerBound = range.lower,
            upperBound = range.upper,
            onBoundary = onBoundary,
            error = StepError.OK,
            note = note
        )
    }

    /** 按 rank 反查阶位：rank 与枚举序号一一对应，越界 rank 兜底庶阶并标注非法。 */
    fun resolveRank(rank: Int): StepResult {
        val tier = tierOfRank(rank)
        if (rank < 0 || rank >= StepTier.values().size) {
            return fail(rank.toDouble(), StepError.OUT_OF_RANGE).copy(tier = tier)
        }
        val range = tierRanges().first { it.tier == tier }
        return StepResult(
            score = rank.toDouble(),
            tier = tier,
            lowerBound = range.lower,
            upperBound = range.upper,
            onBoundary = false,
            error = StepError.OK,
            note = "按 rank $rank 反查为${tier.label}阶"
        )
    }

    /** 阶位反查纯函数：越界返回庶阶，保证调用方永远拿到枚举而非空值。 */
    fun tierOfRank(rank: Int): StepTier {
        val values = StepTier.values()
        if (rank < 0 || rank >= values.size) {
            return StepTier.COMMONER
        }
        return values[rank]
    }

    /** 距最近阶界的距离：取到下界与上界的较小值，供落阶复核定位边界远近。 */
    fun distanceToBoundary(result: StepResult): Double {
        if (result.error != StepError.OK) {
            return Double.NaN
        }
        val lowerGap = result.score - result.lowerBound
        val upperGap = result.upperBound - result.score
        return if (lowerGap < upperGap) lowerGap else upperGap
    }

    /** 两阶位比较：rank 高者在前，供等级榜单稳定排序。 */
    fun compare(a: StepResult, b: StepResult): Int {
        return a.tier.rank.compareTo(b.tier.rank)
    }

    /** 阶位参照说明：返回该阶列鼎口径文本，非法阶位回庶民参照。 */
    fun referenceText(result: StepResult): String {
        val ref = tierReferences().first { it.tier == result.tier }
        return "${fullLabel(result.tier)}：${ref.note}"
    }

    /** 区间文本：把上下界拼成可读区间，诸侯上界以“以上”表述。 */
    fun rangeText(result: StepResult): String {
        if (result.upperBound.isInfinite()) {
            return "[${result.lowerBound} 以上)"
        }
        return "[${result.lowerBound}, ${result.upperBound})"
    }

    /** 是否踩界或近界：距阶界小于近界阈值视为近界，供复核标记边界样本。 */
    fun nearBoundary(result: StepResult): Boolean {
        if (result.error != StepError.OK) {
            return false
        }
        val gap = distanceToBoundary(result)
        return !gap.isNaN() && gap < NEAR_BOUNDARY_GAP
    }

    /** 落阶判定：阈值与模型层边界常量一致，等值走 >= 分支归入上一阶。 */
    private fun tierOfScore(score: Double): StepTier {
        return when {
            score < STEP_BOUNDARY_SCHOLAR -> StepTier.COMMONER
            score < STEP_BOUNDARY_MINISTER -> StepTier.SCHOLAR
            score < STEP_BOUNDARY_NOBLE -> StepTier.MINISTER
            score < STEP_BOUNDARY_LORD -> StepTier.NOBLE
            else -> StepTier.LORD
        }
    }

    /** 踩界判定：四个有限下界逐一比对，浮点等值直接相等比较，输入本身即登记分值。 */
    private fun isOnBoundary(score: Double): Boolean {
        return score == STEP_BOUNDARY_SCHOLAR ||
            score == STEP_BOUNDARY_MINISTER ||
            score == STEP_BOUNDARY_NOBLE ||
            score == STEP_BOUNDARY_LORD
    }

    /** 兜底结果：阶位归庶、区间取庶阶边界，错误码与备注写死，保证对象确定非空。 */
    private fun fail(score: Double, error: StepError): StepResult {
        val range = tierRanges().first { it.tier == StepTier.COMMONER }
        return StepResult(
            score = score,
            tier = StepTier.COMMONER,
            lowerBound = range.lower,
            upperBound = range.upper,
            onBoundary = false,
            error = error,
            note = error.message
        )
    }
}
