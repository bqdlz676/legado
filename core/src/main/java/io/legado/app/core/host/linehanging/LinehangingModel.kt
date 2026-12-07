package io.legado.app.core.host.linehanging

/** 字符在避头尾规则中的角色：开括号（行尾禁则）/ 闭标点（行首禁则）/ 普通字符 / 空白。 */
enum class CharKind { OTHER, OPEN, CLOSE, BLANK }

/** 行首或行尾标点的处置动作：保持原位 / 悬挂 / 连排挤压 / 非法挡回。 */
enum class HangingAction { Keep, Hang, Squeeze, Invalid }

/**
 * 单条断行切点判定。
 * originalCut 为提案切点（字符下标之间），adjustedCut 为按避头尾规则调整后的切点；
 * 缺位字符以 Char(0) 占位，不使用 null 兜底。
 */
data class HangingDecision(
    val originalCut: Int,
    val adjustedCut: Int,
    val headChar: Char,
    val tailChar: Char,
    val headAction: HangingAction,
    val tailAction: HangingAction,
    val bothConflict: Boolean,
)

/** 历史判定快照；entries 按分析先后追加，最新一条在末位。 */
data class HangingState(
    val entries: List<HangingDecision>,
    val nowMs: Long,
)

/** 事件封闭集合：分析一行切点 / 复位，输入收口在 LinehangingHost。 */
sealed interface LinehangingEvent {
    /** 评估文本 text 在切点 cutIndex 处是否需要悬挂或挤压。 */
    data class Analyze(val text: String, val cutIndex: Int, val nowMs: Long) : LinehangingEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : LinehangingEvent
}

/** 处置标记：PLAIN 无避让；HANG 有悬挂；SQUEEZE 连排挤压；CONFLICT 首尾同时避让；FAILED 脏数据；REJECTED 已 Failed 态被守卫挡回。 */
enum class LinehangingMark { PLAIN, HANG, SQUEEZE, CONFLICT, FAILED, REJECTED }

/** 宿主显式四态：Ready / Degraded（首尾避让冲突）/ Empty（空文本）/ Failed（切点越界）。 */
enum class LinehangingStage { Ready, Degraded, Empty, Failed }
