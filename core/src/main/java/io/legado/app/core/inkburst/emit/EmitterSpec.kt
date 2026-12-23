package io.legado.app.core.inkburst.emit

import kotlin.math.PI

/**
 * 墨爆发射口径：锥角、基准初速、数量上限与批次种子。
 *
 * 〔为什么需要本件〕发射锥角 / 速率 / 上限三处口径必须在发射前一次性固定，
 * 发射器只消费规格，不在过程中临时改参，保证同规格两批爆发可逐粒复算。
 *
 * 〔约束〕纯数值纯 JVM：无 IO、无时钟、无随机源；角度单位弧度。
 */
data class EmitterSpec(
    val baseAngle: Double,
    val spread: Double,
    val baseSpeed: Double,
    val maxCount: Int,
    val seed: Int,
) {
    init {
        // 锥半宽必须落在 [0, π]：超过 π 等于全向，口径无意义；负值无方向含义。
        require(spread.isFinite() && spread >= 0.0 && spread <= PI) { "spread 须在 [0, π]" }
        // 基准速率不可为负：负速率等价于方向反转，反转交给角度参数表达。
        require(baseSpeed.isFinite() && baseSpeed >= 0.0) { "baseSpeed 不可为负" }
        // 数量上限至少 1：0 槽位属于空批次，应在调用侧直接出空结果。
        require(maxCount >= 1) { "maxCount 至少为 1" }
        require(baseAngle.isFinite()) { "baseAngle 须有限" }
    }

    /** 归一化锥半宽：防御性收敛，防止外部绕过 init 传入非有限值。 */
    val safeSpread: Double get() = spread.coerceIn(0.0, PI)
}
