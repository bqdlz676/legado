package io.legado.app.core.host.shelfdentil2

/**
 * 檐齿纯数据模型（为什么这样做：把齿深与齿间距折算成节奏匀称度与已落齿数的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 檐齿规格（不可变，外部只读）。
 *
 * @property toothDepth 齿深归一值，钳到 [0, 1]（判据①）。
 * @property spacing 齿间距（齿位档），钳到 [1, 10]（判据②）。
 */
data class DentilSpec(
    val toothDepth: Float,
    val spacing: Int,
)

/**
 * 檐齿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property rhythm 节奏匀称度，按判据③折算并钳到 [0, 1]。
 * @property teeth 当前已落齿数；Carve 一次 +1，超过 spacing 即入 Rhythmical（判据④）。
 */
data class DentilState(
    val spec: DentilSpec,
    val rhythm: Float,
    val teeth: Int,
)

/** 事件封闭集合：檐齿发动作，齿深 / 齿距 / 凿齿规则收口在 [Shelfdentil2Host]。 */
sealed interface Shelfdentil2Event {

    /** 设齿深；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetDepth(val d: Float) : Shelfdentil2Event

    /** 设齿间距；越界钳到 [1, 10]，连续同参幂等（判据②⑤）。 */
    data class SetSpacing(val s: Int) : Shelfdentil2Event

    /** 凿齿：teeth += 1，teeth > spacing 即入 Rhythmical（判据④）。 */
    data object Carve : Shelfdentil2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Shelfdentil2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 节奏达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class DentilMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 齿深或齿距越界被钳回区间。 */
    CLAMPED,

    /** 凿齿后 teeth > spacing，判为节奏匀称。 */
    RHYTHMICAL,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Blank（初始未凿）/ Marked（已调参未达节奏）/ Rhythmical（节奏达成）/ Reset（已复位）。 */
enum class DentilStage {
    Blank,
    Marked,
    Rhythmical,
    Reset,
}
