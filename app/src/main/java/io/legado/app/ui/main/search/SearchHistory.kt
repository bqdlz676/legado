package io.legado.app.ui.main.search

import io.legado.app.core.host.searchhistory.HistoryEntry
import io.legado.app.core.port.ClockPort
import io.legado.app.help.SystemClockPort

/**
 * 落文 · 搜索历史 / 热门词条 app 面门面（纯 JVM，可单测）。
 *
 * 历史增 / 删 / 清的归一、去重、置顶、逐出、排序规则收口在 core [SearchHistoryHost]，
 * 经 [SearchHistoryBridge] 事件转发，本对象不重复实现第二份；热门档清洗（去空白 / 去重 /
 * 保序 / 截断）当前仍在壳层本地完成——core Host 未提供保序清单归并面（见接线报告缺口节）。
 * 持久化仍归 appDb.searchKeywordDao，core 不碰存储。
 */
object SearchHistory {

    /** 生产时钟：平台系统时钟；测试经 [SearchHistoryBridge] 构造缝注入固定时钟。 */
    private val clock: ClockPort = SystemClockPort

    /** 归一化历史词条；空白返回 null（不允许空白词条入库）。复用 SearchMatcher 的预编译空白正则。 */
    fun normalizeKey(raw: String?): String? {
        if (raw == null) return null
        return SearchMatcher.normalize(raw).lowercase().ifEmpty { null }
    }

    /** 清洗既有历史：去空白、去重、保序、截断。 */
    fun clean(keys: List<String>?, limit: Int = SearchTokens.HISTORY_LIMIT): List<String> {
        val cap = limit.coerceAtLeast(0)
        return keys.orEmpty()
            .mapNotNull { normalizeKey(it) }
            .distinct()
            .take(cap)
    }

    /** 写入一条历史：新词条置顶，重复词条前移，截断到上限；规则由 core Host 裁决。 */
    fun add(
        history: List<String>,
        key: String?,
        limit: Int = SearchTokens.HISTORY_LIMIT,
    ): List<String> {
        val bridge = seeded(history)
        bridge.record(key)
        return bridge.snapshot().map { it.keyword }.take(limit.coerceAtLeast(0))
    }

    /** 删除单条历史；大小写 / 空白归一化后比较；规则由 core Host 裁决。 */
    fun remove(history: List<String>, key: String): List<String> {
        val bridge = seeded(history)
        bridge.remove(key)
        return bridge.snapshot().map { it.keyword }
    }

    /** 清空历史。 */
    fun clear(): List<String> {
        val bridge = SearchHistoryBridge(clock)
        bridge.clear()
        return emptyList()
    }

    /** 热门词条：去空白、去重、保序、截断；入参为空回落空列表（面板按空态兜底）。 */
    fun hot(keys: List<String>?, limit: Int = SearchTokens.HOT_LIMIT): List<String> {
        val cap = limit.coerceAtLeast(0)
        return keys.orEmpty()
            .mapNotNull { normalizeKey(it) }
            .distinct()
            .take(cap)
    }

    /**
     * 用既有词表播种一个临时桥：DataReady 把旧清单交给 core Host 归一去重。
     *
     * 时刻按入参次序递减（首项最新、末项最旧），使 core 的"按 usedAtMs 降序"排序结果与
     * 壳层既有清单顺序一致——顺序语义仍由 core 裁决，本处只负责把有序入参如实体现在时刻上。
     * 基准时刻取当前时钟，因此随后 record 的新词（nowMillis）必然排在播种项之前。
     */
    private fun seeded(history: List<String>): SearchHistoryBridge {
        val bridge = SearchHistoryBridge(clock)
        val base = clock.nowMillis()
        val entries = history.mapIndexed { index, key ->
            HistoryEntry(key, base - index.toLong() - 1L, 1)
        }
        bridge.dataReady(entries)
        return bridge
    }
}
