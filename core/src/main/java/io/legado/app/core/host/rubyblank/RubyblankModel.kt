package io.legado.app.core.host.rubyblank

/** 空态类别：None 非空态；RubyEmpty 注音为空；TextEmpty 正文为空；LineShort 行高不足。 */
enum class BlankKind { None, RubyEmpty, TextEmpty, LineShort }

/** 一轮空态结论；messageKey 供文案表回查，suggestion 为给排版层的兜底建议。 */
data class RubyBlankState(
    val kind: BlankKind,
    val messageKey: String,
    val suggestion: String,
    val nowMs: Long,
)

/** 事件封闭集合：评估三种空态 / 复位。 */
sealed interface RubyblankEvent {
    /** textEmpty 正文为空；rubyEmpty 注音为空；lineHeight 当前行高；minLineHeight 可读行高下限。 */
    data class Assess(
        val textEmpty: Boolean,
        val rubyEmpty: Boolean,
        val lineHeight: Int,
        val minLineHeight: Int,
        val nowMs: Long,
    ) : RubyblankEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubyblankEvent
}

/** 处置标记：OK 非空态；RUBY_EMPTY / TEXT_EMPTY / LINE_SHORT 三类空态；REJECTED/FAILED 脏数据。 */
enum class RubyBlankMark { OK, RUBY_EMPTY, TEXT_EMPTY, LINE_SHORT, REJECTED, FAILED }

/** 宿主显式四态：Ready（无空态）/ Degraded 预留 / Empty（命中空态）/ Failed（非法尺寸）。 */
enum class RubyblankStage { Ready, Degraded, Empty, Failed }
