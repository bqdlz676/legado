package io.legado.app.core.host.clipfmt

/**
 * 摘录引用格式模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 */

/**
 * 一次引用拼装的原始输入：书名、作者、章节名、正文、页码与回执时刻。
 *
 * @property title 书名；空白时由宿主以占位名兜底。
 * @property author 作者；空白时由宿主以「佚名」兜底。
 * @property chapter 章节名；空白时由宿主以「未分章」兜底。
 * @property body 被摘录的正文片段。
 * @property page 页码；0 表示无页码，负数视为非法输入。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class FormatInput(
    val title: String,
    val author: String,
    val chapter: String,
    val body: String,
    val page: Int,
    val nowMs: Long,
)

/**
 * 四套引用格式的只读成品：纯文本、Markdown 引用块、带页码括注、极简一行。
 *
 * @property plain 纯文本引用：书名作者章节与正文分两行。
 * @property markdown Markdown 引用块：正文逐行加 `> `，落款另起一行。
 * @property paged 带页码括注：正文后接出处，页码大于 0 时附「第 N 页」。
 * @property minimal 极简一行：书名·作者：正文，正文内换行压成空格。
 * @property charCount 纯文本成品的字符长度，供统计与预览对齐使用。
 * @property missingMeta 缺失的元信息项数（书名 / 作者 / 章节各计一次）。
 * @property nowMs 回执时刻入参，原样留痕。
 */
data class FormatOut(
    val plain: String,
    val markdown: String,
    val paged: String,
    val minimal: String,
    val charCount: Int,
    val missingMeta: Int,
    val nowMs: Long,
)

/**
 * 引用格式状态机输入事件封闭集合。
 *
 * 视觉层只把原始摘录翻译成这些事件；拼装口径与占位兜底收口在
 * [ClipfmtHost]，渲染层不得自行改字符串。
 */
sealed interface FormatEvent {

    /** 上报一组待拼装的元信息与正文。 */
    data class Report(val input: FormatInput) : FormatEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : FormatEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class FormatStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
