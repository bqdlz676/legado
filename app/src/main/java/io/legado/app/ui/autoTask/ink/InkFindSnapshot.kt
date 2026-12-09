package io.legado.app.ui.autoTask.ink

import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.help.CacheManager
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject

/**
 * 壳页书目快照 + 轮次摘要的共享读写入口。
 *
 * 后台协议（AutoTaskProtocol）与壳页手动轮次都走这一份：序列化通道仍是 CacheManager + GSON，
 * 不另造第二套快照格式；合并的读-改-写整体在同一把锁内串行，避免后台写与前台写互相覆盖丢条目。
 */
internal object InkFindSnapshot {

    // 锁只护住本模块内的合并读-改-写；CacheManager 自身 put/get 已有 @Synchronized，不会读到半截 JSON。
    private val lock = Any()

    /** 读取最近找到书目快照；JSON 损坏 / 无缓存时回落空表，不让壳页崩在解析上。 */
    fun readBooks(): List<FoundBook> {
        val json = CacheManager.get(InkFindPrefs.CACHE_BOOKS) ?: return emptyList()
        return runCatching { GSON.fromJsonArray<FoundBook>(json).getOrNull().orEmpty() }
            .getOrDefault(emptyList())
    }

    /**
     * 并入新一轮找到的书目：按 bookUrl 去重（新条目为准），最新在前，超 [FOUND_SNAPSHOT_LIMIT] 裁旧。
     * 返回合并后的全量清单，供调用方同步内存状态。
     */
    fun mergeBooks(incoming: List<FoundBook>): List<FoundBook> = synchronized(lock) {
        val byUrl = LinkedHashMap<String, FoundBook>()
        incoming.forEach { byUrl[it.bookUrl] = it }
        readBooks().forEach { existing -> byUrl.putIfAbsent(existing.bookUrl, existing) }
        val merged = byUrl.values.sortedByDescending { it.time }.take(FOUND_SNAPSHOT_LIMIT)
        persistBooks(merged)
        merged
    }

    /**
     * 兜底对账：清掉 searchBooks 表中已不存在的过期条目（卸载重装 / 缓存被清 / 源失效后残留）。
     * 表即「最近找到」的事实源；条目对账不上即剔除，避免壳页长期挂着过期数字与死书卡。
     */
    fun reconcile(): List<FoundBook> = synchronized(lock) {
        val current = readBooks()
        if (current.isEmpty()) return@synchronized emptyList()
        val fresh = current.filter { appDb.searchBookDao.getSearchBook(it.bookUrl) != null }
        if (fresh.size != current.size) persistBooks(fresh)
        fresh
    }

    /** 落书目快照；失败只记日志，不向上抛，避免一轮找书因缓存写失败整轮崩掉。 */
    private fun persistBooks(books: List<FoundBook>) {
        runCatching {
            CacheManager.put(InkFindPrefs.CACHE_BOOKS, GSON.toJson(books))
        }.onFailure { AppLog.put("找书快照落缓存失败\n${it.localizedMessage}", it) }
    }

    /** 落最近一轮找书摘要（找到 / 入架 / 跳过 / 结束原因 / 时刻），与书目快照同一缓存通道。 */
    fun persistRound(summary: FindRoundSummary) {
        runCatching {
            CacheManager.put(InkFindPrefs.CACHE_LAST_ROUND, GSON.toJson(summary))
        }.onFailure { AppLog.put("找书轮次摘要落缓存失败\n${it.localizedMessage}", it) }
    }

    /** 读最近一轮摘要；无记录 / 解析失败返回 null，壳页按「从未运行」兜底。 */
    fun readRound(): FindRoundSummary? {
        val json = CacheManager.get(InkFindPrefs.CACHE_LAST_ROUND) ?: return null
        return runCatching { GSON.fromJsonObject<FindRoundSummary>(json).getOrNull() }
            .getOrNull()
    }
}
