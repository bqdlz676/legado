package io.legado.app.core.heatcal.level

/**
 * 阅读强度五档：NONE 无记录 → MAX 最高强度。
 * 枚举顺序即强度升序，分级器与配色都按此顺序取值。
 */
enum class HeatLevel {
    NONE,
    LOW,
    MID,
    HIGH,
    MAX
}
