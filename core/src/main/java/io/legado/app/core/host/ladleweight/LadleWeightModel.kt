package io.legado.app.core.host.ladleweight

/**
 * ladleweight 包：酒样双权重排序（容量段 + 酒度段），输出 TopK 与逐条贡献分解。
 * 仅做样本注记排序，不构成饮用建议；非法样本回落零分，不抛异常。
 */

/** 待排序酒样：编号 + 容量（毫升）+ 酒度（度）。 */
data class LadleWeightSample(
    val id: String,
    val capacityMl: Double,
    val degree: Double
)

/**
 * 两套可切权重方案：
 * [BALANCED] 均衡：容量与酒度各占一半；
 * [DEGREE_FIRST] 酒度优先：酒度占七成、容量占三成。
 * 权重写死在枚举里，切换方案只需换枚举，避免调用方临时配比例造成口径漂移。
 */
enum class LadleWeightScheme(
    val label: String,
    val capacityWeight: Double,
    val degreeWeight: Double
) {
    BALANCED("均衡", 0.5, 0.5),
    DEGREE_FIRST("酒度优先", 0.3, 0.7);

    companion object {
        /** 按名取方案；未知名回落 [BALANCED]，保证调用方拿到确定对象。 */
        fun fromName(name: String?): LadleWeightScheme = when (name) {
            DEGREE_FIRST.name -> DEGREE_FIRST
            else -> BALANCED
        }
    }
}

/** 分段得分常量：容量段按毫升分四档，酒度段按五阶映射，取值均落在 [0, 1]。 */
object LadleWeightSegment {
    // 容量档边界（毫升）：左闭右开；100.0 归中档，500.0 归高档，1000.0 归满档。
    const val CAP_LOW: Double = 100.0
    const val CAP_MID: Double = 500.0
    const val CAP_HIGH: Double = 1000.0

    // 酒度档边界（度）：左闭右开；4.0 归浆段，10.0 归酤段，18.0 归醇段，28.0 归酎段。
    const val DEG_JIANG_BOUND: Double = 4.0
    const val DEG_GU_BOUND: Double = 10.0
    const val DEG_CHUN_BOUND: Double = 18.0
    const val DEG_ZHOU_BOUND: Double = 28.0

    const val SCORE_ZERO: Double = 0.0
    const val SCORE_LOW: Double = 0.2
    const val SCORE_MID: Double = 0.5
    const val SCORE_HIGH: Double = 0.8
    const val SCORE_FULL: Double = 1.0

    // 酒度段映射：醴 0.2、浆 0.4、酤 0.6、醇 0.8、酎 1.0；非法度数 0.0。
    const val DEG_LI: Double = 0.2
    const val DEG_JIANG: Double = 0.4
    const val DEG_GU: Double = 0.6
    const val DEG_CHUN: Double = 0.8
    const val DEG_ZHOU: Double = 1.0
}

/** 段得分到中文档名的映射：分数与档名一一对应，注记表直接取用，避免两处措辞漂移。 */
object LadleWeightLabel {

    /** 容量段档名：零分对应非法 / 空容量。 */
    fun capacityLabel(segment: Double): String = when (segment) {
        LadleWeightSegment.SCORE_LOW -> "小容量"
        LadleWeightSegment.SCORE_MID -> "中容量"
        LadleWeightSegment.SCORE_HIGH -> "大容量"
        LadleWeightSegment.SCORE_FULL -> "满容量"
        else -> "零容量"
    }

    /** 酒度段档名：与五阶一一对应；零分对应非法度数。 */
    fun degreeLabel(segment: Double): String = when (segment) {
        LadleWeightSegment.DEG_LI -> "醴段"
        LadleWeightSegment.DEG_JIANG -> "浆段"
        LadleWeightSegment.DEG_GU -> "酤段"
        LadleWeightSegment.DEG_CHUN -> "醇段"
        LadleWeightSegment.DEG_ZHOU -> "酎段"
        else -> "不入段"
    }
}
