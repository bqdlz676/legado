package io.legado.app.core.search.defaults

import java.util.ArrayList
import java.util.LinkedHashSet

/**
 * 默认面板装配器：聚合最近阅读 / 历史 / 热门三组，离线不丢内置数据。
 *
 * 口径冻结：
 * - offline=true 仍返回离线内置的最近阅读 / 历史 / 热门；最近阅读来自本地记录，不依赖网络。
 * - 任一组入参为空表 / null → 给空表而非崩；空白词条目过滤掉。
 * - 历史按检索词去重（忽略首尾空白），保留最近一次，超出上限截断；上限可配置，默认 20。
 */
class SearchDefaultsProvider(
    private val config: SearchDefaultsConfig = SearchDefaultsConfig(),
) {

    /** 聚合三组；offline 仅记录网络态，不丢弃任何本地内置组。 */
    fun assemble(
        history: List<HistoryEntry>?,
        recent: List<RecentBookEntry>?,
        hot: List<HotEntry>?,
        offline: Boolean,
    ): SearchDefaults {
        val safeRecent = recent.orEmpty().filter { it.title.isNotBlank() }
        val safeHot = hot.orEmpty().filter { it.term.isNotBlank() }
        val safeHistory = normalizeHistory(history.orEmpty())
        return SearchDefaults(recent = safeRecent, history = safeHistory, hot = safeHot)
    }

    /** 历史去重 + 上限截断；入参顺序视为最近在前，重复词保留首次出现。 */
    fun normalizeHistory(raw: List<HistoryEntry>): List<HistoryEntry> {
        val cap = if (config.historyCap >= 1) config.historyCap else SearchDefaultsConfig.DEFAULT_HISTORY_CAP
        val seen = LinkedHashSet<String>()
        val out = ArrayList<HistoryEntry>()
        for (entry in raw) {
            val query = entry.query.trim()
            if (query.isEmpty() || !seen.add(query)) continue
            out.add(entry.copy(query = query))
            if (out.size >= cap) break
        }
        return out
    }
}
