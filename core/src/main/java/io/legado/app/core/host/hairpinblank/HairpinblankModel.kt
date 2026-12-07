package io.legado.app.core.host.hairpinblank

/**
 * 空态兜底包（hairpinblank）：六种异常输入各返确定对象，不许 null、不许崩。
 * 口径：空尺寸 / 零格数 / 负径 / 全 NaN / 极巨 / 极微，外加健康一档；
 * 兜底条目所有数值字段归零且有限，safe 标记为 false，供上层按档分流。
 */

/** 处理三态：Empty 未喂入；Ready 健康成立；Failed 落入兜底档。 */
enum class HairpinblankStage {
    Empty,
    Ready,
    Failed
}

/** 兜底归因档：六类异常加负高（同族补全）与健康档，枚举不散字符串。 */
enum class HairpinGuard {
    Healthy,
    EmptySize,
    ZeroCells,
    NegativeDiameter,
    NegativeHeight,
    AllNaN,
    ExtremeHuge,
    ExtremeTiny
}

/**
 * 一次体检的不可变结果。
 * @param safe 是否健康可采用；只有 Healthy 档为 true
 * @param totalVolume / cellVolume / fillRatio 兜底条目一律归零，保证全有限
 */
data class HairpinblankModel(
    val stage: HairpinblankStage,
    val guard: HairpinGuard,
    val diameter: Double,
    val height: Double,
    val cells: Int,
    val filledVolume: Double,
    val totalVolume: Double,
    val cellVolume: Double,
    val fillRatio: Double,
    val safe: Boolean,
    val message: String
) {
    companion object {
        /** 空态占位：字段全零、safe 假，供无数据时直接持有，不出 null。 */
        val Empty = HairpinblankModel(
            stage = HairpinblankStage.Empty,
            guard = HairpinGuard.Healthy,
            diameter = 0.0,
            height = 0.0,
            cells = 0,
            filledVolume = 0.0,
            totalVolume = 0.0,
            cellVolume = 0.0,
            fillRatio = 0.0,
            safe = false,
            message = "empty"
        )
    }
}
