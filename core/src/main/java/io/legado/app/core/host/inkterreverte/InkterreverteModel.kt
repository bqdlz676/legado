package io.legado.app.core.host.inkterreverte

/**
 * 绿土墨（terre verte）纯数据模型（为什么这样做：把含铁绿泥比例与研磨时长归一后的
 * 灰绿底调、发黄判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 绿土墨规格（不可变，外部只读）。
 *
 * @property glauconiteRatio 含铁绿泥比例，钳到 [0, 1]（判据①）。
 * @property grindMinutes 研磨时长（分钟），钳到 [0, 120]（判据②）。
 */
data class TerreverteSpec(
    val glauconiteRatio: Float,
    val grindMinutes: Int,
)

/**
 * 绿土墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前绿土墨规格；未设绿泥时比例取下限、时长取下限（判据⑥ Empty）。
 * @property undertone 灰绿底调归一值，钳到 [0, 1]（判据③）。
 * @property yellowed 是否发黄；研磨时长严格大于 90 为 true（判据④）。
 */
data class TerreverteState(
    val spec: TerreverteSpec,
    val undertone: Float,
    val yellowed: Boolean,
)

/** 事件封闭集合：排版侧发动作，绿土墨规则收口在 [InkterreverteHost]。 */
sealed interface InkterreverteEvent {

    /** 设绿泥比例；越界钳到 [0, 1]，同比例同时长幂等（判据①⑤）。 */
    data class SetGlauconite(val v: Float) : InkterreverteEvent

    /** 设研磨时长；越界钳到 [0, 120]，同比例同时长幂等（判据②⑤）。 */
    data class SetMinutes(val m: Int) : InkterreverteEvent

    /** 复位到无绿泥态；累计统计不清零。 */
    data object Reset : InkterreverteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发黄 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkterreverteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 比例或时长越界被钳回。 */
    CLAMPED,

    /** 研磨超时，墨色发黄。 */
    YELLOWED,

    /** 连续同比例同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / yellowed）/ Empty（未设绿泥）/ Failed。 */
enum class InkterreverteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
