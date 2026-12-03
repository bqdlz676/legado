package io.legado.app.core.text.layout.fling

import kotlin.math.abs

/**
 * 边界回弹：页面甩过书口后先吃一段过冲，再按回弹比例退回边界原位。
 *
 * 〔为什么要给过冲设上限〕过冲是越过边界的位移，若不封顶，强甩会把相邻页整片盖住；
 * 上限内保留弹性手感，超出部分钳回上限并标 [BounceResult.capped]。
 *
 * 〔为什么回弹不越过原位〕回弹是向边界（原位 0）回收，比例只取 [0,1]：0 仍停在过冲
 * 极值，1 完全归位；越界比例钳入区间并标 [BounceResult.clamped]，回弹终点绝对值
 * 不超过钳制后的过冲，绝不反向弹过原位。
 */

/** 默认过冲上限：上限非正或非有限时回落到此值，防零上限把弹性手感一刀切平。 */
const val DEFAULT_MAX_OVERSHOOT: Double = 48.0

/**
 * 一次回弹估算回执。
 *
 * @property overshoot 钳制后的过冲位移（带符号）；[noBounce] 时为 0.0。
 * @property position 回弹后相对边界原位的位置；绝对值不超过 [overshoot]。
 * @property capped 过冲绝对值超出上限被钳回时为真。
 * @property clamped 回弹比例越出 [0,1] 被钳入时为真。
 * @property noBounce 过冲为 0（或非有限）、本就没有越过边界时为真。
 */
data class BounceResult(
    val overshoot: Double,
    val position: Double,
    val capped: Boolean,
    val clamped: Boolean,
    val noBounce: Boolean,
)

/**
 * 计算过冲钳制与回弹落点。
 *
 * @param overshoot 越过边界的位移（带符号，正负定方向）；0 或非有限记 [BounceResult.noBounce]。
 * @param maxOvershoot 过冲绝对值上限；≤0 或非有限回落 [DEFAULT_MAX_OVERSHOOT]。
 * @param restore 回弹比例，合法区间 [0,1]；越界钳入并标 [BounceResult.clamped]。
 */
fun bounce(overshoot: Double, maxOvershoot: Double, restore: Double): BounceResult {
    val safeOvershoot = if (!overshoot.isFinite()) 0.0 else overshoot
    val limitInvalid = !maxOvershoot.isFinite() || maxOvershoot <= 0.0
    val safeLimit = if (limitInvalid) DEFAULT_MAX_OVERSHOOT else maxOvershoot

    val capped = abs(safeOvershoot) > safeLimit
    val clampedOvershoot = if (capped) {
        safeOvershoot.coerceIn(-safeLimit, safeLimit)
    } else {
        safeOvershoot
    }

    val restoreInvalid = !restore.isFinite() || restore < 0.0 || restore > 1.0
    // NaN 比较恒假、coerceIn 兜不住，非有限直接落 0.0，防回弹位置带出 NaN。
    val safeRestore = when {
        !restore.isFinite() -> 0.0
        restore < 0.0 -> 0.0
        restore > 1.0 -> 1.0
        else -> restore
    }

    // 位置 = 过冲 ×（1 - 回弹比例）：比例 0 留在极值，比例 1 归位 0；因子恒在 [0,1]。
    val position = clampedOvershoot * (1.0 - safeRestore)
    return BounceResult(
        overshoot = clampedOvershoot,
        position = position,
        capped = capped,
        clamped = restoreInvalid,
        noBounce = safeOvershoot == 0.0,
    )
}
