package io.legado.app.core.host.ridgefold

/**
 * 3D 地形山脊折线纯数据模型（为什么这样做：把等高折线的归一化、视点倾角与投影折点序列
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import）。
 */

/**
 * 山脊折点（归一化之后不可变，外部只读）。
 *
 * @property x 横轴位置，钳到 [0, 1]（判据②）。
 * @property height 山脊高度；小于 0 回落 0 计 invalid（判据②）。
 */
data class RidgePoint(
    val x: Float,
    val height: Float,
)

/**
 * 山脊状态快照（不可变，外部只读）。
 *
 * @property points 归一化去重之后的折点序列。
 * @property viewTilt 视点倾角，钳到 [0, 1]：0 正视、1 侧视（判据③）。
 * @property projected [Project] 算出的投影高度序列；有效点不足时为空（判据①）。
 */
data class RidgeState(
    val points: List<RidgePoint>,
    val viewTilt: Float,
    val projected: List<Float>,
)

/** 事件封闭集合：地形侧发动作，归一与投影规则收口在 [RidgefoldHost]。 */
sealed interface RidgefoldEvent {

    /** 载入折线点列；x 钳制、height 负值归零、同 x 保留更高者（判据②⑤）。 */
    data class DataReady(val points: List<RidgePoint>) : RidgefoldEvent

    /** 设视点倾角；越界钳到 [0, 1]（判据③）。 */
    data class SetTilt(val tilt: Float) : RidgefoldEvent

    /** 按当前倾角计算投影高度序列；有效点少于 2 时 projected 为空（判据①④）。 */
    data object Project : RidgefoldEvent

    /** 复位到无点态；累计统计不清零。 */
    data object Reset : RidgefoldEvent
}

/** 本包内收口标记：常规接受 / 高度非法 / 越界钳制 / 点不足成脊 / 同 x 去重 / 空态拒入。 */
enum class RidgeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** height < 0，回落 0。 */
    INVALID,

    /** x 或倾角越界被钳回。 */
    CLAMPED,

    /** 有效点少于 2，无法成脊，projected 为空。 */
    TOO_FEW,

    /** 相同 x 折叠，保留 height 更大者。 */
    DEDUPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid / deduped）/ Empty（无点）/ Failed。 */
enum class RidgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
