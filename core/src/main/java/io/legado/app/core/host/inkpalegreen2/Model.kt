package io.legado.app.core.host.inkpalegreen2

/**
 * 颜料稀释只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移产出新实例；Double 字段 Empty 为 0.0。
 *
 * @param oxide 颜料含量，有效区间 [0.0, 10.0]
 * @param dilution 稀释度，有效区间 [0.0, 1.0]
 * @param saturated 颜料饱和（oxide >= 8.0）标记
 * @param pale 色浅（dilution >= 0.75）标记
 */
data class PalegreenModel(
    val oxide: Double = 0.0,
    val dilution: Double = 0.0,
    val saturated: Boolean = false,
    val pale: Boolean = false,
)

/**
 * 颜料稀释事件族。
 *
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 PalegreenEvent.Reset，不带括号。
 */
sealed class PalegreenEvent {

    /** 直接设定颜料含量与稀释度。 */
    data class Mix(val oxide: Double, val dilution: Double) : PalegreenEvent()

    /** 稀释度加成；delta 允许负数，负数等价反向。 */
    data class Thin(val delta: Double) : PalegreenEvent()

    /** 稠化加成；语义同 Thin，独立事件类型，计数键分开。 */
    data class Fortify(val delta: Double) : PalegreenEvent()

    /** 回到全零初始态。 */
    object Reset : PalegreenEvent()
}
