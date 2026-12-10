package io.legado.app.core.host.cordbundleweight

/**
 * 卷册双权重排序模型。
 *
 * 两套权重并列可切：字数优先看篇幅，完藏优先看保存状态。
 * 每件藏品的总分拆成字数贡献与保存贡献两段，输出时随名次一并带出，
 * 便于复核排序由哪一段驱动。
 */

/** 保存状态：因子越高越完整；散佚仍留低因子，不直接清零出局。 */
enum class Preservation(val factor: Double, val label: String) {
    /** 完璧：无损，因子满格。 */
    INTACT(1.0, "完璧"),

    /** 残损：局部缺脱，因子六折。 */
    DAMAGED(0.6, "残损"),

    /** 散佚：仅存著录或残篇，因子二折。 */
    LOST(0.2, "散佚");

    companion object {
        /** 按名目反查状态；不匹配返回 null。 */
        fun fromLabel(label: String): Preservation? {
            return values().firstOrNull { it.label == label }
        }
    }
}

/** 权重方案：charWeight 配字数段，preserveWeight 配保存段，两套互切。 */
enum class WeightScheme(
    val charWeight: Double,
    val preserveWeight: Double,
    val label: String
) {
    /** 字数优先：篇幅占七成，保存占三成。 */
    CHAR_FIRST(0.7, 0.3, "字数优先"),

    /** 完藏优先：保存占七成，篇幅占三成。 */
    PRESERVE_FIRST(0.3, 0.7, "完藏优先");

    companion object {
        /** 按名目反查方案；不匹配回退字数优先，保证总有方案可用。 */
        fun fromLabel(label: String): WeightScheme {
            return values().firstOrNull { it.label == label } ?: CHAR_FIRST
        }
    }
}

/** 待排序藏品：编号、字数、保存状态。 */
data class WeightItem(
    val id: String,
    val chars: Long,
    val preservation: Preservation
) {
    /** 缺录字数兜底：负字数按零计，不产生负贡献。 */
    val safeChars: Long
        get() = chars.coerceAtLeast(0L)

    /** 藏品描述：编号配状态与字数，供日志与落表。 */
    val description: String
        get() = "$id（${preservation.label}，$safeChars 字）"
}

/** 单件得分：两段贡献分列，total 为两段加权之和；rank 从 1 起。 */
data class WeightScore(
    val itemId: String,
    val charPart: Double,
    val preservePart: Double,
    val total: Double,
    val rank: Int
) {
    /** 字数段占总分比例；总分为零时记 0，避免除零。 */
    val charShare: Double
        get() = if (total <= 0.0) 0.0 else charPart / total

    /** 保存段占总分比例；总分为零时记 0。 */
    val preserveShare: Double
        get() = if (total <= 0.0) 0.0 else preservePart / total

    /** 名次文案：rank 从 1 起；未入榜 rank 为 0 时记“未入榜”。 */
    val rankLabel: String
        get() = if (rank <= 0) "未入榜" else "第 $rank 名"
}

/** 一批排序结果：方案、截断后的 TopK 得分列表。 */
data class WeightRanking(
    val scheme: WeightScheme,
    val requestedK: Int,
    val scores: List<WeightScore>
) {
    /** 入榜件数：榜单长度。 */
    val rankedCount: Int
        get() = scores.size

    /** 榜首编号：空榜记空串。 */
    val topItemId: String
        get() = scores.firstOrNull()?.itemId ?: ""

    /** 榜单是否为空：空榜上层走空态展示。 */
    val isEmpty: Boolean
        get() = scores.isEmpty()

    /** 方案名目：随榜单带出，便于对照两套权重。 */
    val schemeLabel: String
        get() = scheme.label
}
