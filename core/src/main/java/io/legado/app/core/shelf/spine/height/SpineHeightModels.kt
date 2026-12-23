package io.legado.app.core.shelf.spine.height

/**
 * 书脊高度 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：算成 / 数据不足互斥，禁 `null` 兜底；视觉侧（脊条上色、辉光）不在本件。
 */

/** 脊高档位：低 / 中 / 高三档，仅作视觉分组标记，不参与高度几何。 */
enum class SpineHeightTier {
    LOW,
    MID,
    TALL,
}

/**
 * 单书脊高结果（不可变）。
 * @param id 回传输入标识，便于接线层核对。
 * @param spineHeight 钳制后的脊高（格），恒落在 [MIN_SPINE_HEIGHT, MAX_SPINE_HEIGHT] 闭区间。
 * @param effectivePages 参与对数压平的等效页数；空书回落为 0。
 * @param tier 脊高档位，按 [spineHeight] 区间判定。
 * @param blank 是否空书回落最小高；`true` 时 [spineHeight] 即最小脊高。
 */
data class SpineHeightValue(
    val id: String,
    val spineHeight: Float,
    val effectivePages: Float,
    val tier: SpineHeightTier,
    val blank: Boolean,
)

/** 封闭结果：算成 / 数据不足 两态互斥，禁 `null`。 */
sealed class SpineHeightResult {

    /** 已算成：脊高、等效页数、档位齐备。 */
    data class Computed(
        val value: SpineHeightValue,
    ) : SpineHeightResult()

    /** 数据不足 / 规格非法：页数或字数为负等；上层须先补数据，不得猜默认值兜底。 */
    data class InsufficientData(
        val reason: String,
    ) : SpineHeightResult()
}
