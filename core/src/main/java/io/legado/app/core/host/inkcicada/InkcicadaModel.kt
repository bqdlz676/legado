package io.legado.app.core.host.inkcicada

/**
 * 墨蝉纯数据模型（为什么这样做：把笔压与墨湿收口成不可变快照，薄翼通透度折算与糊翼
 * 判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 墨蝉规格（不可变，外部只读）。
 *
 * @property brushPressure 笔压，钳到 [0,1]，越界计 clamped（判据①）。
 * @property inkWet 墨湿，钳到 [0,1]，越界计 clamped（判据②）。
 */
data class CicadaSpec(
    val brushPressure: Float,
    val inkWet: Float,
)

/**
 * 墨蝉状态快照（不可变，外部只读）。
 *
 * @property spec 当前笔压与墨湿；未设笔压时为 Empty（判据⑥）。
 * @property wingClarity 薄翼通透度 = min(1, 1 - 墨湿 × 0.6 - 笔压 × 0.25)，钳到 [0,1]（判据③）。
 * @property smeared 是否糊翼；wingClarity < 0.35 时为 true（判据④）。
 */
data class CicadaState(
    val spec: CicadaSpec,
    val wingClarity: Float,
    val smeared: Boolean,
)

/** 事件封闭集合：设笔压 / 设墨湿 / 复位；钳制、糊翼与幂等规则收口在 [InkcicadaHost]。 */
sealed interface InkcicadaEvent {

    /** 设笔压；越界钳到 [0,1]，计 clamped（判据①）。 */
    data class SetPressure(val v: Float) : InkcicadaEvent

    /** 设墨湿；越界钳到 [0,1]，计 clamped（判据②）。 */
    data class SetWet(val v: Float) : InkcicadaEvent

    /** 复位到未设笔压态；累计统计不清零。 */
    data object Reset : InkcicadaEvent
}

/** 本包内收口标记：常规接受 / 笔压或墨湿钳制 / 糊翼触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkcicadaMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 笔压或墨湿越界被钳回。 */
    CLAMPED,

    /** 触发糊翼判定（wingClarity < 0.35）。 */
    SMEARED,

    /** 连续相同 (brushPressure, inkWet)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / smeared）/ Empty（未设笔压）/ Failed。 */
enum class InkcicadaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
