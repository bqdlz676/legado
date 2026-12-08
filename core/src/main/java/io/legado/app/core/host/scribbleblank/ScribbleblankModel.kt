package io.legado.app.core.host.scribbleblank

/**
 * 涂鸦画布空态模型（纯 JVM 纯数据：整数计数与画布尺寸，不持有任何 UI / 平台类型；
 * 本包独立声明空态种类、文案键与建议，不引用其他 host 包）。
 *
 * 三种空态：无笔画、点列表为空、画布尺寸为零；另有 NONE 表示现场非空。
 */

/** 空态种类：NONE 无空态；NO_STROKE 无笔画；EMPTY_POINTS 有笔画但触点为空；ZERO_CANVAS 画布为零。 */
enum class BlankKind {

    NONE,
    NO_STROKE,
    EMPTY_POINTS,
    ZERO_CANVAS,
}

/** 空态判定标记：OK 非空；NO_STROKE；EMPTY_POINTS；ZERO_CANVAS；INVALID 输入非法。 */
enum class BlankMark {

    OK,
    NO_STROKE,
    EMPTY_POINTS,
    ZERO_CANVAS,
    INVALID,
}

/**
 * 宿主显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么用 sealed 而非裸布尔：上层按状态分流，四态穷尽可查，
 * 不允许用 null 兜底掩盖未覆盖的分支。
 */
sealed interface BlankStage {

    /** 现场非空且计数自洽。 */
    data object Ready : BlankStage

    /** 计数不自洽：无笔画却挂着触点，属异常现场。 */
    data object Degraded : BlankStage

    /** 命中三种空态之一。 */
    data object Empty : BlankStage

    /** 输入被判定非法，报告归零位。 */
    data object Failed : BlankStage
}

/**
 * 一次空态判定的只读报告：笔画数、触点数、画布宽高、种类、文案键与建议。
 *
 * @property strokeCount 当前笔画数。
 * @property pointCount 触点总数。
 * @property canvasW 画布宽度（整数像素）。
 * @property canvasH 画布高度（整数像素）。
 * @property kind 判定出的空态种类。
 * @property copyKey 上层取文案的键；NONE 时为空串。
 * @property suggestion 给用户的操作建议；NONE 时为空串。
 * @property nowMs 入参时间戳，不取系统钟。
 */
data class BlankReport(
    val strokeCount: Int,
    val pointCount: Int,
    val canvasW: Int,
    val canvasH: Int,
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val nowMs: Long,
)

/**
 * 一次空态判定回执：报告 + 标记 + 可读原因；非法时报告归零位，原因非空。
 *
 * @property report 计算出的空态快照。
 * @property mark 判定标记。
 * @property reason 拦截原因；正常通过为空串。
 */
data class BlankOutcome(
    val report: BlankReport,
    val mark: BlankMark,
    val reason: String,
)

/**
 * 空态状态机输入事件封闭集合。
 *
 * 视觉层只把「笔画数 + 触点数 + 画布宽高 + 时间戳」翻译成这些事件；
 * 空态归类与文案选取全部收口在 [ScribbleblankHost]，外部不得就地改建议文案。
 */
sealed interface BlankEvent {

    /** 喂入一次画布现场，请求判定空态；[nowMs] 为入参时间戳，不取系统钟。 */
    data class Inspect(
        val strokeCount: Int,
        val pointCount: Int,
        val canvasW: Int,
        val canvasH: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：回到无现场初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}
