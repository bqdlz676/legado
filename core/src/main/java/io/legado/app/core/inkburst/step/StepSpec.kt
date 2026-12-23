package io.legado.app.core.inkburst.step

/**
 * 步进口径：阻力系数、重力加速度与寿命区间。
 *
 * 〔为什么需要本件〕阻力 / 重力 / 寿命三处物理参数固定为一份规格，积分器只消费，
 * 避免各帧临时算参数导致同一步长两次推进结果不一致。
 *
 * 〔约束〕纯数值纯 JVM：无 IO、无时钟、无随机；速率单位 px/秒，时间单位毫秒。
 */
data class StepSpec(
    val drag: Double,
    val gravity: Double,
    val minLifeMs: Long,
    val maxLifeMs: Long,
) {
    init {
        // 阻力系数 ≥0：负阻力等于自我加速，不是阻尼口径。
        require(drag.isFinite() && drag >= 0.0) { "drag 不可为负" }
        require(gravity.isFinite()) { "gravity 须有限" }
        // 寿命区间必须正向：min ≤ max；寿命为毫秒长整型，不碰系统钟。
        require(minLifeMs >= 0L && maxLifeMs >= minLifeMs) { "寿命区间须正向" }
    }

    /** 阻力系数安全值：防御性收敛到非负。 */
    val safeDrag: Double get() = drag.coerceAtLeast(0.0)
}
