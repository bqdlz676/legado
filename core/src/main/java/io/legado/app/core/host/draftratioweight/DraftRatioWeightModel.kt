package io.legado.app.core.host.draftratioweight

/**
 * 双权重纱批排序注记模型（draftratioweight）。
 *
 * 口径：按出纱量与断纱率两个维度给纱批打分排序，并逐条拆解贡献构成。
 * 两套权重方案可切换；非法批次剔除出排序，不抛异常、不返回 null。
 */

/** 纱批原始记录。batchId 用于回链批号，outputKg 为出纱量，breakRate 为断纱率（0 到 1）。 */
data class YarnBatch(
    val batchId: String,
    val outputKg: Double,
    val breakRate: Double
)

/** 权重方案：均衡方案两项各半；断纱优先方案压低出纱权重、抬高避断权重。 */
enum class Scheme(val label: String, val weightOutput: Double, val weightBreak: Double) {
    BALANCED("均衡", 0.5, 0.5),
    BREAK_FIRST("断纱优先", 0.3, 0.7)
}

/**
 * 排序后的单条结果。
 *
 * @param batchId 回链批号。
 * @param score 综合得分，越高越靠前。
 * @param outShare 出纱段贡献占比：出纱得分在总分中的份额。
 * @param breakShare 断纱段贡献占比：避断得分在总分中的份额。
 * @param rank 名次，从 1 起。
 * @param scheme 本条结果所采用的权重方案，便于对账。
 */
data class RankedBatch(
    val batchId: String,
    val score: Double,
    val outShare: Double,
    val breakShare: Double,
    val rank: Int,
    val scheme: Scheme
) {

    /** 两段贡献占比之和；正常情况下应接近 1.0，仅作自检参照。 */
    val contributionTotal: Double
        get() = outShare + breakShare
}

/** 排序服务的内部常量：无效批次原因码，供统计层盘点。 */
object RankConst {

    /** 出纱量为 NaN / 无穷 / 负值，无法参与归一化。 */
    const val CODE_OUTPUT_BAD = "E_OUTPUT"

    /** 断纱率为 NaN / 无穷，或落在 0 到 1 区间之外。 */
    const val CODE_BREAK_BAD = "E_BREAK"

    /** 批号为空：无溯源锚点，单独剔除。 */
    const val CODE_ID_BAD = "E_ID"
}
