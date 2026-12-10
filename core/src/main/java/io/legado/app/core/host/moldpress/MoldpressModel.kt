package io.legado.app.core.host.moldpress

/**
 * 批次权重方案：两套可切的双权重口径。
 *
 * - [BALANCED] 均衡：只数与品相各占一半，适合常规批次排序。
 * - [QUALITY_FIRST] 品相优先：品相权重压到 0.65，只数让位，适合挑精品批次。
 * 权重之和为 1，保证复合分落在 0..1 之间，两套方案的分值可以横向比较。
 */
enum class WeightScheme(
    val pieceWeight: Double,
    val qualityWeight: Double,
    val label: String
) {
    BALANCED(0.50, 0.50, "均衡"),
    QUALITY_FIRST(0.35, 0.65, "品相优先");

    companion object {
        /** 按名称取方案；未知名回落到均衡，避免坏配置打断批次流程。 */
        fun fromName(name: String?): WeightScheme =
            entries.firstOrNull { it.label == name || it.name == name } ?: BALANCED
    }
}

/**
 * 批次条目权重模型：单条只数段、品相段的贡献分解与复合分。
 *
 * 口径：
 * - 只数先按 [PIECE_CAP] 封顶归一到 0..1；品相按 100 分制归一到 0..1。
 * - 复合分 = 只数权重 × 只数归一值 + 品相权重 × 品相归一值。
 * - 贡献占比 = 该段贡献 / 复合分；复合分为 0 时占比记 0，不抛除零异常。
 */
data class MoldpressModel(
    val itemId: String,
    val pieceCount: Int,
    val qualityScore: Double,
    val schemeLabel: String,
    val pieceRatio: Double,
    val qualityRatio: Double,
    val pieceContrib: Double,
    val qualityContrib: Double,
    val composite: Double,
    val pieceShare: Double,
    val qualityShare: Double,
    val code: Int,
    val note: String
) {

    /** 条目是否可入排序：code 为 0。 */
    val isValid: Boolean
        get() = code == CODE_OK

    companion object {
        const val CODE_OK = 0
        const val CODE_PIECE_NEG = 1
        const val CODE_QUALITY_OUT = 2
        const val CODE_NONFINITE = 3

        // 只数归一上限（只）：超过按满格计，防止大批量把复合分顶到失真。
        const val PIECE_CAP = 500

        // 品相满分：品相得分以百分制录入，超出部分裁剪并标注。
        const val QUALITY_MAX = 100.0

        /** 兜底对象：归一值与贡献全部留零，id 原样保留便于回溯。 */
        fun fallback(itemId: String, code: Int, note: String): MoldpressModel = MoldpressModel(
            itemId = itemId,
            pieceCount = 0,
            qualityScore = 0.0,
            schemeLabel = "",
            pieceRatio = 0.0,
            qualityRatio = 0.0,
            pieceContrib = 0.0,
            qualityContrib = 0.0,
            composite = 0.0,
            pieceShare = 0.0,
            qualityShare = 0.0,
            code = code,
            note = note
        )
    }
}
