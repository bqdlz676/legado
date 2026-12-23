package io.legado.app.core.host.shelfabacus5

/**
 * 柱顶平板（abacus）轮廓纯数据模型。
 * 为什么这样做：把板格数与倒角毫米数收口成不可变快照，平板感折算与缺损判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 5 以避让已占用的 shelfabacus / shelfabacus2 / shelfabacus3。
 */

/**
 * 柱顶平板规格（不可变，外部只读）。
 *
 * @property tiles 板格数，钳到 [1, 9]，越界计 clamped（判据①）。
 * @property bevelMm 倒角毫米数，钳到 [4, 36]，越界计 clamped（判据②）。
 */
data class Abacus5Spec(
    val tiles: Int,
    val bevelMm: Int,
)

/**
 * 柱顶平板状态快照（不可变，外部只读）。
 *
 * @property spec 当前板格数与倒角；未设板格时为 Empty（判据⑥）。
 * @property plate 平板感 = min(1, 板格/9×0.55 + 倒角/36×0.45)，钳到 [0,1]（判据③）。
 * @property chipped 是否缺损；倒角严格小于 10mm 时为 true（判据④）。
 */
data class Abacus5State(
    val spec: Abacus5Spec,
    val plate: Float,
    val chipped: Boolean,
)

/** 事件封闭集合：设板格 / 设倒角 / 复位；钳制、缺损与幂等规则收口在 [ShelfAbacus5Host]。 */
sealed interface Shelfabacus5Event {

    /** 设板格数；钳到 [1, 9]，越界计 clamped（判据①）。 */
    data class SetTiles(val n: Int) : Shelfabacus5Event

    /** 设倒角毫米数；钳到 [4, 36]，越界计 clamped（判据②）。 */
    data class SetBevel(val mm: Int) : Shelfabacus5Event

    /** 复位到未设板格态；累计统计不清零。 */
    data object Reset : Shelfabacus5Event
}

/** 本包内收口标记：常规接受 / 板格或倒角钳制 / 缺损触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Shelfabacus5Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 板格数或倒角越界被钳回区间。 */
    CLAMPED,

    /** 倒角严格小于 10mm，平板缺损。 */
    CHIPPED,

    /** 连续相同 (tiles, bevelMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chipped）/ Empty（未设板格）/ Failed。 */
enum class Shelfabacus5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
