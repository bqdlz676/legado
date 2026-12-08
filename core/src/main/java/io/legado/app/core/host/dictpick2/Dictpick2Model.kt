package io.legado.app.core.host.dictpick2

/**
 * 长按取词区间层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的区间、结果与事件，不引用其他 host 包）。
 *
 * 为什么独立：取词只做字符遍历与区间计算，词面来源、卡片展示都在别的包，
 * 这里不反向依赖，便于单测逐条对照。
 */

/**
 * 词在源文本中的半开区间 `[start, end)`；区间口径恒为源文本下标。
 *
 * @property start 起始下标，含。
 * @property end 结束下标，不含。
 */
data class Pick2Span(
    val start: Int,
    val end: Int,
)

/**
 * 一次长按定位的只读结果：上屏词面、源区间、成词标记与判定标记。
 *
 * @property word 取到的词面；无有效词时为空串。
 * @property span 源文本原区间，非法输入时为 `(0, 0)`。
 * @property isWord 长度达到成词下限且词面完整。
 * @property length 成品词字数。
 * @property mark 判定标记。
 */
data class Pick2Result(
    val word: String,
    val span: Pick2Span,
    val isWord: Boolean,
    val length: Int,
    val mark: Pick2Mark,
)

/** 判定标记：OK 自然取成；CAPPED 连续汉字超出上限被截断；EMPTY 落点非汉字；INVALID 区间非法。 */
enum class Pick2Mark {

    OK,
    CAPPED,
    EMPTY,
    INVALID,
}

/**
 * 取词状态机输入事件封闭集合。
 *
 * 视觉层只把「正文 + 长按偏移」翻译成事件；前后扩词与成词规则全部收口在
 * [Dictpick2Host]，外部不得就地改成品词。
 */
sealed interface Pick2Event {

    /** 在正文 [text] 的偏移 [offset] 处长按定位取词。 */
    data class Locate(
        val text: String,
        val offset: Int,
    ) : Pick2Event

    /** 复位：回到无结果初始态；累计统计不清零。 */
    data object Reset : Pick2Event
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Pick2Stage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
