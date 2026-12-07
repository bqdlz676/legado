package io.legado.app.ui.highlight

/**
 * WB144 · 同一高亮跨页片段合并的阈值集中表：片段数上限、页码跨度上限两处常量只在此定义，
 * 合并器与单测一律引用本表，禁在实现里散落魔法数。
 *
 * 兜底口径（W21）：规格切片与《落文-原文-04-八项新功能》均未单列同一高亮跨页的片段条数
 * 与页码跨度上限；取值参考同包 [HighlightRuleTransferMachine] 的上限先例，理由见交付报告 §交付。
 */
object CrossPageHighlightLimits {

    /**
     * 一次合并允许收录的高亮片段条数上限（兜底：规格无条目；取 20 片，一条选区跨页的常见
     * 量级远低于规则贴入，超出整批拒绝、不截断后段；参考同包先例 MAX_ENTRIES=200 下调）。
     */
    const val MAX_FRAGMENT_COUNT = 20

    /**
     * 页码跨度上限：首末页码闭区间页数 = 末页 - 首页 + 1（兜底：规格无条目；取 20 页，
     * 同一高亮极少跨越 20 页以上，超出整批拒绝；与片段数上限同档）。
     */
    const val MAX_PAGE_SPAN = 20
}

/**
 * 同一高亮在某一页上的片段：页码、段内起止偏移与该页原文，纯数据、不挂 Room 实体与视图对象。
 *
 * 为什么存在：一条高亮翻页后被排版切成多页片段，合并前必须先把每页的落点（页码 + 段内
 * 偏移 + 原文）固化成中立结构；合并器只搬运本结构，不回查数据库与排版引擎，保证状态机
 * 纯函数可单测推演。
 *
 * @property page 页码，1 起始；≤ 0 视为非法片段，入口拒绝。
 * @property start 段内起始偏移（含），字符偏移 0 起始；为负视为非法。
 * @property end 段内结束偏移（不含）；`end < start` 视为段内偏移倒序，入口拒绝。
 * @property text 该页片段原文；按页码升序后首尾直拼，不加分隔符、不改写原文。
 */
data class HighlightPageFragment(
    val page: Int,
    val start: Int,
    val end: Int,
    val text: String,
)

/** 跨页合并的拒绝原因；每个分支对应一类显式边界，禁 null、禁静默降级兜底。 */
enum class CrossPageRejectReason {

    /** 片段集为空：没有任何可合并的页片段。 */
    EMPTY_FRAGMENTS,

    /** 页码非正：片段页码 ≤ 0；页码必须从 1 起始。 */
    PAGE_NON_POSITIVE,

    /** 同页多片：同一页码出现两条及以上片段；本件不猜同页拼接，整批拒绝。 */
    DUPLICATE_PAGE,

    /** 段内偏移非法：起点 / 终点为负，或终点小于起点（偏移倒序）。 */
    OFFSET_REVERSED,

    /** 片段条数超过 [CrossPageHighlightLimits.MAX_FRAGMENT_COUNT]；整批拒绝、不截断后段。 */
    FRAGMENT_OVER_LIMIT,

    /** 页码闭区间跨度超过 [CrossPageHighlightLimits.MAX_PAGE_SPAN]；整批拒绝。 */
    PAGE_SPAN_OVER_LIMIT,
}

/**
 * 跨页片段合并的密封状态；消费方必须穷尽三个分支，漏分支不得回退默认合并结果。
 *
 * 口径：片段先按确定性键（页码、段内起点、终点、原文）升序归一；页码连续即 [Merged]，
 * 相邻页码不连续即 [HasGap] 并列出缺口页码；任一边界非法即 [Rejected] 并携带原因码。
 */
sealed interface CrossPageHighlightState {

    /**
     * 已合并：片段页码首尾连续（或仅单片），按页码升序首尾直拼成一段。
     *
     * @property mergedText 合并后全文 = 归一后各页片段原文首尾直拼，不改写、不插分隔符。
     * @property firstPage 最早页码（闭区间首页）。
     * @property lastPage 最晚页码（闭区间末页）。
     * @property pageSpan 页码跨度 = 末页 - 首页 + 1；单片为 1。
     * @property orderedFragments 归一升序后的片段清单，顺序即拼接顺序。
     */
    data class Merged(
        val mergedText: String,
        val firstPage: Int,
        val lastPage: Int,
        val pageSpan: Int,
        val orderedFragments: List<HighlightPageFragment>,
    ) : CrossPageHighlightState

    /**
     * 有缺口：归一后相邻页码不连续；缺口页码逐条列出，禁静默跳过。
     *
     * @property missingPages 缺口页码清单：相邻两页之间缺失的整段页码，升序、去重。
     * @property orderedFragments 归一升序后的片段清单；缺口态不产出合并全文。
     * @property firstPage 最早页码。
     * @property lastPage 最晚页码。
     */
    data class HasGap(
        val missingPages: List<Int>,
        val orderedFragments: List<HighlightPageFragment>,
        val firstPage: Int,
        val lastPage: Int,
    ) : CrossPageHighlightState

    /**
     * 拒绝：携带原因码与人读明细；不回退默认合并结果、不静默降级，明细用于日志与提示。
     *
     * @property reason 拒绝归类；消费方按分支给提示，不做笼统报错。
     * @property detail 人读明细，记录触发拒绝时的具体取值。
     */
    data class Rejected(
        val reason: CrossPageRejectReason,
        val detail: String,
    ) : CrossPageHighlightState
}

/**
 * 跨页合并的输入事件；状态机为纯函数，事件只携带片段清单，不持有可变状态。
 */
sealed interface CrossPageHighlightEvent {

    /**
     * 一次待合并的页片段集；输入顺序任意，合并器内部按确定性键归一，不就地改动本列表。
     *
     * @property fragments 同一高亮的各页片段；机器不猜同页拼接、不补缺口页。
     */
    data class FragmentsProvided(val fragments: List<HighlightPageFragment>) : CrossPageHighlightEvent
}
