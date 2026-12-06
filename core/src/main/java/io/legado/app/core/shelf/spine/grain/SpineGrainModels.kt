package io.legado.app.core.shelf.spine.grain

/**
 * 纹理颗粒 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：算成 / 数据不足互斥，禁 `null` 兜底；颗粒绘制、墨爆粒子归接线层另单。
 */

/**
 * 单书纹理强度结果（不可变）。
 * @param id 回传输入标识。
 * @param category 归并后的分类键；空白已折叠为默认分类。
 * @param ageMs 钳制后的书龄（毫秒）；入库晚于当前时间的越界书龄钳为 0。
 * @param ageComponent 年龄分量 0..1；按书龄 / 满档书龄线性折算后钳制。
 * @param categoryComponent 分类分量 0..1；同一分类键恒等，不混入个体随机。
 * @param intensity 合成纹理强度 0..1；加权后越界一律钳回闭区间。
 * @param deduplicated 是否同类去重；`true` 表示分类分量按分类键归一，同分类书不撒不同纹理。
 */
data class SpineGrainValue(
    val id: String,
    val category: String,
    val ageMs: Long,
    val ageComponent: Float,
    val categoryComponent: Float,
    val intensity: Float,
    val deduplicated: Boolean,
)

/** 封闭结果：算成 / 数据不足 两态互斥，禁 `null`。 */
sealed class SpineGrainResult {

    /** 已算成：单书强度齐备。 */
    data class Computed(
        val value: SpineGrainValue,
    ) : SpineGrainResult()

    /** 数据不足 / 规格非法：时间戳为负等；上层须先补数据，不得猜默认强度兜底。 */
    data class InsufficientData(
        val reason: String,
    ) : SpineGrainResult()
}

/**
 * 批量纹理报告（不可变）。
 * @param entries 逐本强度结果，次序与输入一致。
 * @param categoryProfile 分类键 → 分类分量基准表；同类去重后同键同值，供接线层按分类取纹理。
 */
data class SpineGrainReport(
    val entries: List<SpineGrainValue>,
    val categoryProfile: Map<String, Float>,
)
