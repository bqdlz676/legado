package io.legado.app.core.host.excerpttag

/**
 * 标签建议模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的标签建议结果与事件，不引用其他 host 包）。
 */

/**
 * 一个建议标签及其置信分（0–100 的整数口径）。
 *
 * @property tag 标签名；通用兜底标签见 [GENERIC_TAGS]。
 * @property score 命中置信分；命中关键词越多分数越高，封顶 95。
 */
data class TagItem(
    val tag: String,
    val score: Int,
)

/**
 * 一次标签建议的只读结果：标签列表、命中关键词数、回执时刻。
 *
 * @property tags 按置信分由高到低排列的建议标签（至多三个）。
 * @property matched 命中的关键词条目数；零命中时退回通用标签。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class TagState(
    val tags: List<TagItem>,
    val matched: Int,
    val nowMs: Long,
)

/**
 * 标签建议状态机输入事件封闭集合。
 *
 * 视觉层只把摘录文本翻译成这些事件；词典与打分口径收口在 [ExcerpttagHost]。
 */
sealed interface TagEvent {

    /** 上报一段摘录文本，给出标签建议。 */
    data class Report(
        val text: String,
        val nowMs: Long,
    ) : TagEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : TagEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TagStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
