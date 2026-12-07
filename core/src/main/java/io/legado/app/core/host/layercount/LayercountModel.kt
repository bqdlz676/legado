package io.legado.app.core.host.layercount

/**
 * 双权重排序的数据模型：按耗漆量与涂刷道数两套权重给器件打分排序。
 *
 * 口径：漆器工艺注记，分数为组内相对值，不代表绝对成本。
 * 为什么双权重：耗漆量反映材料投入，道数反映工时投入；两套方案可切，适应不同侧重。
 */

/**
 * 权重方案。
 *
 * @param label 方案名。
 * @param wVolume 耗漆量段权重。
 * @param wPass 道数段权重。
 * 两套权重之和均为 1.0，保证分数落在 [0,1] 区间，跨方案可比。
 */
enum class LayerCountScheme(
    val label: String,
    val wVolume: Double,
    val wPass: Double
) {
    /** 均衡：材料与工时各占一半。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 道数优先：工时占七成，材料占三成，适合排产紧张的批次。 */
    PASS_FIRST("道数优先", 0.3, 0.7);

    companion object {
        /** 按名取方案：名不匹配回落 [BALANCED]，避免上层传错名时崩。 */
        fun fromLabel(label: String): LayerCountScheme =
            values().firstOrNull { it.label == label } ?: BALANCED
    }
}

/**
 * 待排序器件。
 *
 * @param id 器件标识；并列时按 id 升序兜底，保证排序结果稳定可复现。
 * @param volumeMl 耗漆量估算，单位 ml。
 * @param passes 涂刷道数。
 */
data class LayerCountItem(
    val id: String,
    val volumeMl: Double,
    val passes: Int
)

/**
 * 归一化上下文：记录组内最大值，供回看分数是按什么基准压到 [0,1] 的。
 *
 * @param maxVolume 组内耗漆量最大值；全 0 时为 0.0。
 * @param maxPasses 组内道数最大值；全 0 时为 0。
 */
data class LayerCountContext(
    val maxVolume: Double,
    val maxPasses: Int
) {
    /** 是否存在可归一的材料量。 */
    val hasVolumeScale: Boolean
        get() = maxVolume > 0.0

    /** 是否存在可归一的工时量。 */
    val hasPassScale: Boolean
        get() = maxPasses > 0
}

/**
 * 单条打分结果。
 *
 * @param rank 名次，从 1 开始。
 * @param item 原器件。
 * @param score 综合分数 [0,1]。
 * @param normVolume 耗漆量归一值 [0,1]。
 * @param normPasses 道数归一值 [0,1]。
 * @param volumeSegment 耗漆段加权值（未归一到占比）。
 * @param passSegment 道数段加权值。
 * @param volumeShare 耗漆段占分数比例 [0,1]。
 * @param passShare 道数段占分数比例 [0,1]。
 * @param scheme 所用权重方案。
 */
data class LayerCountScore(
    val rank: Int,
    val item: LayerCountItem,
    val score: Double,
    val normVolume: Double,
    val normPasses: Double,
    val volumeSegment: Double,
    val passSegment: Double,
    val volumeShare: Double,
    val passShare: Double,
    val scheme: LayerCountScheme
) {
    /** 两段占比之和应为 1.0；分数为 0 时两段占比均回落 0.0。 */
    val decompositionBalanced: Boolean
        get() = Math.abs(volumeShare + passShare - 1.0) <= 0.0001 ||
            (volumeShare == 0.0 && passShare == 0.0)
}
