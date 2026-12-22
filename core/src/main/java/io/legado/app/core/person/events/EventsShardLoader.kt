package io.legado.app.core.person.events

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * 单片事件记录：契约字段口径；正文字段缺记为 null / 0，不猜默认值。
 *
 * @property book 命中所属书。@property chapter 章节定位；缺记 null。
 * @property paragraph 段落定位；缺记 null。@property charOffset 段内字符偏移；缺记 null。
 * @property personId 人物标识。@property surface 出场字面。@property aliasOf 归并本名；缺记 null。
 * @property source 溯源文案。@property hits 命中次数。
 */
data class EventRecord(
    val book: String?,
    val chapter: String?,
    val paragraph: String?,
    val charOffset: Int?,
    val personId: String?,
    val surface: String?,
    val aliasOf: String?,
    val source: String?,
    val hits: Int,
)

/** 一片解析后的分片：元数据（旧单文件路径不带索引条目时可空）+ 正文事件列表。 */
class EventsShard(
    val meta: ShardMeta?,
    val book: String,
    val events: List<EventRecord>,
)

/**
 * 单片加载结论：成功 / 缺件 / 摘要不符 / 正文解析失败。
 *
 * 摘要不符与解析失败一律不进 LRU 缓存，坏片不污染复用；缺件同样不落缓存，下次查询重试。
 */
sealed interface ShardLoadResult {

    /** 加载并解析成功，[shard] 为成片。 */
    data class Loaded(val shard: EventsShard) : ShardLoadResult

    /** 读取器返 null：文件不在场 / 读失败。 */
    data class Missing(val path: String) : ShardLoadResult

    /** SHA-256 校验不符：[expected] 为索引登记指纹，[reason] 记不符口径；拒绝入缓存。 */
    data class ShardIntegrityFailure(
        val path: String,
        val expected: String?,
        val reason: String,
    ) : ShardLoadResult

    /** 分片正文 JSON 解析失败：[reason] 记失败口径；拒绝入缓存。 */
    data class ParseFailure(val path: String, val reason: String) : ShardLoadResult
}

/**
 * 分片按需加载器：注入 `(relPath) -> String?` 读取缝，LRU 缓存固定 4 片。
 *
 * 为什么 LRU 只留 4 片：单片最大 5.2 MiB，常驻过多会顶翻内存；阅读场景下相邻几次查询
 * 多半落在同一两本书，4 片覆盖翻页 / 人物对照余量。校验失败 / 解析失败 / 缺件均不缓存，
 * 避免坏片被反复复用。读取缝由装配侧给（Android AssetManager 或测试内存映射），本件不持平台类型。
 */
class EventsShardLoader(
    private val reader: (relPath: String) -> String?,
    private val cacheSize: Int = DEFAULT_CACHE_SIZE,
    private val verifySha: Boolean = true,
    private val shaVerifier: (expected: String?, actual: String) -> Boolean = { expected, actual ->
        defaultSha256(expected, actual)
    },
) {
    /** 访问序缓存：头 = 最久未用，尾 = 最近使用；淘汰从头取。accessOrder = true 保证读即刷新次序。 */
    private val cached = LinkedHashMap<String, EventsShard>(INITIAL_CAPACITY, LOAD_FACTOR, true)

    /** 有效缓存容量；配置小于 1 时按 1 片兜底，不按负容量静默兜底。 */
    private val effectiveCapacity: Int = if (cacheSize < 1) 1 else cacheSize

    /**
     * 加载指定分片。缓存命中直接返成片；未命中走读取缝 → 摘要校验 → 正文解析 → 入缓存。
     * 全程 @Synchronized 收口：缓存次序与淘汰在并发查询下不串扰。
     */
    @Synchronized
    fun load(meta: ShardMeta): ShardLoadResult {
        val path = EventsPath.shardRelPath(meta.file)
        cached[meta.file]?.let { return ShardLoadResult.Loaded(it) }

        val text = reader(path) ?: return ShardLoadResult.Missing(path)

        if (verifySha && !meta.sha256.isNullOrBlank()) {
            if (!shaVerifier(meta.sha256, text)) {
                return ShardLoadResult.ShardIntegrityFailure(
                    path = path,
                    expected = meta.sha256,
                    reason = "分片 SHA-256 校验不符，拒绝入缓存",
                )
            }
        }

        val events = parseEvents(text)
            ?: return ShardLoadResult.ParseFailure(path, "分片正文 JSON 解析失败")

        val shard = EventsShard(meta = meta, book = meta.book, events = events)
        cached[meta.file] = shard
        while (cached.size > effectiveCapacity) {
            val eldest = cached.keys.iterator().next()
            cached.remove(eldest)
        }
        return ShardLoadResult.Loaded(shard)
    }

    /** 当前在缓存的片文件名快照；供体检页与测试断言淘汰口径。 */
    @Synchronized
    fun cachedPaths(): Set<String> = cached.keys.toSet()

    /** 解析分片正文 events 段；根节点非对象返 null，交由调用方落 ParseFailure。 */
    private fun parseEvents(text: String): List<EventRecord>? {
        val root = EventsJson.obj(EventsJson.parse(text))
        if (root.isEmpty()) return null
        return EventsJson.arr(root["events"]).mapNotNull { raw ->
            val o = EventsJson.obj(raw)
            if (o.isEmpty()) return@mapNotNull null
            EventRecord(
                book = EventsJson.str(o["book"]),
                chapter = EventsJson.str(o["chapter"]),
                paragraph = EventsJson.str(o["paragraph"]),
                charOffset = EventsJson.num(o["charOffset"])?.toInt(),
                personId = EventsJson.str(o["personId"]),
                surface = EventsJson.str(o["surface"]),
                aliasOf = EventsJson.str(o["aliasOf"]),
                source = EventsJson.str(o["source"]),
                hits = EventsJson.num(o["hits"])?.toInt() ?: 0,
            )
        }
    }

    companion object {
        /** 默认常驻片数：4 片，覆盖翻页与人物对照的相邻访问余量。 */
        const val DEFAULT_CACHE_SIZE: Int = 4

        private const val INITIAL_CAPACITY: Int = 16
        private const val LOAD_FACTOR: Float = 0.75f
    }
}

/** 默认指纹核对：UTF-8 字节 SHA-256 小写十六进制比对；算法不可用按校验失败收口。 */
internal fun defaultSha256(expected: String?, actual: String): Boolean {
    if (expected.isNullOrBlank()) return true
    return runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val hex = digest.digest(actual.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        hex.equals(expected, ignoreCase = true)
    }.getOrElse { false }
}
