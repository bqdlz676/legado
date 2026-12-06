package io.legado.app.core.search.suggest.history

/**
 * 搜索历史条目：用户敲过的关键词、累计命中次数、最后使用时刻。
 *
 * 为什么是这三件套：历史面板要按「常搜 + 新近」排序，次数抬常搜词、时刻抬新词；时刻由入参
 * nowMs 注入，本件不读系统时钟、不联网、不碰存储，纯数据 DTO。
 *
 * @param keyword 展示词面：保留首见写法（大小写 / 原始空格形态以首次入库为准），同词归并判定另走 [HistoryMerge]
 * @param hits 累计命中次数；同词反复使用累加，本层不做去抖窗口
 * @param lastUsedAtMs 最后使用时刻（毫秒）；排序与淘汰的时间依据，由调用方注入
 */
data class HistoryEntry(
    val keyword: String,
    val hits: Int,
    val lastUsedAtMs: Long,
) {

    companion object {
        /** 记一条新使用：默认命中 1 次；时刻由调用方给定，本工厂不取墙钟。 */
        fun record(keyword: String, nowMs: Long, hits: Int = 1): HistoryEntry =
            HistoryEntry(keyword = keyword, hits = hits, lastUsedAtMs = nowMs)
    }
}
