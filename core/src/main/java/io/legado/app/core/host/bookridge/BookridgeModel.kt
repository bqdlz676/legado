package io.legado.app.core.host.bookridge

/**
 * 书脊棱纯数据模型（为什么这样做：把精装书脊的纵向棱深与高光宽度收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 书脊棱规格（不可变，外部只读）。
 *
 * @property thicknessMm 书厚（毫米），钳到 [8, 80]，越界计 clamped（判据①）。
 * @property volumeNo 卷册序号；< 1 回落 1，计 invalid（判据②）。
 */
data class BookridgeSpec(
    val thicknessMm: Float,
    val volumeNo: Int,
)

/**
 * 书脊棱状态快照（不可变，外部只读）。
 *
 * @property spec 当前书厚与卷册序号；未设厚度时为 Empty（判据⑥）。
 * @property ridgeDepth 棱深 = 2 + min(4, thicknessMm/20)，钳到 [2, 6]（判据③）。
 * @property highlightDp 高光宽度 = 1.5 + volumeNo × 0.2，钳到 [1.5, 6]（判据④）。
 */
data class BookridgeState(
    val spec: BookridgeSpec,
    val ridgeDepth: Float,
    val highlightDp: Float,
)

/** 事件封闭集合：设厚度 / 设卷册 / 复位；钳制、回落与幂等规则收口在 [BookridgeHost]。 */
sealed interface BookridgeEvent {

    /** 设书厚（毫米）；越界钳到 [8, 80]，计 clamped（判据①）。 */
    data class SetThickness(val v: Float) : BookridgeEvent

    /** 设卷册序号；< 1 回落 1，计 invalid（判据②）。 */
    data class SetVolume(val n: Int) : BookridgeEvent

    /** 复位到未设厚度态；累计统计不清零。 */
    data object Reset : BookridgeEvent
}

/** 本包内收口标记：常规接受 / 厚度钳制 / 卷册非法回落 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class BookridgeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 厚度越界钳到 [8, 80]。 */
    CLAMPED,

    /** 卷册序号 < 1，回落为 1。 */
    INVALID,

    /** 连续相同 (thickness, volumeNo)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid）/ Empty（未设厚度）/ Failed。 */
enum class BookridgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
