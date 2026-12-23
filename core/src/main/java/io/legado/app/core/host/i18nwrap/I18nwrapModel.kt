package io.legado.app.core.host.i18nwrap

/** 单条断行输入：原文与最大行宽（按字符宽计，中文 2、西文 1）；非正数在 Host 侧判 Failed。 */
data class WrapRequest(val text: String, val maxWidth: Int)

/** 单行结论：序号、成文串、本行实际宽度。 */
data class WrapLine(val index: Int, val text: String, val width: Int)

/** 断行只读快照；lines 为空即 Empty 态。 */
data class WrapState(
    val lines: List<WrapLine>,
    val maxWidth: Int,
    val nowMs: Long,
)

/** 事件封闭集合：批量断行 / 复位，包装规则收口在 I18nwrapHost。 */
sealed interface I18nwrapEvent {
    /** 按最大宽度对中西混排断行。 */
    data class Wrap(val request: WrapRequest, val nowMs: Long) : I18nwrapEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : I18nwrapEvent
}

/** 处置标记：PLAIN 未越宽；OVERFLOW 有单词超宽被迫独占一行；FAILED 脏数据挡回。 */
enum class WrapMark { PLAIN, OVERFLOW, FAILED }

/** 宿主显式四态：Ready / Degraded（超宽词溢出）/ Empty（空原文）/ Failed（非法宽度）。 */
enum class WrapStage { Ready, Degraded, Empty, Failed }
