package io.legado.app.core.host.tourblank

/** 空态类别：无引导 / 已完成 / 目标未挂载。 */
enum class TourblankKind {

    None,
    Completed,
    Unmounted,
}

/**
 * 引导空态只读快照。
 *
 * @param kind 空态类别；尚未评估为 null
 * @param copyKey 文案键（呈现层按键取本地化文案）
 * @param suggestion 建议动作短语
 * @param targetId 未挂载目标标识；其余类别为 null
 * @param evaluated 是否已完成一次有效评估
 */
data class TourblankState(
    val kind: TourblankKind?,
    val copyKey: String,
    val suggestion: String,
    val targetId: String?,
    val evaluated: Boolean,
)

/**
 * 空态裁决状态机输入事件封闭集合。
 *
 * 视觉层只把空态判断翻译成这些事件；文案键与建议口径全部收口在
 * [TourblankHost]，外部不得就地改快照。
 */
sealed interface TourblankEvent {

    /** 评估一次空态；未挂载类别必须带非空目标标识。 */
    data class Evaluate(
        val kind: TourblankKind,
        val targetId: String?,
    ) : TourblankEvent

    /** 复位：回到尚未评估的初始态；累计统计不清零。 */
    data object Reset : TourblankEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class TourblankMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TourblankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
