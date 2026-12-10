package io.legado.app.core.host.drumheadweight

/**
 * 舞队排序（鼓面打击层）模型层。
 * 口径：按拍数与整齐度双权重算排序，输出 TopK 与贡献分解；两套权重可切。
 * 本层只定数据结构与权重常量，归一化与排序收口在 Host。
 */

/** 舞队成员：beats 为完成拍数，syncRate 为整齐度 [0,1]。 */
data class DrumheadWeightMember(
    val id: String,
    val beats: Int,
    val syncRate: Double
)

/** 权重方案：两套可切；权重之和恒为 1，保证总分落在 [0,1] 可比区间。 */
enum class DrumheadWeightScheme(
    val label: String,
    val beatWeight: Double,
    val syncWeight: Double
) {
    /** 拍数优先：完成量占七成，整齐度占三成。 */
    BEAT("拍数优先", 0.7, 0.3),

    /** 整齐优先：整齐度占七成，完成量占三成。 */
    SYNC("整齐优先", 0.3, 0.7);

    companion object {
        /** 按名反查；未知名回落拍数优先，保证调用方永不拿到 null。 */
        fun byName(name: String?): DrumheadWeightScheme =
            entries.firstOrNull { it.name == name } ?: BEAT
    }
}

/** 排序名次行：贡献分解拆成拍数部分与整齐部分，便于界面分项展示。 */
data class DrumheadWeightRank(
    val id: String,
    val beats: Int,
    val syncRate: Double,
    val beatPart: Double,
    val syncPart: Double,
    val total: Double,
    val rank: Int
) {
    /** 整齐部分占比：总分接近 0 时记 0，避免除零。 */
    val syncShare: Double
        get() = if (total <= 0.0) 0.0 else syncPart / total
}

/** 排序结果：全量名次 + TopK 截断；非法成员单列 invalidIds，不混入排名。 */
data class DrumheadWeightResult(
    val ok: Boolean,
    val scheme: DrumheadWeightScheme,
    val topK: List<DrumheadWeightRank>,
    val all: List<DrumheadWeightRank>,
    val invalidIds: List<String>,
    val message: String
) {
    /** 排名是否为空：空队列与全非法都走此判定。 */
    val isEmpty: Boolean get() = all.isEmpty()
}

/** 落选原因码：Host 剔人时带回，便于界面说明为何未入排名。 */
object DrumheadWeightInvalidReason {
    /** 编号为空。 */
    const val BLANK_ID = 1

    /** 拍数为负。 */
    const val NEGATIVE_BEATS = 2

    /** 整齐度为 NaN。 */
    const val SYNC_NAN = 3

    /** 整齐度越出 [0,1]。 */
    const val SYNC_OUT_OF_RANGE = 4
}

/** 校验规则常量：整齐度合法区间与拍数下界，单点维护。 */
object DrumheadWeightRules {
    /** 整齐度下界（含）。 */
    const val SYNC_MIN = 0.0

    /** 整齐度上界（含）。 */
    const val SYNC_MAX = 1.0

    /** 拍数下界：不能为负。 */
    const val BEATS_MIN = 0
}
