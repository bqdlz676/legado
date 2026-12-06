package io.legado.app.core.host.searchhistory

/**
 * 一条搜索历史条目（纯数据，不含存储 / 平台类型）。
 *
 * @param keyword 归一后上屏词面；同一归一键在历史中只保留一条
 * @param usedAtMs 最近使用时刻（毫秒，由外部时钟注入）；排序主键，本件不读系统时钟
 * @param hits 累计使用次数；重复记录在旧值上 +1
 */
data class HistoryEntry(
    val keyword: String,
    val usedAtMs: Long,
    val hits: Int,
)

/**
 * 历史只读快照：已排序条目列表 + 当前容量上限。
 *
 * 口径：条目顺序为 usedAtMs 降序（最新在前），同时刻按 keyword 字典序升序；
 * [capacity] 下限 5，由 [HistoryEvent.SetCapacity] 事件调整。
 *
 * @param entries 上屏条目，快照内不可变
 * @param capacity 容量上限；超出时按最旧使用时刻逐出
 */
data class HistoryState(
    val entries: List<HistoryEntry>,
    val capacity: Int,
)

/**
 * 历史状态机输入事件封闭集合。
 *
 * 视觉层只把用户操作翻译成这些事件；归一化、去重、逐出、排序规则全部收口在
 * [SearchHistoryHost]，渲染层不得自行拼装历史清单。
 */
sealed interface HistoryEvent {

    /** 数据就绪：替换内部全量历史条目；重复键按归一化去重。 */
    data class DataReady(
        val list: List<HistoryEntry>,
    ) : HistoryEvent

    /** 记录一次检索；keyword 经 trim / 空白折叠 / 小写归一后去重。 */
    data class Record(
        val keyword: String,
        val nowMs: Long,
    ) : HistoryEvent

    /** 移除指定历史词；归一化后词不存在则驳回，快照不动。 */
    data class Remove(
        val keyword: String,
    ) : HistoryEvent

    /** 清空全部历史；容量与累计统计保留。 */
    data object Clear : HistoryEvent

    /** 调整容量上限；小于 5 回落 5 并记非法。 */
    data class SetCapacity(
        val n: Int,
    ) : HistoryEvent

    /** 复位：回到空历史、默认容量；累计统计不清零。 */
    data object Reset : HistoryEvent
}
