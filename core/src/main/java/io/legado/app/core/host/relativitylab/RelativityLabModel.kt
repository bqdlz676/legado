package io.legado.app.core.host.relativitylab

/**
 * 实验步骤依赖拓扑状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的事件、标记与状态枚举，不引用包 A（sandboxturn）/ 包 C（terraincontour）。
 *
 * 主线：步骤按依赖前置串联，Host 负责前置校验、成环识别与当前可执行步骤推算。
 */

/**
 * 实验步骤。
 *
 * @property id 步骤唯一标识，Run / Skip 按此对位。
 * @property label 展示名，不参与判定。
 * @property requiredPrev 前置步骤 id；null 表示无前置，可直接执行。
 */
data class LabStep(
    val id: String,
    val label: String,
    val requiredPrev: String?,
)

/**
 * 实验台状态快照（不可变）。
 *
 * @property steps 已加载的步骤表（原始顺序）。
 * @property done 已完成步骤 id 集合。
 * @property current 最近一个可执行且未完成的步骤 id；无可执行步骤时为 null。
 */
data class LabState(
    val steps: List<LabStep>,
    val done: Set<String>,
    val current: String?,
)

/** 事件封闭集合：动作只经此进入 Host。 */
sealed interface RelativityLabEvent {
    /** 装载步骤表；空表进入 Empty 态。 */
    data class Load(val steps: List<LabStep>) : RelativityLabEvent

    /** 执行步骤：前置未完成时拒绝并计 blocked。 */
    data class Run(val id: String) : RelativityLabEvent

    /** 跳过步骤：允许跳过，但其后继步骤视为前置未满足，不可 Run。 */
    data class Skip(val id: String) : RelativityLabEvent

    /** 重置为空基线。 */
    data object Reset : RelativityLabEvent
}

/** 事件处置标记。 */
enum class LabMark {
    /** 常规落账。 */
    PLAIN,

    /** 前置未满足 / 步骤已被跳过，拒绝执行。 */
    BLOCKED,

    /** 依赖链成环，整包降级。 */
    CYCLE,

    /** 步骤被跳过。 */
    SKIPPED,

    /** 步骤 id 不存在，拒绝。 */
    INVALID,
}

/** 宿主显式状态：Ready / Degraded（成环或存在阻塞）/ Empty（未加载）/ Failed（不可解释的坏状态）。 */
enum class LabStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 单列终态：与三态并行，不占 [LabStage]；全部完成或跳过时置 [Done]。 */
enum class LabTerminal {
    /** 所有步骤均已完成或跳过。 */
    Done,
}
