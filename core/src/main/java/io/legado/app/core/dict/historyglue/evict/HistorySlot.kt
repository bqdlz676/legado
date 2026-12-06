package io.legado.app.core.dict.historyglue.evict

/**
 * 淘汰决策的历史槽位（本包输入模型，纯 JVM 不可变值）。
 *
 * @param word 词面；空白折叠后为空的槽位在汰除时剔入留痕、不参与 LRU 排序
 * @param lastSeenAt 最近查询时刻毫秒戳；LRU  freshness 依据，由上游入参带入，本包不读系统钟
 * @param frequency 累计词频；同刻汰除的次级依据，频次高者优先保留
 */
data class HistorySlot(
    val word: String,
    val lastSeenAt: Long,
    val frequency: Int,
)
