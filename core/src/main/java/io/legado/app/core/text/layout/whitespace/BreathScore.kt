package io.legado.app.core.text.layout.whitespace

import kotlin.math.pow

/**
 * 呼吸分：密度越低分越高，疏侧按可注入指数曲线上凸（默认 sqrt），避免线性均摊把
 * 「略疏」与「全空」拉成一档。
 *
 * 〔分界口径〕calmLimit 为疏/密分界密度：density ≤ calmLimit 判疏（正分，让出空位）；
 * density > calmLimit 判密（负分，吸收补行）。正负号只指示去向，权重绝对值给分配层。
 * 〔钳制口径〕calmLimit 越 [0,1] 或非有限时钳回默认分界并标 [BreathScoreResult.clamped]。
 * 〔空表口径〕空单元表返空结果并标 [BreathScoreResult.empty]，不拿空表除权重和。
 */
object BreathScore {

    /** 默认疏密分界：中线，疏密集群各半起步。 */
    const val DEFAULT_CALM_LIMIT: Double = 0.5

    /** 默认曲线指数：0.5 即 sqrt，上凸；越小疏侧越拉开差距。 */
    const val DEFAULT_CURVE: Double = 0.5

    /**
     * @param units 呼吸单元表；序位与评分结果一一对应。
     * @param calmLimit 疏密分界密度，钳到 [0,1]。
     * @param curve 曲线指数，须在 (0,1)；越界回落默认，不另发标记。
     */
    fun score(
        units: List<BreathUnit>,
        calmLimit: Double = DEFAULT_CALM_LIMIT,
        curve: Double = DEFAULT_CURVE,
    ): BreathScoreResult {
        val limitBad = !calmLimit.isFinite() || calmLimit < 0.0 || calmLimit > 1.0
        val limit = if (limitBad) DEFAULT_CALM_LIMIT else calmLimit.coerceIn(0.0, 1.0)
        val exponent = if (!curve.isFinite() || curve <= 0.0 || curve >= 1.0) {
            DEFAULT_CURVE
        } else {
            curve
        }

        if (units.isEmpty()) {
            return BreathScoreResult(
                scores = emptyList(),
                calmLimit = limit,
                clamped = limitBad,
                empty = true,
            )
        }

        val scores = units.map { unit ->
            if (unit.invalid) {
                BreathScoreEntry(index = unit.index, score = 0.0, dense = false)
            } else {
                val sparse = unit.density <= limit
                val magnitude = if (sparse) {
                    (1.0 - unit.density).pow(exponent)
                } else {
                    unit.density.pow(exponent)
                }
                BreathScoreEntry(
                    index = unit.index,
                    score = if (sparse) magnitude else -magnitude,
                    dense = !sparse,
                )
            }
        }
        return BreathScoreResult(scores = scores, calmLimit = limit, clamped = limitBad, empty = false)
    }
}

/**
 * 单单元呼吸分。
 *
 * @property index 对应单元序位。
 * @property score 正=疏待收，负=密待扩，0=无效或中性；绝对值为分配权重。
 * @property dense true 为密侧（待扩），false 为疏侧或无效。
 */
data class BreathScoreEntry(
    val index: Int,
    val score: Double,
    val dense: Boolean,
)

/**
 * 一轮呼吸评分结果。
 *
 * @property scores 逐单元评分，序位与入参单元表对齐。
 * @property calmLimit 钳后分界密度。
 * @property clamped 分界密度曾被钳制。
 * @property empty 入参单元表为空。
 */
data class BreathScoreResult(
    val scores: List<BreathScoreEntry>,
    val calmLimit: Double,
    val clamped: Boolean,
    val empty: Boolean,
)
