package io.legado.app.core.host.readingtaberna

/**
 * 阅读酒馆（taberna）纯数据模型（为什么这样做：把柜台位与酒坛数折算成聚读热闹与是否嘈杂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 酒馆规格（不可变，外部只读）。
 *
 * @property counterSeats 柜台位，钳到 [1, 12]（判据①）。
 * @property amphoraCount 酒坛数，钳到 [0, 60]（判据②）。
 */
data class TabernaSpec(
    val counterSeats: Int,
    val amphoraCount: Int,
)

/**
 * 酒馆状态快照（不可变，外部只读）。
 *
 * @property spec 当前酒馆规格；未设柜台位时柜台位恒 0、酒坛数 0（判据⑥ Empty 口径）。
 * @property liveliness 聚读热闹归一值，钳到 [0, 1]（判据③）。
 * @property noisy 柜台位严格大于 8 时判为嘈杂（判据④）。
 */
data class TabernaState(
    val spec: TabernaSpec,
    val liveliness: Float,
    val noisy: Boolean,
)

/** 事件封闭集合：酒馆发动作，热闹与嘈杂规则收口在 [ReadingtabernaHost]。 */
sealed interface ReadingtabernaEvent {

    /** 设柜台位；越界钳到 [1, 12]，连续同位同坛数幂等（判据①⑤）。 */
    data class SetSeats(val n: Int) : ReadingtabernaEvent

    /** 设酒坛数；越界钳到 [0, 60]，连续同坛数同位幂等（判据②⑤）。 */
    data class SetAmphorae(val n: Int) : ReadingtabernaEvent

    /** 复位到未设柜台位态；累计统计不清零。 */
    data object Reset : ReadingtabernaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 嘈杂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingtabernaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜台位或酒坛数越界被钳回。 */
    CLAMPED,

    /** 柜台位过多，酒馆判嘈杂。 */
    NOISY,

    /** 连续同位同坛数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包字段恒为 Int，当前为预留收口，公共事件不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / noisy）/ Empty（未设柜台位）/ Failed。 */
enum class ReadingtabernaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
