package io.legado.app.core.scrollletter.axis

/**
 * 卷轴横轴 · 行程规格纯数据（纯 JVM，零 Android / ui 依赖）。
 * 为什么归 axis：横轴总行程、展开时长、到端回弹量是速率曲线推演与回弹衰减的输入端口；
 * 本件只载不可变数值，不做绘制、不读系统钟，决策计算归 [ScrollAxisLayout]。
 */
object ScrollAxisConstants {

    /** 浮点比较容差（格）：行程折算与回弹衰减的累计误差约 1e-6，留此容差避免「恰好贴边」被误判溢出。 */
    const val EPSILON: Float = 1e-6f

    /** 回弹量相对总行程的比例上限：超过则回弹压住正文，走数据不足分支，不猜默认回弹兜底。 */
    const val MAX_OVERSHOOT_RATIO: Float = 0.25f

    /** 回弹衰减时长（毫秒）：到端后回弹量在此窗口内线性衰减到 0；固定常量，不读系统钟。 */
    const val REBOUND_DURATION_MS: Long = 300L
}

/**
 * 卷轴横轴展开规格（不可变；单位格 / 毫秒）。
 * @param totalTravelCells 横轴总行程（格）；非正数属非法几何。
 * @param durationMs 展开全程时长（毫秒）；非正数属非法时长。
 * @param overshootCells 到端回弹量（格）；非负，且不得超过总行程的 [ScrollAxisConstants.MAX_OVERSHOOT_RATIO]。
 */
data class ScrollAxisSpec(
    val totalTravelCells: Float,
    val durationMs: Long,
    val overshootCells: Float,
)
