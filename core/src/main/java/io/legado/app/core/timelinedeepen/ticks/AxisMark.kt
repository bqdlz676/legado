package io.legado.app.core.timelinedeepen.ticks

/**
 * 刻度在轴上的位置角色：起点 / 终点 / 普通内点（不可变纯数据）。
 *
 * 为什么单列角色：首尾边界刻度是强制落点，即便没对齐到档位也要刻；内点才是档位对齐
 * 产物。角色分开，视觉侧才能把首尾画成实心、内点画成细线，不必再从年份反推位置。
 */
enum class MarkRole {
    /** 区间起始年，强制落刻度。 */
    START,

    /** 区间结束年，强制落刻度。 */
    END,

    /** 档位对齐命中的普通内点。 */
    REGULAR,
}

/**
 * 单个年代刻度（不可变纯数据）。
 *
 * 〔口径〕
 * - [year] 为带符号公历年数值（公元前记负数）；本件只做数值数轴，不做「无公元 0 年」
 *   折算，也不拒绝 0 年——那部分口径归 chronicle 与 `timeline.EraAxisTicks`，本件
 *   不复制其天文序数换算。
 * - [unit] 为该刻度所属档位；内点按档位向下对齐，首尾刻度保留原始边界年。
 * - [role] 见 [MarkRole]；同年份重复落点时首尾角色优先，内点不覆盖边界。
 */
data class AxisMark(
    /** 刻度年份（带符号数值）。 */
    val year: Int,
    /** 命中档位。 */
    val unit: TickUnit,
    /** 位置角色。 */
    val role: MarkRole,
)
