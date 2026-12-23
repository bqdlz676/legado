package io.legado.app.core.host.searchinput

/**
 * 搜索输入与防抖状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的状态、事件、标记与三态枚举，不引用另外两个搜索包。
 */

/**
 * 当前输入快照（不可变，外部只读）。
 *
 * @property raw 原始串，保留首尾空白与组合态原文，不做修剪。
 * @property trimmed 去首尾空白后的串，提交判定只认它。
 * @property composing 是否处于输入法组合态（拼音未上屏）；组合态内不得触发提交判定。
 * @property lastSubmitted 最近一次成功提交的词；从未成功提交为 null。
 */
data class QueryState(
    val raw: String,
    val trimmed: String,
    val composing: Boolean,
    val lastSubmitted: String?,
)

/** 输入链封闭事件集合：视觉侧发动作，收口规则落在 [SearchInputHost]。 */
sealed interface InputEvent {

    /** 输入过程中的文本变化；[composing] 为 true 表示拼音尚未上屏。 */
    data class Type(val text: String?, val composing: Boolean) : InputEvent

    /** 输入法组合上屏确认：把已定型文本落定，结束组合态。 */
    data class Commit(val raw: String) : InputEvent

    /** 触发一次提交（搜索动作）。 */
    data object Submit : InputEvent

    /** 清空输入框；历史词保留。 */
    data object Clear : InputEvent

    /** 用历史词清单回填；条目损坏会被跳过，超上限截断。 */
    data class RestoreHistory(val list: List<String?>) : InputEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规更新；
 * [SUBMITTED] 提交被接受；
 * [REJECTED] 提交被拒（空串或组合态拦截）；
 * [CLAMPED] 文本为空来源或超长被钳到上限；
 * [SKIPPED] 历史条目损坏被跳过。
 */
enum class InputMark {
    PLAIN,
    SUBMITTED,
    REJECTED,
    CLAMPED,
    SKIPPED,
}

/** 宿主三态：[Ready] 就绪；[Degraded] 历史词损坏已跳过；[Empty] 无历史且无输入。 */
enum class InputStage {
    Ready,
    Degraded,
    Empty,
}
