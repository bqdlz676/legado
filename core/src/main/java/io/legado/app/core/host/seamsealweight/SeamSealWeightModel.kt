package io.legado.app.core.host.seamsealweight

/**
 * 用板量—双权重排序数据模型。
 * 口径：每件箱品带有效容积与耗板量两项；排序按两套可切权重方案打分，
 * 逐条分解容积段占比与耗板段占比，模型只承载数值，计算归 Host，汇总归 Stats。
 */

/** 条目无效原因：定位是哪一项数值不合格，便于下料单退回对应字段返工。 */
enum class SeamSealInvalidReason {
    /** 两项都合格，可参与排序。 */
    VALID,

    /** 容积为 NaN 或无穷大。 */
    NAN_VOLUME,

    /** 耗板量为 NaN 或无穷大。 */
    NAN_BOARD,

    /** 容积为负，几何口径不成立。 */
    NEGATIVE_VOLUME,

    /** 耗板量为负，用料口径不成立。 */
    NEGATIVE_BOARD
}

/** 箱品条目：名称、有效容积、耗板量；不合格原因由 invalidReason 给出。 */
data class SeamSealWeightItem(
    val name: String,
    val volume: Double,
    val boardUsage: Double
) {
    /** 不合格原因判定：先查有限性，再查负值；顺序固定，避免同一字段命中两个原因。 */
    fun invalidReason(): SeamSealInvalidReason = when {
        !volume.isFinite() -> SeamSealInvalidReason.NAN_VOLUME
        !boardUsage.isFinite() -> SeamSealInvalidReason.NAN_BOARD
        volume < 0.0 -> SeamSealInvalidReason.NEGATIVE_VOLUME
        boardUsage < 0.0 -> SeamSealInvalidReason.NEGATIVE_BOARD
        else -> SeamSealInvalidReason.VALID
    }

    /** 是否可参与排序：原因是 VALID 才进排名，只在汇总计数里留痕。 */
    fun isValid(): Boolean = invalidReason() == SeamSealInvalidReason.VALID
}

/** 双权重方案：容积权重与省板权重之和恒为 1，保证打分口径可比。 */
enum class SeamSealWeightScheme(
    val volumeWeight: Double,
    val boardWeight: Double,
    val label: String
) {
    /** 均衡：容积与省板各占一半，适用于选品无明显倾向的日常下料。 */
    BALANCED(0.5, 0.5, "均衡"),

    /** 省板优先：耗板量权重更高，适用于木料紧张、优先挑省板箱品的批次。 */
    BOARD_SAVING(0.3, 0.7, "省板优先");

    companion object {
        /** 按名称取方案；未知名称回落均衡，避免外部传错串导致异常。 */
        fun fromName(name: String?): SeamSealWeightScheme =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

/**
 * 排名条目：逐条贡献分解。
 * volumeShare 为容积段占比，boardShare 为耗板段占比，savingShare 为省板得分占比（1 − 耗板占比）。
 */
data class SeamSealWeightEntry(
    val rank: Int,
    val name: String,
    val volume: Double,
    val boardUsage: Double,
    val volumeShare: Double,
    val boardShare: Double,
    val savingShare: Double,
    val volumeContribution: Double,
    val boardContribution: Double,
    val score: Double
)

/** 贡献分解视图：把条目里的占比与加权贡献单独成组，供报表逐项展开。 */
data class SeamSealWeightBreakdown(
    val volumeShare: Double,
    val boardShare: Double,
    val savingShare: Double,
    val volumeContribution: Double,
    val boardContribution: Double
)

/** 排序汇总口径：方案名、条目数、平均分、最佳条目与两项总量。 */
data class SeamSealWeightSummary(
    val schemeLabel: String,
    val sampleCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val bestName: String,
    val avgScore: Double,
    val totalVolume: Double,
    val totalBoardUsage: Double
)
