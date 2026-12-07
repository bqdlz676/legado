package io.legado.app.core.host.regextest

/**
 * 规则试跑层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的区间与试跑结果，不引用其他 host 包）。
 */

/**
 * 一次命中在样本文本中的半开区间 `[start, end)`；区间口径恒为样本下标。
 *
 * @property start 起始下标，含。
 * @property end 结束下标，不含。
 */
data class TestSpan(
    val start: Int,
    val end: Int,
)

/**
 * 一次规则试跑的只读结果：规则串、样本、命中数、首命中区间、是否整段匹配。
 *
 * @property pattern 参与试跑的规则串原文。
 * @property sample 被试跑的样本文本。
 * @property hitCount 非重叠命中总数；无命中为 0。
 * @property firstSpan 首个命中区间；无命中或非法时为 `(0, 0)`。
 * @property wholeMatch 规则是否吃掉整段样本（整段匹配）。
 * @property mark 试跑判定标记。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class TestResult(
    val pattern: String,
    val sample: String,
    val hitCount: Int,
    val firstSpan: TestSpan,
    val wholeMatch: Boolean,
    val mark: TestMark,
    val nowMs: Long,
)

/** 试跑判定标记：OK 普通命中；WHOLE 整段匹配；NO_HIT 规则可编译但零命中；EMPTY 规则或样本为空；FAILED 规则语法错误。 */
enum class TestMark {

    OK,
    WHOLE,
    NO_HIT,
    EMPTY,
    FAILED,
}

/**
 * 规则试跑状态机输入事件封闭集合。
 *
 * 视觉层只把「规则串 + 样本」翻译成这些事件；命中统计与区间口径全部收口在
 * [RegextestHost]，外部不得就地改命中数。
 */
sealed interface TestEvent {

    /** 把规则串 [pattern] 跑到样本 [sample] 上。 */
    data class Run(
        val pattern: String,
        val sample: String,
        val nowMs: Long,
    ) : TestEvent

    /** 复位：回到无结果初始态；累计统计不清零。 */
    data object Reset : TestEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TestStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
