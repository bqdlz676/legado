package io.legado.app.core.host.rubblank

/** 空态类别：None 非空态；PaperZero 纸幅为零；PadZero 拓包为零；ForceIllegal 压印力非法。 */
enum class BlankKind { None, PaperZero, PadZero, ForceIllegal }

/** 一轮空态结论；messageKey 供文案表回查，suggestion 为给排版层的兜底建议。 */
data class RubBlankState(
    val kind: BlankKind,
    val messageKey: String,
    val suggestion: String,
    val nowMs: Long,
)

/** 事件封闭集合：评估三种空态 / 复位。 */
sealed interface RubblankEvent {
    /** paperWidth 纸幅宽；padDiameter 拓包直径；pressure 压印力（合法域 0–1000）。 */
    data class Assess(
        val paperWidth: Int,
        val padDiameter: Int,
        val pressure: Int,
        val nowMs: Long,
    ) : RubblankEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubblankEvent
}

/** 处置标记：OK 就绪；PAPER_ZERO 纸幅为空；PAD_ZERO 拓包为空；FORCE_ILLEGAL 力非法；REJECTED/FAILED 脏数据。 */
enum class BlankMark { OK, PAPER_ZERO, PAD_ZERO, FORCE_ILLEGAL, REJECTED, FAILED }

/** 宿主显式四态：Ready 就绪 / Degraded 预留 / Empty 命中空态 / Failed 力非法或脏数据。 */
enum class RubblankStage { Ready, Degraded, Empty, Failed }
