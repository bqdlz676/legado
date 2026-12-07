package io.legado.app.core.host.dictcard

/**
 * 词典卡片高度估算层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的布局结果与事件，不引用其他 host 包）。
 *
 * 为什么独立：卡片只按释义条数做整数行高估算，取词、合并、空态都在别的包。
 */

/**
 * 一次卡片布局的只读结果：词条、释义条数、估算行数与高度、折叠可见条数、展开标记。
 *
 * @property term 上屏词条。
 * @property senseCount 释义总条数。
 * @property totalRows 释义占用行数（每行 [SENSES_PER_ROW] 条）。
 * @property height 估算卡片高度，单位为整数高度档。
 * @property visibleSenses 折叠态可见释义条数。
 * @property needsExpand 释义条数超出折叠容量，需要展开入口。
 * @property mark 判定标记。
 */
data class CardLayout(
    val term: String,
    val senseCount: Int,
    val totalRows: Int,
    val height: Int,
    val visibleSenses: Int,
    val needsExpand: Boolean,
    val mark: CardMark,
)

/** 判定标记：OK 正常；LONG_TERM 词条超长降级；EMPTY 无释义；INVALID 输入非法。 */
enum class CardMark {

    OK,
    LONG_TERM,
    EMPTY,
    INVALID,
}

/**
 * 卡片估算状态机输入事件封闭集合。
 *
 * 视觉层把「词条 + 释义条数 + 调用时刻」翻译成事件；行高与展开规则全部收口在
 * [DictcardHost]，外部不得就地改估算结果。
 */
sealed interface CardEvent {

    /** 估算词条 [term]、释义 [senseCount] 条的卡片布局；[nowMs] 为调用时刻入参，宿主不读系统时钟。 */
    data class Measure(
        val term: String,
        val senseCount: Int,
        val nowMs: Long,
    ) : CardEvent

    /** 复位：回到无结果初始态；累计统计不清零。 */
    data object Reset : CardEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class CardStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
