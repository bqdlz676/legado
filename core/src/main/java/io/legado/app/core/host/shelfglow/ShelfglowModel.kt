package io.legado.app.core.host.shelfglow

/**
 * 书架柔光纯数据模型（为什么这样做：把背板光斑序列与选中位置收口成不可变快照，
 * 光斑半径与强度衰减规则留在 Host 迁移器内；适用条件：纯 JVM 调度层，
 * 三包互不 import，不持有任何平台 / Compose / UI 类型，也不读系统时钟）。
 */

/**
 * 单个背板光斑。
 *
 * @property index 光斑对应书序下标。
 * @property radius 柔光半径，全书架统一恒为 1.0（判据②）。
 * @property intensity 光斑强度，按到选中态距离衰减后钳到 [0, 0.5]（判据②③）。
 */
data class GlowSpot(
    val index: Int,
    val radius: Float,
    val intensity: Float,
)

/**
 * 书架柔光状态快照（不可变，外部只读）。
 *
 * @property spots 当前背板光斑序列；无书时为空。
 * @property selectedIndex 当前选中书序下标；无书时为 -1。
 */
data class ShelfglowState(
    val spots: List<GlowSpot>,
    val selectedIndex: Int,
)

/** 事件封闭集合：视觉侧只发事件，衰减 / 钳制 / 重算规则收口在 [ShelfglowHost]。 */
sealed interface ShelfglowEvent {

    /** 按书数铺光斑；count ≤0 不放光斑（判据①②）。 */
    data class DataReady(val count: Int) : ShelfglowEvent

    /** 切换选中书；越界被拒，选中变化后全部强度重算（判据④⑤）。 */
    data class Select(val index: Int) : ShelfglowEvent

    /** 复位到无书快照；累计统计不清零。 */
    data object Reset : ShelfglowEvent
}

/** 本包内收口标记：常规接受 / 强度钳制 / 选中切换全量重算 / 越界输入拒入。 */
enum class ShelfglowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 强度越出 [0, 0.5] 被钳回（防御性支路，公式天然落在此区间内）。 */
    CLAMPED,

    /** 选中索引变化，所有光斑强度重算。 */
    REFLOWED,

    /** 选中下标越界或空书架选择被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / reflowed）/ Empty（无书）/ Failed。 */
enum class ShelfglowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
