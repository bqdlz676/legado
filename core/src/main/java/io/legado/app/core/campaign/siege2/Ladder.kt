package io.legado.app.core.campaign.siege2

import kotlin.math.sin
import kotlin.math.toRadians

/**
 * 云梯梯长结果快照。
 *
 * @param length 梯长；invalid 兜底为墙高
 * @param invalid 仰角非法标记：仰角 ≤0° 或 ≥90°
 */
data class LadderOutcome(
    val length: Double,
    val invalid: Boolean,
)

/**
 * 云梯高度推算器：由墙高与仰角求梯长（直角三角形，梯为斜边）。
 *
 * 口径与兜底：
 * - 梯长 = 墙高 / sin(仰角)；仰角 ≤0° 或 ≥90° 判 invalid，回退梯长 = 墙高，
 *   避免 sin 趋零除出无穷大，也排除直角贴墙的退化情形。
 * - 墙高为负按 0 计；角度单位为度。
 *
 * 注：对象名 `SiegeLadder` 避让仓内既有 `Ladder`（text/layout/ladder2）。
 */
object SiegeLadder {

    /**
     * 推算梯长。
     *
     * @param wallHeight 城墙高度
     * @param angleDeg 架梯仰角（度）
     */
    fun length(wallHeight: Double, angleDeg: Double): LadderOutcome {
        val h = if (wallHeight > 0.0) wallHeight else 0.0
        if (angleDeg <= 0.0 || angleDeg >= 90.0) return LadderOutcome(h, invalid = true)
        val length = h / sin(angleDeg.toRadians())
        return LadderOutcome(length, invalid = false)
    }
}
