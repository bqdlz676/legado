package io.legado.app.core.host.inkmalachite5

/**
 * 石绿（malachite）纯数据模型（为什么这样做：把条带层数、绿比与折算出的苍翠调 / 是否显纹收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 * 类型前缀带 5：malachite 系列已占用，本包为第五版。
 */

/**
 * 石绿规格（不可变，外部只读）。
 *
 * @property band 条带层数，钳到 [0, 14]，越界计 clamped（判据①）。
 * @property greenRatio 绿比，钳到 [0, 1]，越界计 clamped；非有限值落 Failed（判据②）。
 */
data class Malachite5Spec(
    val band: Int,
    val greenRatio: Float,
)

/**
 * 石绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property verdant 苍翠调 = 条带/14×0.6 + 绿比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property banded 是否显纹；条带 >= 12 时 banded=true，计 banded（判据④）。
 */
data class Malachite5State(
    val spec: Malachite5Spec,
    val verdant: Float,
    val banded: Boolean,
)

/** 事件封闭集合：石绿侧发动作，钳制、显纹与幂等校验规则收口在 [Inkmalachite5Host]。 */
sealed interface Inkmalachite5Event {

    /** 设条带层数；钳到 [0, 14]，越界计 clamped（判据①）。 */
    data class SetBand(val n: Int) : Inkmalachite5Event

    /** 设绿比；钳到 [0, 1]，NaN / ±Inf 落 Failed 计 INVALID（判据②）。 */
    data class SetGreen(val v: Float) : Inkmalachite5Event

    /** 复位到未设条带态；累计统计不清零。 */
    data object Reset : Inkmalachite5Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 显纹 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkmalachite5Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 条带或绿比越界被钳回区间。 */
    CLAMPED,

    /** 条带 >= 12，石绿显出层叠纹带。 */
    BANDED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设条带 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / banded）/ Empty（未设条带）/ Failed。 */
enum class Inkmalachite5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
