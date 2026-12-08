package io.legado.app.core.host.scribbleundo

/**
 * 笔画撤销栈模型（纯 JVM 纯数据：整数笔画 id 与触点计数，不持有任何 UI / 平台类型；
 * 本包独立声明笔画记录、判定标记与事件，不引用其他 host 包）。
 *
 * 栈内只存整数与计数，不存笔迹坐标本体；撤销 / 重做只迁移记录归属。
 */

/**
 * 一条笔画记录。
 *
 * @property id 笔画唯一标识；负值视为非法输入。
 * @property pointCount 该笔画采集到的触点数；负值视为非法输入。
 */
data class StrokeRecord(
    val id: Int,
    val pointCount: Int,
)

/** 撤销判定标记：OK 正常；EMPTY 栈空；NO_UNDO 无可撤销；NO_REDO 无可重做；INVALID 非法。 */
enum class UndoMark {

    OK,
    EMPTY,
    NO_UNDO,
    NO_REDO,
    INVALID,
}

/**
 * 宿主显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么用 sealed 而非裸布尔：上层按状态分流，四态穷尽可查，
 * 不允许用 null 兜底掩盖未覆盖的分支。
 */
sealed interface UndoStage {

    /** 当前栈非空且重做栈为空，历史干净。 */
    data object Ready : UndoStage

    /** 重做栈非空：存在被撤销后可回退的历史分支。 */
    data object Degraded : UndoStage

    /** 当前栈为空，没有可展示的笔画。 */
    data object Empty : UndoStage

    /** 输入被判定非法，报告归零位。 */
    data object Failed : UndoStage
}

/**
 * 一次撤销栈现场的只读报告：当前笔画数、可撤销 / 可重做标志、最近被撤销笔画 id。
 *
 * @property currentCount 当前栈内笔画数。
 * @property undoable 当前是否存在可撤销笔画。
 * @property redoable 当前是否存在可重做笔画。
 * @property lastUndoneId 最近一次被撤销的笔画 id；从未撤销为 -1。
 * @property totalPushed 累计入栈笔画数（含已被撤销者）。
 */
data class UndoReport(
    val currentCount: Int,
    val undoable: Boolean,
    val redoable: Boolean,
    val lastUndoneId: Int,
    val totalPushed: Int,
)

/**
 * 一次撤销操作回执：报告 + 标记 + 可读原因；非法时报告归零位，原因非空。
 *
 * @property report 计算出的栈快照。
 * @property mark 判定标记。
 * @property reason 拦截原因；正常通过为空串。
 */
data class UndoOutcome(
    val report: UndoReport,
    val mark: UndoMark,
    val reason: String,
)

/**
 * 撤销栈状态机输入事件封闭集合。
 *
 * 视觉层只把「入栈 / 撤销 / 重做 / 复位」翻译成这些事件；
 * 栈迁移与标志口径全部收口在 [ScribbleundoHost]，外部不得就地改栈序。
 */
sealed interface UndoEvent {

    /** 新写一笔：入当前栈，并清空重做栈（标准撤销语义：新动作作废历史分支）。 */
    data class Push(
        val id: Int,
        val pointCount: Int,
    ) : UndoEvent

    /** 撤销一笔：当前栈顶移入重做栈。 */
    data object Undo : UndoEvent

    /** 重做一笔：重做栈顶移回当前栈。 */
    data object Redo : UndoEvent

    /** 复位：两栈清空，累计统计不清零。 */
    data object Reset : UndoEvent
}
