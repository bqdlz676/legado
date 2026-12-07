package io.legado.app.core.host.goalnote

/**
 * 单周阅读数据：册数、页数、分钟数。
 *
 * @param books 本周读完册数
 * @param pages 本周阅读页数
 * @param minutes 本周阅读分钟数
 */
data class WeekData(
    val books: Int,
    val pages: Int,
    val minutes: Int,
)

/**
 * 周环比差值要素：三项增减量 + 册数增长率。
 *
 * 为什么只出数值：复盘文案由展示层按这些要素拼装，本层不拼字符串，
 * 换语种、换口吻都不必回到算法层改规则。
 *
 * @param deltaBooks 册数环比增减量
 * @param deltaPages 页数环比增减量
 * @param deltaMinutes 分钟数环比增减量
 * @param bookRate 册数增长率；上周册数为 0 时记 0.0，避免除零
 */
data class NoteDeltas(
    val deltaBooks: Int,
    val deltaPages: Int,
    val deltaMinutes: Int,
    val bookRate: Double,
)

/** 周环比走向：上升 / 下降 / 持平。 */
enum class NoteTrend {

    UP,
    DOWN,
    FLAT,
}

/** 增长贡献最大的指标；三项均未增长时记 NONE。 */
enum class NoteMetric {

    BOOKS,
    PAGES,
    MINUTES,
    NONE,
}

/**
 * 复盘要素只读快照：本周与上周数据、环比差值、走向、主增长指标。
 *
 * @param thisWeek 本周数据；未提交为 null
 * @param lastWeek 上周数据；未提交为 null
 * @param deltas 环比差值要素；未提交为 null
 * @param trend 按页数判定的周环比走向
 * @param leading 三项中增长贡献最大的指标
 * @param hasData 是否已有一轮提交数据
 */
data class NoteState(
    val thisWeek: WeekData?,
    val lastWeek: WeekData?,
    val deltas: NoteDeltas?,
    val trend: NoteTrend,
    val leading: NoteMetric,
    val hasData: Boolean,
)

/**
 * 复盘要素状态机输入事件封闭集合。
 *
 * 视觉层只把两周数据翻译成这些事件；环比口径全部收口在
 * [GoalnoteHost]，外部不得就地改快照。
 */
sealed interface GoalnoteEvent {

    /** 提交本周与上周数据，算出一轮复盘要素。 */
    data class Submit(
        val thisWeek: WeekData,
        val lastWeek: WeekData,
    ) : GoalnoteEvent

    /** 复位：清空已提交数据；累计统计不清零。 */
    data object Reset : GoalnoteEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class GoalnoteMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GoalnoteStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
