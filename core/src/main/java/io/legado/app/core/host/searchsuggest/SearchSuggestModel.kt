package io.legado.app.core.host.searchsuggest

/**
 * 一条搜索建议条目（纯数据，不含网络 / 平台类型）。
 *
 * @param text 建议词面；上屏直接展示
 * @param source 来源标识（如历史词 / 热词 / 词典），仅留痕不参与排序
 * @param weight 相关性权重；降序排序主键，权重相同按 text 字典序
 */
data class SuggestItem(
    val text: String,
    val source: String,
    val weight: Int,
)

/**
 * 建议只读快照：当前关键词、条目列表、是否等待结果。
 *
 * @param keyword 当前输入词；空串表示尚未输入关键词
 * @param items 上屏条目，前缀命中在前、其余兜底在后，组内权重 / 字典序确定
 * @param pending 是否仍在等待建议结果；超时未回时保持 true
 */
data class SuggestState(
    val keyword: String,
    val items: List<SuggestItem>,
    val pending: Boolean,
)

/**
 * 建议状态机输入事件封闭集合。
 *
 * 视觉层只把输入与网络回执翻译成这些事件；排序、前缀兜底、超时口径全部收口在
 * [SearchSuggestHost]，渲染层不得自行拼装建议清单。
 */
sealed interface SuggestEvent {

    /** 输入关键词：只改关键词并置 pending=true，不自行生成结果。 */
    data class Input(
        val keyword: String,
    ) : SuggestEvent

    /** 建议结果回执：按权重 / 字典序排序，非前缀条目兜底置后。 */
    data class Result(
        val items: List<SuggestItem>,
    ) : SuggestEvent

    /** 等待超时：保持 pending=true，条目清空。 */
    data object Timeout : SuggestEvent

    /** 清空关键词、条目与等待态。 */
    data object Clear : SuggestEvent

    /** 复位：回到空关键词初始态；累计统计不清零。 */
    data object Reset : SuggestEvent
}
