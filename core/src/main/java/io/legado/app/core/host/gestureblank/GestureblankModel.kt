package io.legado.app.core.host.gestureblank

/**
 * 手势空态判定模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 * 本包独立声明空态类别、文案键、建议项与事件封闭集合，不引用其他 host 包。
 *
 * 覆盖三种空态：坐标缺失、画布尺寸为 0、阈值非法；
 * 每种空态给出稳定文案键与可读建议，视觉层按键取文案；不抛异常、不用 null 兜底。
 */

/** 空态类别；NONE 表示上下文齐备、走正常路径。 */
enum class Blank2Kind {
    COORD_MISSING,
    CANVAS_ZERO,
    THRESHOLD_ILLEGAL,
    NONE,
}

/**
 * 一次空态判定的不可变快照（外部只读）。
 *
 * @property kind 空态类别。
 * @property copyKey 文案资源键，视觉层按键取文案；正常路径为空串。
 * @property suggestion 空态下给出的操作建议；正常路径为空串。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class Blank2State(
    val kind: Blank2Kind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 事件处置标记：OK 正常；MISSING_COORD 坐标缺失；ZERO_CANVAS 画布为零；BAD_THRESHOLD 阈值非法。 */
enum class Blank2Mark {
    OK,
    MISSING_COORD,
    ZERO_CANVAS,
    BAD_THRESHOLD,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Blank2Stage {
    Ready,

    /** 预留，尚未接线：当前判定只落 Empty / Failed / Ready，未置 Degraded。 */
    Degraded,
    Empty,
    Failed,
}

/**
 * 状态机输入事件封闭集合。视觉层只把上下文齐备性翻译成这些事件；
 * 文案键与建议规则全部收口在 [GestureblankHost]，外部不得就地改建议项。
 */
sealed interface Blank2Event {

    /** 一次上下文核查：起止坐标是否齐备、画布宽高、当前阈值。 */
    data class Inspect(
        val hasStart: Boolean,
        val hasEnd: Boolean,
        val canvasW: Int,
        val canvasH: Int,
        val threshold: Int,
    ) : Blank2Event

    /** 复位：回到无样本初始态；累计统计不清零。 */
    data object Reset : Blank2Event
}
