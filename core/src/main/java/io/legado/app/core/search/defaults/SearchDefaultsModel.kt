package io.legado.app.core.search.defaults

/**
 * 搜索页离线默认数据纯数据模型（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：最近阅读 / 搜索历史 / 热门词三组默认面板是给定入参后的纯数据装配，
 * 不读视图、不读网络、不持全局状态；UI 装配与文案资源接入归公共层 / 搜索 UI 线。
 */

/** 最近阅读条目。字段可空 / 空串安全，缺省值兜底不崩。 */
data class RecentBookEntry(
    val id: String,
    val title: String,
    val author: String = "",
    val progressLabel: String = "",
    val updatedAtMs: Long = 0L,
)

/** 搜索历史条目；query 为用户检索词，时间戳由上层本地记录灌入。 */
data class HistoryEntry(
    val query: String,
    val searchedAtMs: Long = 0L,
)

/** 热门词条目；tag 为可选分组标签（如「名著」「新书」），缺省为空串。 */
data class HotEntry(
    val term: String,
    val tag: String = "",
)

/** 三组默认面板聚合；任一组缺省为空表，不抛异常。 */
data class SearchDefaults(
    val recent: List<RecentBookEntry> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val hot: List<HotEntry> = emptyList(),
) {
    /** 面板是否还有任何可显示内容；全空时上层走空态卡，不允许空白态。 */
    fun hasContent(): Boolean = recent.isNotEmpty() || history.isNotEmpty() || hot.isNotEmpty()
}

/** 内核可调配置；历史上限默认 20 条，可覆写。 */
data class SearchDefaultsConfig(
    val historyCap: Int = DEFAULT_HISTORY_CAP,
) {
    companion object {
        /** 历史保留条数默认值；口径冻结，UI 层不可随意放宽。 */
        const val DEFAULT_HISTORY_CAP: Int = 20
    }
}
