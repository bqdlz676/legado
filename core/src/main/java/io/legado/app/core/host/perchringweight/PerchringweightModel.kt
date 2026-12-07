package io.legado.app.core.host.perchringweight

/**
 * 双权重排序注记（perchringweight）。
 * 口径：按笼腔体积与耗条量两套指标给笼品排序，输出 TopK 与逐条贡献分解；
 * 体积越大越好，耗条越少越好。只做笼作工艺品评，不碰其他工艺包。
 */

/** 权重方案：均衡。 */
const val SCHEME_BALANCED = "balanced"

/** 权重方案：省条优先。 */
const val SCHEME_BAR_SAVING = "bar_saving"

/**
 * 权重方案。
 * @param key 方案标识，便于落盘后切回
 * @param label 方案名
 * @param wVolume 体积段权重
 * @param wConsume 耗条段权重
 * @param description 适用条件
 */
enum class PerchringweightScheme(
    val key: String,
    val label: String,
    val wVolume: Double,
    val wConsume: Double,
    val description: String
) {
    /** 均衡：体积与省条各占一半，常规品评用。 */
    BALANCED(SCHEME_BALANCED, "均衡", 0.5, 0.5, "两件指标同等看重，适合常规笼品排序"),

    /** 省条优先：耗条权重更高，用料紧的批次优先。 */
    BAR_SAVING(SCHEME_BAR_SAVING, "省条优先", 0.3, 0.7, "优先压低耗条量，体积只作次要参照");

    companion object {
        /** 按标识取方案；未知标识回退均衡，保证调用方拿到确定方案。 */
        fun of(key: String): PerchringweightScheme = entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

/**
 * 待评笼品。
 * @param id 笼品编号
 * @param name 笼品名
 * @param volume 笼腔体积（立方毫米）
 * @param barTotal 竖条总数
 * @param barLength 单条长（毫米）
 */
data class PerchringweightItem(
    val id: String,
    val name: String,
    val volume: Double,
    val barTotal: Int,
    val barLength: Double
)

/**
 * 单件排序结果。
 * @param score 综合得分 [0,1]，越高越靠前
 * @param volumeNorm 体积归一化值 [0,1]
 * @param consumeNorm 耗条归一化值 [0,1]，耗条越少越高
 * @param volumeShare 体积段在得分中的占比（贡献分解）
 * @param consumeShare 耗条段在得分中的占比（贡献分解）
 * @param rank 名次，从 1 开始
 */
data class PerchringweightRanked(
    val item: PerchringweightItem,
    val score: Double,
    val volumeNorm: Double,
    val consumeNorm: Double,
    val volumeShare: Double,
    val consumeShare: Double,
    val rank: Int
)

/**
 * 一批排序的 TopK 结果。
 * 非法笼品不参与打分，单独计入 [invalidCount]，不抛异常、不返回 null。
 */
data class PerchringweightTopKResult(
    val scheme: PerchringweightScheme,
    val k: Int,
    val ranked: List<PerchringweightRanked>,
    val validCount: Int,
    val invalidCount: Int
)

/** 得分下限：归一化加权后落在 0。 */
const val SCORE_MIN = 0.0

/** 得分上限：归一化加权后落在 1。 */
const val SCORE_MAX = 1.0

/** 得分持平容差：两件得分差小于此值视为同档，便于列出平手组。 */
const val SCORE_TIE_EPSILON = 1e-9

/**
 * 一批候选的指标区间：体积与耗条的最小最大值，归一化以此为基准。
 */
data class PerchringweightMetricRange(
    val minVolume: Double,
    val maxVolume: Double,
    val minConsume: Double,
    val maxConsume: Double
)

/**
 * 单件用料报告：体积、耗条总量与单位体积耗条，供省条判断对照。
 */
data class PerchringweightItemReport(
    val item: PerchringweightItem,
    val consume: Double,
    val volume: Double,
    /** 单位体积耗条长度：耗条 / 体积，越小越省料。 */
    val consumePerVolume: Double
)
