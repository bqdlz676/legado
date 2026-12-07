package io.legado.app.core.host.excerptcard2

/**
 * 书摘卡片装配模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的卡片块、装配结果与事件，不引用其他 host 包）。
 */

/**
 * 卡片上的一个文本块。
 *
 * @property kind 块类型：body 正文 / book 书名 / chapter 章节 / page 页码。
 * @property text 块内只读文本；落款段落缺省时不出块。
 */
data class CardBlock(
    val kind: String,
    val text: String,
)

/**
 * 一次卡片装配的只读结果：块列表、展示正文字数、是否被截断、回执时刻。
 *
 * @property blocks 按正文 → 书名 → 章节 → 页码顺序排列的卡片块。
 * @property bodyText 截断后实际展示的正文。
 * @property bodyChars 展示正文的字符数（整数口径，取字符串长度）。
 * @property truncated 原正文是否超出字数上限而被截断。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class Excerptcard2State(
    val blocks: List<CardBlock>,
    val bodyText: String,
    val bodyChars: Int,
    val truncated: Boolean,
    val nowMs: Long,
)

/**
 * 卡片装配状态机输入事件封闭集合。
 *
 * 视觉层只把「正文 + 三段落款 + 字数上限」翻译成这些事件；块顺序与截断
 * 口径全部收口在 [Excerptcard2Host]，渲染层不得自行拼卡片块。
 */
sealed interface CardEvent {

    /** 用书摘正文与书名、章节、页码落款装配一张卡片。 */
    data class Report(
        val body: String,
        val book: String,
        val chapter: String,
        val page: String,
        val maxChars: Int,
        val nowMs: Long,
    ) : CardEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : CardEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class CardStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
