package io.legado.app.core.host.inkmargin

/**
 * 墨边纯数据模型：正文版心四周的留白按阅读进度与批注密度动态伸缩。
 * 为什么这样做：归一状态与事件收口在本包，Host 只做纯函数迁移，不持有 UI / 平台类型；
 * 适用条件：三包互不 import，本包独立声明事件、角色标记与阶段枚举，不引用其他 host 包。
 */

/**
 * 版心留白规格（不可变快照，外部只读）。
 *
 * @property base 基础墨边（dp），已钳到 [8, 48]。
 * @property top 上边距（dp）：有批注时在 base 上加 12，无批注回落 base，最终钳到 [0, 96]。
 * @property bottom 下边距（dp）：有批注时在 base 上加 8，无批注回落 base，最终钳到 [0, 96]。
 */
data class MarginSpec(
    val base: Float,
    val top: Float,
    val bottom: Float,
)

/**
 * 墨边状态快照。
 *
 * @property spec 当前留白规格。
 * @property annotated 是否存在批注；决定 top / bottom 是否在 base 上加宽。
 */
data class InkMarginState(
    val spec: MarginSpec,
    val annotated: Boolean,
)

/** 事件封闭集合：墨边侧发动作，迁移规则收口在 [InkMarginHost]。 */
sealed interface InkMarginEvent {
    /** 设基础墨边；非有限值（NaN / Infinite）被拒（判据④），与当前相同则幂等不下发（判据⑤）。 */
    data class SetBase(val value: Float) : InkMarginEvent

    /** 切换批注态：有批注 top +12 / bottom +8，无批注回落 base（判据②）。 */
    data class SetAnnotated(val flag: Boolean) : InkMarginEvent

    /** 复位到未设 base 的空态。 */
    data object Reset : InkMarginEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 批注态切换 / 输入被拒 / 幂等无新状态。 */
enum class MarginRole {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** base 或 top / bottom 越界被钳回。 */
    CLAMPED,

    /** 批注态发生切换。 */
    TOGGLED,

    /** 非法输入被挡回（含非有限浮点）。 */
    REJECTED,

    /** 与当前状态相同，未下发新快照。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / toggled）/ Empty（未设 base）/ Failed（携带 reason）。 */
enum class MarginStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
