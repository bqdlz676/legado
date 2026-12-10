package io.legado.app.core.host.moldpress

import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_NONFINITE
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_OK
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_PIECE_NEG
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_QUALITY_OUT
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.PIECE_CAP
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.QUALITY_MAX
import kotlin.math.max
import kotlin.math.min

/**
 * 权重折算 Host：单条条目算双权重贡献分解，并可切换方案。
 *
 * 分层理由：单条折算在 Host，批次排序与 TopK 在 [MoldpressStatsAggregator]；
 * 这样同一条目换方案重算时，不需要重建批次结构。
 */
class MoldpressHost {

    /**
     * 折算单条批次。
     *
     * @param itemId 条目标识，原样保留
     * @param pieceCount 只数；负数判越界并按 0 计
     * @param qualityScore 品相得分（百分制）；非有限判越界，越界裁剪到 0..100
     * @param scheme 权重方案，见 [WeightScheme]
     */
    fun evaluate(
        itemId: String,
        pieceCount: Int,
        qualityScore: Double,
        scheme: WeightScheme
    ): MoldpressModel {
        // 品相先拦非有限：NaN/Inf 不能进裁剪与归一，直接落兜底。
        if (!qualityScore.isFinite()) {
            return MoldpressModel.fallback(itemId, CODE_NONFINITE, "品相得分非有限值，无法折算")
        }

        // 只数与品相分别校验；错误码取首个出错维度，派生量在非法时不留半算结果。
        val pieceCode = if (pieceCount < 0) CODE_PIECE_NEG else CODE_OK
        val clippedQuality = clipQuality(qualityScore)
        val qualityCode = if (qualityScore < 0.0 || qualityScore > QUALITY_MAX) {
            CODE_QUALITY_OUT
        } else {
            CODE_OK
        }
        val firstBad = when {
            pieceCode != CODE_OK -> pieceCode
            qualityCode != CODE_OK -> qualityCode
            else -> CODE_OK
        }
        if (firstBad != CODE_OK) {
            return MoldpressModel.fallback(itemId, firstBad, explain(firstBad))
        }

        // 归一：只数封顶到 PIECE_CAP，品相按百分制；两段都压到 0..1 才可加权。
        val pieceRatio = min(pieceCount, PIECE_CAP).toDouble() / PIECE_CAP
        val qualityRatio = clippedQuality / QUALITY_MAX

        // 分段贡献：权重 × 归一值；复合分为两段贡献之和。
        val pieceContrib = scheme.pieceWeight * pieceRatio
        val qualityContrib = scheme.qualityWeight * qualityRatio
        val composite = pieceContrib + qualityContrib

        // 贡献占比：分母为复合分；复合分为 0（两段皆零）时占比记 0，避免除零。
        val pieceShare = if (composite > 0.0) pieceContrib / composite else 0.0
        val qualityShare = if (composite > 0.0) qualityContrib / composite else 0.0

        return MoldpressModel(
            itemId = itemId,
            pieceCount = pieceCount,
            qualityScore = clippedQuality,
            schemeLabel = scheme.label,
            pieceRatio = pieceRatio,
            qualityRatio = qualityRatio,
            pieceContrib = pieceContrib,
            qualityContrib = qualityContrib,
            composite = composite,
            pieceShare = pieceShare,
            qualityShare = qualityShare,
            code = CODE_OK,
            note = "ok"
        )
    }

    /** 品相裁剪：低于 0 记 0，高于满分记满分；裁剪本身不判定错误，错误由调用方标注。 */
    private fun clipQuality(quality: Double): Double =
        min(QUALITY_MAX, max(0.0, quality))

    /** 错误码说明：直出用途，不参与排序。 */
    private fun explain(code: Int): String = when (code) {
        CODE_PIECE_NEG -> "只数为负，按零只处理"
        CODE_QUALITY_OUT -> "品相得分越界，已裁剪到百分制"
        CODE_NONFINITE -> "品相得分非有限值"
        else -> "未知越界"
    }

    /** 两条复合分对照：返回 -1/0/1；等值时按条目 id 字典序兜底，保证排序稳定。 */
    fun compare(left: MoldpressModel, right: MoldpressModel): Int = when {
        left.composite > right.composite -> 1
        left.composite < right.composite -> -1
        else -> left.itemId.compareTo(right.itemId)
    }

    /** 方案切换辅助：同一组原始数据在两套方案间对照时使用。 */
    fun switchScheme(model: MoldpressModel, scheme: WeightScheme): MoldpressModel =
        evaluate(model.itemId, model.pieceCount, model.qualityScore, scheme)

    /** 品相差：左条品相减右条；用于对照精品与普通批次的分差。 */
    fun qualityGap(left: MoldpressModel, right: MoldpressModel): Double =
        left.qualityScore - right.qualityScore

    /** 只数差：左条只数减右条；坏样本只数为零，差值口径一致。 */
    fun pieceGap(left: MoldpressModel, right: MoldpressModel): Int =
        left.pieceCount - right.pieceCount

    /** 单条贡献合计校验：两段贡献之和应等于复合分；浮点误差内返回 true。 */
    fun contributionBalanced(model: MoldpressModel): Boolean =
        kotlin.math.abs(model.pieceContrib + model.qualityContrib - model.composite) <= 1e-9
}
