package io.legado.app.core.host.lorepin

/**
 * 人物定位回源模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：拿一处提及去各条锚定原文里回找，命中即给出所属条目与原文偏移区间；
 * 一条提及同时落在多条原文上记为歧义；一条都落不上则无法归属。
 */

/**
 * 一条可回源条目。
 *
 * @property id 条目稳定编号，空串视为非法入参。
 * @property text 锚定原文，提及在其中做子串定位。
 */
data class PinEntry(
    val id: String,
    val text: String,
)

/**
 * 一条定位命中。
 *
 * @property entryId 命中所属条目编号。
 * @property mention 被定位的提及原文。
 * @property start 提及在条目原文中的起始偏移（含）。
 * @property end 提及在条目原文中的结束偏移（不含）。
 */
data class PinHit(
    val entryId: String,
    val mention: String,
    val start: Int,
    val end: Int,
)

/**
 * 定位事件回执集合。
 */
sealed interface PinEvent {

    /** 输入一次回源：待定位提及 [mention]、候选条目 [entries] 与入参时刻 [nowMs]。 */
    data class Probe(
        val mention: String,
        val entries: List<PinEntry>,
        val nowMs: Long,
    ) : PinEvent

    /** 回源结果回执：命中只读表。 */
    data class Result(
        val hits: List<PinHit>,
    ) : PinEvent
}
