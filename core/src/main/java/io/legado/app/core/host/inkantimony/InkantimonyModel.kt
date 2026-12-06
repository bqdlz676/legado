package io.legado.app.core.host.inkantimony

/**
 * 锑黄墨纯数据模型。
 * 为什么这样做：把锑矿粉细度与烧成温度收口成不可变快照，金黄覆盖与析出判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 锑墨规格（不可变，外部只读）。
 *
 * @property powderMicron 矿粉细度（微米），钳到 [1, 80]，越界计 clamped（判据①）。
 * @property fireTempC 烧成温度（℃），钳到 [200, 1100]，越界计 clamped（判据②）。
 */
data class AntimonySpec(
    val powderMicron: Float,
    val fireTempC: Int,
)

/**
 * 锑墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前细度与温度；未设矿粉时为 Empty（判据⑥）。
 * @property coverage 金黄覆盖度 = min(1, (80-细度)/79×0.5 + 温度/1100×0.5)，钳到 [0,1]（判据③）。
 * @property exuded 是否析出；烧成温度 > 900℃ 时为 true（判据④）。
 */
data class AntimonyState(
    val spec: AntimonySpec,
    val coverage: Float,
    val exuded: Boolean,
)

/** 事件封闭集合：设矿粉细度 / 设烧成温度 / 复位；钳制、析出与幂等规则收口在 [InkantimonyHost]。 */
sealed interface InkantimonyEvent {

    /** 设矿粉细度（微米）；越界钳到 [1, 80]，计 clamped（判据①）。 */
    data class SetPowder(val v: Float) : InkantimonyEvent

    /** 设烧成温度（℃）；越界钳到 [200, 1100]，计 clamped（判据②）。 */
    data class SetTemp(val t: Int) : InkantimonyEvent

    /** 复位到未设矿粉态；累计统计不清零。 */
    data object Reset : InkantimonyEvent
}

/** 本包内收口标记：常规接受 / 细度或温度钳制 / 析出触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkantimonyMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 矿粉细度或烧成温度越界被钳回。 */
    CLAMPED,

    /** 触发析出判定（温度 > 900℃）。 */
    EXUDED,

    /** 连续相同 (powderMicron, fireTempC)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / exuded）/ Empty（未设矿粉）/ Failed。 */
enum class InkantimonyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
