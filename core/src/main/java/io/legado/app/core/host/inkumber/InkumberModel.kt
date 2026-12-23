package io.legado.app.core.host.inkumber

/**
 * 赭土纯数据模型（为什么这样做：把铁锰比例与煅烧温度折算成暖褐沉稳度与是否发灰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 赭土规格（不可变，外部只读）。
 *
 * @property ironRatio 铁锰比例，钳到 [0, 1]（判据①）。
 * @property calcineTempC 煅烧温度（摄氏度），钳到 [100, 700]（判据②）。
 */
data class UmberSpec(
    val ironRatio: Float,
    val calcineTempC: Int,
)

/**
 * 赭土状态快照（不可变，外部只读）。
 *
 * @property spec 当前赭土规格；未设铁比时铁比恒 0、温度恒 100（判据⑥ Empty 口径）。
 * @property warmBrown 暖褐沉稳归一值，钳到 [0, 1]（判据③）。
 * @property ashen 煅烧温度严格大于 550 摄氏度时判发灰（判据④）。
 */
data class UmberState(
    val spec: UmberSpec,
    val warmBrown: Float,
    val ashen: Boolean,
)

/** 事件封闭集合：赭土发动作，沉稳规则收口在 [InkumberHost]。 */
sealed interface InkumberEvent {

    /** 设铁锰比例；越界钳到 [0, 1]，连续同比同温幂等（判据①⑤）。 */
    data class SetIron(val v: Float) : InkumberEvent

    /** 设煅烧温度；越界钳到 [100, 700]，连续同温同比幂等（判据②⑤）。 */
    data class SetTemp(val n: Int) : InkumberEvent

    /** 复位到未设铁比态；累计统计不清零。 */
    data object Reset : InkumberEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkumberMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 铁比或温度越界被钳回。 */
    CLAMPED,

    /** 温度落发灰闸门以上，赭土判发灰。 */
    ASHEN,

    /** 连续同比同温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ashen）/ Empty（未设铁比）/ Failed。 */
enum class InkumberStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
