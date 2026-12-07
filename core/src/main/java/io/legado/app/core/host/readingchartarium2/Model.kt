package io.legado.app.core.host.readingchartarium2

/**
 * 书板尺寸只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移产出新实例。
 *
 * @param spine 书脊厚度，有效区间 [0, 180]
 * @param cape 护板宽度，有效区间 [0, 64]
 * @param wide 宽板标记（latch：置真后不回落，Reset 除外）
 * @param deepCape 深护板标记（可真可假，不 latch）
 */
data class ChartariumModel(
    val spine: Int = 0,
    val cape: Int = 0,
    val wide: Boolean = false,
    val deepCape: Boolean = false,
)

/**
 * 书板尺寸事件族。
 *
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChartariumEvent.Reset，不带括号。
 */
sealed class ChartariumEvent {

    /** 直接设定书脊与护板。 */
    data class Fit(val spine: Int, val cape: Int) : ChartariumEvent()

    /** 书脊厚度加成。 */
    data class Widen(val delta: Int) : ChartariumEvent()

    /** 护板宽度加成。 */
    data class Deepen(val delta: Int) : ChartariumEvent()

    /** 回到全零初始态，latch 一并清零。 */
    object Reset : ChartariumEvent()
}
