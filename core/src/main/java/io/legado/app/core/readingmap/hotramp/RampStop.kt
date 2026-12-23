package io.legado.app.core.readingmap.hotramp

/**
 * 色阶一档：强度下界 + 对应 ARGB 色（不可变快照）。
 *
 * 〔次序〕stops 按下标升序，minValue 单调不减；阈值等号归上一档
 * （与 `core.stats.heat.grid.HeatLevel` 边界口径一致，两件 FQN 隔离、互不引用）。
 *
 * @property minValue 该档强度下界（含）；达到即入本档
 * @property argb 0xAARRGGBB 色值；零值透明不在本件表达，由 [RampMapper] 统一落 TRANSPARENT
 */
data class RampStop(
    val minValue: Double,
    val argb: Long,
)
