package io.legado.app.core.host.shelfdentil

/**
 * 书架齿饰纯数据模型（为什么这样做：把齿数与齿间国际距折算成节奏匀称度与是否崩齿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 齿饰规格（不可变，外部只读）。
 *
 * @property dentilCount 齿数，钳到 [4, 64]（判据①）。
 * @property gapMm 齿间国际距（mm），钳到 [2, 30]（判据②）。
 */
data class DentilSpec(
    val dentilCount: Int,
    val gapMm: Float,
)

/**
 * 齿饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前齿饰规格；未设齿数时齿数恒 0、间距 0（判据⑥ Empty 口径）。
 * @property rhythm 节奏匀称度归一值，钳到 [0, 1]（判据③）。
 * @property chipped 匀称度严格小于 0.25 时判为崩齿（判据④）。
 */
data class DentilState(
    val spec: DentilSpec,
    val rhythm: Float,
    val chipped: Boolean,
)

/** 事件封闭集合：书架齿饰发动作，齿饰规则收口在 [ShelfdentilHost]。 */
sealed interface ShelfdentilEvent {

    /** 设齿数；越界钳到 [4, 64]，连续同齿数同间距幂等（判据①⑤）。 */
    data class SetDentils(val n: Int) : ShelfdentilEvent

    /** 设齿间间距；越界钳到 [2, 30]，连续同间距同齿数幂等（判据②⑤）。 */
    data class SetGap(val g: Float) : ShelfdentilEvent

    /** 复位到未设齿数态；累计统计不清零。 */
    data object Reset : ShelfdentilEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 崩齿 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfdentilMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 齿数或间距越界被钳回。 */
    CLAMPED,

    /** 匀称度低于崩齿闸门，齿饰判崩齿。 */
    CHIPPED,

    /** 连续同齿数同间距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chipped）/ Empty（未设齿数）/ Failed。 */
enum class ShelfdentilStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
