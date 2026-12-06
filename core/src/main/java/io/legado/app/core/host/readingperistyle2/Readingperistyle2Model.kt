package io.legado.app.core.host.readingperistyle2

/**
 * 阅览室周柱廊纯数据模型（为什么这样做：把柱数与遮荫档折算成在廊人数与遮荫度的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 周柱廊规格（不可变，外部只读）。
 *
 * @property columnCount 廊柱数（容人档），钳到 [2, 64]（判据①）。
 * @property shadeLevel 遮荫档归一值，钳到 [0, 1]（判据②）。
 */
data class PeristyleSpec(
    val columnCount: Int,
    val shadeLevel: Float,
)

/**
 * 周柱廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property walkers 当前在廊人数；Enter +1 封顶柱数，Leave -1 落地 0（判据③）。
 * @property shade 当前遮荫度，为 shadeLevel 的回读镜像。
 */
data class PeristyleState(
    val spec: PeristyleSpec,
    val walkers: Int,
    val shade: Float,
)

/** 事件封闭集合：周柱廊发动作，进出 / 遮荫规则收口在 [Readingperistyle2Host]。 */
sealed interface Readingperistyle2Event {

    /** 入廊：在廊人数 +1，封顶柱数；达柱数即入 Crowded（判据③④）。 */
    data object Enter : Readingperistyle2Event

    /** 出廊：在廊人数 -1，落地 0；归零回落 Open（判据③）。 */
    data object Leave : Readingperistyle2Event

    /** 设遮荫档；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetShade(val s: Float) : Readingperistyle2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Readingperistyle2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 满廊达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class PeristyleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 遮荫档越界被钳回区间。 */
    CLAMPED,

    /** 在廊人数达柱数，判为满廊。 */
    CROWDED,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Open（廊空待入）/ Walking（有人未达满廊）/ Crowded（满廊）/ Closed（已复位）。 */
enum class PeristyleStage {
    Open,
    Walking,
    Crowded,
    Closed,
}
