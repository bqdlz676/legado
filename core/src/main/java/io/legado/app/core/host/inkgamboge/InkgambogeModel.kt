package io.legado.app.core.host.inkgamboge

/**
 * 藤黄墨纯数据模型（为什么这样做：把藤黄脂量与水温折算成明黄透亮程度与是否发暗的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 藤黄墨规格（不可变，外部只读）。
 *
 * @property gambogeResinG 藤黄脂量（克），钳到 [0, 50]（判据①）。
 * @property waterTempC 水温（℃），钳到 [10, 100]（判据②）。
 */
data class GambogeSpec(
    val gambogeResinG: Float,
    val waterTempC: Float,
)

/**
 * 藤黄墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设脂量时脂量恒 0、水温 0（判据⑥ Empty 口径）。
 * @property brightness 明黄透亮归一值，钳到 [0, 1]（判据③）。
 * @property dulled 水温严格高于 85℃ 时判为发暗（判据④）。
 */
data class GambogeState(
    val spec: GambogeSpec,
    val brightness: Float,
    val dulled: Boolean,
)

/** 事件封闭集合：藤黄墨发动作，调墨规则收口在 [InkgambogeHost]。 */
sealed interface InkgambogeEvent {

    /** 设藤黄脂量；越界钳到 [0, 50]，连续同脂量同水温幂等（判据①⑤）。 */
    data class SetResin(val g: Float) : InkgambogeEvent

    /** 设水温；越界钳到 [10, 100]，连续同水温同脂量幂等（判据②⑤）。 */
    data class SetTemp(val t: Float) : InkgambogeEvent

    /** 复位到未设脂量态；累计统计不清零。 */
    data object Reset : InkgambogeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkgambogeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 脂量或水温越界被钳回。 */
    CLAMPED,

    /** 水温过高，藤黄墨判发暗。 */
    DULLED,

    /** 连续同脂量同水温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dulled）/ Empty（未设脂量）/ Failed。 */
enum class InkgambogeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
