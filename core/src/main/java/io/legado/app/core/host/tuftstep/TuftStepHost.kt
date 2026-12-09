package io.legado.app.core.host.tuftstep

import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_NAN
import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_NON_POSITIVE
import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_OK
import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_OUT_OF_RANGE
import io.legado.app.core.host.tuftstep.TuftStepSpec.ADJACENT_BAND_MM
import io.legado.app.core.host.tuftstep.TuftStepSpec.BOUND_1
import io.legado.app.core.host.tuftstep.TuftStepSpec.BOUND_2
import io.legado.app.core.host.tuftstep.TuftStepSpec.BOUND_3
import io.legado.app.core.host.tuftstep.TuftStepSpec.BOUND_4
import io.legado.app.core.host.tuftstep.TuftStepSpec.FALLBACK_INTERVAL
import io.legado.app.core.host.tuftstep.TuftStepSpec.FALLBACK_NAME
import io.legado.app.core.host.tuftstep.TuftStepSpec.FALLBACK_TIER
import io.legado.app.core.host.tuftstep.TuftStepSpec.MAX_HEIGHT_MM
import io.legado.app.core.host.tuftstep.TuftStepTier

/**
 * Host：绒高落阶判定。
 * 区间口径写死为左开右闭 (下界, 上界]：恰在边界值上归低阶。
 * 理由：边界是两档工艺的交接点，归入低档表示当前绒高尚未稳定达到上一档工艺水准，
 * 评级偏保守，避免按临界值越级；与阶梯分档的既有口径一致，测试可逐条对照。
 */
class TuftStepHost {

    /**
     * 入口：判定一条绒高。
     * 越界时返回兜底阶位 0 与档名“未入阶”，边界字段给 0，不抛异常。
     */
    fun classify(input: TuftStepInput): TuftStepResult {
        val code = validate(input.heightMm)
        if (code != ERR_OK) {
            return TuftStepResult(
                tier = FALLBACK_TIER,
                tierName = FALLBACK_NAME,
                lowerBound = 0.0,
                upperBound = 0.0,
                marginToUpper = 0.0,
                intervalText = FALLBACK_INTERVAL,
                blurb = "无有效绒高",
                isAdjacent = false,
                errorCode = code
            )
        }
        return tierOf(input.heightMm)
    }

    /** 校验顺序：先 NaN，再非正，最后量级越界；NaN 必须先判，否则比较恒 false。 */
    private fun validate(heightMm: Double): Int {
        if (heightMm.isNaN()) return ERR_NAN
        if (heightMm <= 0.0) return ERR_NON_POSITIVE
        if (heightMm > MAX_HEIGHT_MM) return ERR_OUT_OF_RANGE
        return ERR_OK
    }

    /**
     * 落阶主逻辑。
     * 各档上界用闭区间比较（<=），下界由上一档的上界自然排除，
     * 因此边界值 5.0 归疏绒、10.0 归中绒、18.0 归密绒、28.0 归满绒。
     */
    private fun tierOf(heightMm: Double): TuftStepResult {
        return when {
            heightMm <= BOUND_1 -> build(TuftStepTier.SPARSE, 0.0, BOUND_1, heightMm)
            heightMm <= BOUND_2 -> build(TuftStepTier.MEDIUM, BOUND_1, BOUND_2, heightMm)
            heightMm <= BOUND_3 -> build(TuftStepTier.DENSE, BOUND_2, BOUND_3, heightMm)
            heightMm <= BOUND_4 -> build(TuftStepTier.FULL, BOUND_3, BOUND_4, heightMm)
            else -> build(TuftStepTier.PLUSH, BOUND_4, MAX_HEIGHT_MM, heightMm)
        }
    }

    /**
     * 组装结果：阶位号、档名、区间边界、距上界余量与区间文字一并带出。
     * 余量 = 上界 − 当前绒高；堆绒上界取可固结上限，余量同样为正。
     */
    private fun build(tier: TuftStepTier, lower: Double, upper: Double, height: Double): TuftStepResult {
        val margin = upper - height
        val interval = "($lower, $upper]"
        val adjacent = isAdjacentToBoundary(height)
        return TuftStepResult(
            tier = tier.tier,
            tierName = tier.label,
            lowerBound = lower,
            upperBound = upper,
            marginToUpper = margin,
            intervalText = interval,
            blurb = tier.blurb,
            isAdjacent = adjacent,
            errorCode = ERR_OK
        )
    }

    /** 四档边界对外暴露：界面绘制阶梯刻度与临界提示都取这一份口径。 */
    fun boundaries(): List<Double> = listOf(BOUND_1, BOUND_2, BOUND_3, BOUND_4)

    /** 按阶位号取工艺说明；查不到阶位时回退兜底文案，避免界面出现空说明。 */
    fun describeTier(tier: Int): String {
        return TuftStepTier.byTier(tier)?.blurb ?: "无有效绒高"
    }

    /** 按边界序号取边界值；序号越界返回 -1 作为确定标识，不抛异常。 */
    fun boundaryAt(index: Int): Double {
        val bounds = boundaries()
        return if (index in bounds.indices) bounds[index] else -1.0
    }

    /**
     * 比较两绒高先后：前小于后返回 -1，相等返回 0，前大于后返回 1。
     * 任一非法（非有限 NaN/±Inf，或非正）返回 0，表示不参与先后排序。
     */
    fun compareHeights(first: Double, second: Double): Int {
        if (!first.isFinite() || !second.isFinite() || first <= 0.0 || second <= 0.0) return 0
        return when {
            first < second -> -1
            first > second -> 1
            else -> 0
        }
    }

    /** 五档档名按阶位从低到高排列，供界面图例与测试对照。 */
    fun tierLabels(): List<String> = TuftStepTier.values().map { it.label }

    /** 分档总数：固定五档，供界面绘制刻度与测试断言阶位数。 */
    fun tierCount(): Int = TuftStepTier.values().size

    /** 阶位号合法性：1..5 为有效阶位，其余（含兜底 0）判为无效。 */
    fun isValidTier(tier: Int): Boolean = TuftStepTier.byTier(tier) != null

    /** 边界刻度文字：四档边界依次转成 “≤边界值” 形式，供界面阶梯标注。 */
    fun boundaryLabels(): List<String> = boundaries().map { "≤$it" }

    /**
     * 绒高一句话描述：落阶档名加区间文字；非法绒高返回兜底说明。
     * 供列表条目直接展示，避免上层再拼接阶位与区间。
     */
    fun describeHeight(heightMm: Double): String {
        val result = classify(TuftStepInput(heightMm))
        return if (result.errorCode == ERR_OK) {
            "${result.tierName} ${result.intervalText}"
        } else {
            result.tierName
        }
    }

    /**
     * 两样本阶差：高阶位减低阶位，正数表示后者更绒密。
     * 任一为兜底阶位 0 时返回 0，避免把越界样本计入阶差统计。
     */
    fun tierDifference(first: TuftStepResult, second: TuftStepResult): Int {
        if (first.tier == FALLBACK_TIER || second.tier == FALLBACK_TIER) return 0
        return second.tier - first.tier
    }

    /**
     * 距最近边界的距离：四个边界依次比较取绝对值最小者。
     * 用于临界样本提示；绒高非法时返回 -1 作为确定标识，不抛异常。
     */
    fun nearestBoundaryDistance(heightMm: Double): Double {
        if (!heightMm.isFinite() || heightMm <= 0.0) return -1.0
        val bounds = listOf(BOUND_1, BOUND_2, BOUND_3, BOUND_4)
        return bounds.minOf { kotlin.math.abs(it - heightMm) }
    }

    /**
     * 是否贴近边界：距离最近边界在临界带宽内即为临界样本。
     * 临界样本在批量统计中单列，提醒复核绒高测量是否稳定。
     */
    fun isAdjacentToBoundary(heightMm: Double): Boolean {
        val distance = nearestBoundaryDistance(heightMm)
        if (distance < 0.0) return false
        return distance <= ADJACENT_BAND_MM
    }
}
