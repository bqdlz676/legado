package io.legado.app.ui.main.search

/**
 * 落文 · 书源测速榜与速度排序（纯 JVM，可单测）
 *
 * 测速口径：以本轮检索发起为零点，记录每个书源首个结果到达的墙钟耗时；
 * 窗口内（≤ [SearchTokens.SEARCH_SOFT_WINDOW_MS]）记为快档，窗口后到达记为迟达档。
 * 未回源的源不造耗时；排序时已回源按耗时升序，迟达 / 未回源沉底。本件不碰网络 / DAO，
 * 时钟由调用方注入，便于单测复放。
 */

/** 单个书源测速记录。 */
data class SourceSpeedEntry(
    val sourceKey: String,
    val sourceName: String,
    val elapsedMs: Long?,
    val arrived: Boolean,
    val late: Boolean,
)

/**
 * 本轮测速榜：按书源键归集首结果耗时与到达档位。
 *
 * 线程口径：记录与回读都在 VM 同一执行体（execute / IO 协程）内串行发生；
 * 不另加锁，与既有翻页编排器同一并发模型。
 *
 * 可见口径：公开类供换源半屏宿主（ui.book.search）复用同一套测速归集；时钟仍由调用方注入。
 */
class SourceSpeedboard {

    private var startAt = 0L
    private val records = LinkedHashMap<String, Record>()

    private class Record(
        val key: String,
        val name: String,
        var elapsedMs: Long?,
        var late: Boolean,
    )

    /** 新一轮检索起表：清零旧榜，记下零点。 */
    fun markStart(now: Long) {
        startAt = now
        records.clear()
    }

    /**
     * 记录某源首个结果到达；同一源重复到达不刷新首次耗时（首结果为准）。
     * [late] = 到达时软窗口已关闭（迟达档）。
     */
    fun recordArrival(sourceKey: String, sourceName: String, now: Long, late: Boolean) {
        if (sourceKey.isBlank()) return
        val existing = records[sourceKey]
        if (existing != null) {
            if (existing.elapsedMs == null) {
                existing.elapsedMs = (now - startAt).coerceAtLeast(0)
                existing.late = late
            }
            return
        }
        records[sourceKey] = Record(
            key = sourceKey,
            name = sourceName,
            elapsedMs = (now - startAt).coerceAtLeast(0),
            late = late,
        )
    }

    /** 某源本轮实测耗时；未回源返回 null。 */
    fun elapsedOf(sourceKey: String): Long? = records[sourceKey]?.elapsedMs

    /** 本轮已回源的书源键集合。 */
    fun arrivedKeys(): Set<String> =
        records.filter { it.value.elapsedMs != null }.keys

    /** 快照：已回源按耗时升序、同名按显示名；未回源沉底。 */
    fun entries(): List<SourceSpeedEntry> {
        val ordered = records.values.sortedWith(
            compareBy({ it.elapsedMs ?: Long.MAX_VALUE }, { it.name }),
        )
        return ordered.map {
            SourceSpeedEntry(
                sourceKey = it.key,
                sourceName = it.name,
                elapsedMs = it.elapsedMs,
                arrived = it.elapsedMs != null,
                late = it.late,
            )
        }
    }
}

/** 远程条目速度排序：稳定、纯函数，不改动条目内容。 */
object SearchSpeedOrder {

    /** 未回源耗时占位：视为最大，排序沉底。 */
    private const val PENDING = Long.MAX_VALUE

    /**
     * 远程条目按实测速度稳定排序：耗时升序，未回源沉底；同耗时保持原顺位。
     * 本地条目（origin 为空）不参与本排序，由展示层前置。
     */
    fun sortRemote(items: List<SearchResultItem>, board: SourceSpeedboard): List<SearchResultItem> {
        if (items.isEmpty()) return items
        return items.mapIndexed { index, item -> index to item }
            .sortedWith(
                compareBy(
                    { board.elapsedOf(it.second.origin) ?: PENDING },
                    { it.first },
                ),
            )
            .map { it.second }
    }
}
