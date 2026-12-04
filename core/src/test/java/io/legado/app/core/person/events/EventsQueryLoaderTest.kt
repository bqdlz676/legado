package io.legado.app.core.person.events

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EventsShardLoader] 按需加载 / LRU 淘汰 / 摘要拒缓存，与 [EventsQuery] 按书 / 按人 / 榜单
 * 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：按书只读一次、按人跨片命中两书、LRU 超容量淘汰最久未用、sha 失败不缓存、
 * top 限量降序、缺件不落缓存、分片提示收口扫描范围。
 */
class EventsQueryLoaderTest {

    /** 夹具快捷构造分片元数据。 */
    private fun meta(file: String, book: String, events: Int = 1, sha: String? = "x") =
        ShardMeta(file = file, book = book, events = events, people = 1, bytes = 100L, sha256 = sha)

    /** 夹具：由元数据列表拼索引 JSON 并解析成 [EventsIndex]。 */
    private fun indexOf(vararg metas: ShardMeta): EventsIndex {
        val entries = metas.joinToString(",\n") { m ->
            """{"file":"${m.file}","book":"${m.book}","events":${m.events},"people":1,"bytes":100,"sha256":"${m.sha256}"}"""
        }
        val text = """
            {"shard_count":${metas.size},"total_events":${metas.sumOf { it.events }},"total_people":${metas.size},"shards":[$entries]}
        """.trimIndent()
        return EventsIndex.parse(text)
    }

    /** 夹具：由 (personId, surface, hits) 三元组拼分片正文 JSON。 */
    private fun shardText(book: String, events: List<Triple<String, String, Int>>): String {
        val body = events.joinToString(",") { (pid, surface, hits) ->
            """{"book":"$book","chapter":null,"paragraph":null,"charOffset":0,"personId":"$pid","surface":"$surface","aliasOf":null,"source":"test","hits":$hits}"""
        }
        return """{"schema":"person_events/v1","book":"$book","events":[$body]}"""
    }

    /** 夹具装配：返回加载器与读取调用路径记录表，便于断言加载次数与落点。 */
    private fun loaderWith(
        texts: Map<String, String>,
        cacheSize: Int = EventsShardLoader.DEFAULT_CACHE_SIZE,
        verifySha: Boolean = false,
        shaVerifier: (expected: String?, actual: String) -> Boolean = { _, _ -> true },
    ): Pair<EventsShardLoader, MutableList<String>> {
        val calls = mutableListOf<String>()
        val loader = EventsShardLoader(
            reader = { path -> calls.add(path); texts[path] },
            cacheSize = cacheSize,
            verifySha = verifySha,
            shaVerifier = shaVerifier,
        )
        return loader to calls
    }

    @Test
    fun `按书查询只加载一次对应分片`() {
        // 红点：按书查询把别的分片也读了，或重复加载同片，调用次数 / 落点断言会红。
        val metas = listOf(meta("a.json", "书甲", 2), meta("b.json", "书乙", 1))
        val index = indexOf(*metas.toTypedArray())
        val texts = mapOf(
            EventsPath.shardRelPath("a.json") to shardText(
                "书甲", listOf(Triple("p1", "甲", 2), Triple("p2", "乙", 1)),
            ),
            EventsPath.shardRelPath("b.json") to shardText("书乙", listOf(Triple("p3", "丙", 1))),
        )
        val (loader, calls) = loaderWith(texts)
        val query = EventsQuery(index, loader)

        val events = query.byBook("书甲")
        assertEquals(2, events.size)
        assertEquals(1, calls.size)
        assertEquals(EventsPath.shardRelPath("a.json"), calls[0])
    }

    @Test
    fun `按人跨片命中两本书`() {
        // 红点：按人只在首片命中、跨片漏掉另一书，或命中片数口径错，断言会红。
        val metas = listOf(meta("a.json", "书甲"), meta("b.json", "书乙"))
        val index = indexOf(*metas.toTypedArray())
        val texts = mapOf(
            EventsPath.shardRelPath("a.json") to shardText("书甲", listOf(Triple("p1", "甲", 1))),
            EventsPath.shardRelPath("b.json") to shardText("书乙", listOf(Triple("p1", "乙", 1), Triple("p9", "丁", 1))),
        )
        val (loader, _) = loaderWith(texts)
        val query = EventsQuery(index, loader)

        val hits = query.byPerson("p1")
        assertEquals(2, hits.events.size)
        assertEquals(2, hits.shardHits)
        assertEquals(setOf("书甲", "书乙"), hits.events.mapNotNull { it.book }.toSet())
    }

    @Test
    fun `LRU 超容量淘汰最久未用片`() {
        // 红点：超容量不淘汰、淘汰次序错（应丢头不丢尾），或被淘汰片仍命中缓存，断言会红。
        val files = listOf("s1.json", "s2.json", "s3.json", "s4.json", "s5.json")
        val metas = files.map { meta(it, "书$it") }
        val texts = files.associate { f -> EventsPath.shardRelPath(f) to shardText(f, emptyList()) }
        val (loader, calls) = loaderWith(texts, cacheSize = 4)

        metas.forEach { loader.load(it) }
        assertEquals(4, loader.cachedPaths().size)
        assertFalse("最先访问的 s1 应被淘汰", loader.cachedPaths().contains("s1.json"))

        loader.load(metas.first())
        assertEquals("被淘汰片二次加载应重新走读取缝", 2, calls.count { it.endsWith("s1.json") })
    }

    @Test
    fun `摘要校验失败结果不进缓存`() {
        // 红点：校验失败片被入缓存，二次加载不再走读取缝，调用次数断言会红。
        val metas = listOf(meta("a.json", "书甲"))
        val texts = mapOf(
            EventsPath.shardRelPath("a.json") to shardText("书甲", listOf(Triple("p1", "甲", 1))),
        )
        val (loader, calls) = loaderWith(texts, verifySha = true, shaVerifier = { _, _ -> false })

        val first = loader.load(metas.first())
        assertTrue(first is ShardLoadResult.ShardIntegrityFailure)
        val second = loader.load(metas.first())
        assertTrue(second is ShardLoadResult.ShardIntegrityFailure)
        assertEquals(2, calls.count { it.endsWith("a.json") })
    }

    @Test
    fun `top 限量且按 hits 降序`() {
        // 红点：堆限量失效（超出 limit），或返回次序非降序，断言会红。
        val metas = listOf(meta("a.json", "书甲", 5))
        val index = indexOf(*metas.toTypedArray())
        val texts = mapOf(
            EventsPath.shardRelPath("a.json") to shardText(
                "书甲",
                listOf(
                    Triple("p1", "一", 1), Triple("p2", "二", 5), Triple("p3", "三", 3),
                    Triple("p4", "四", 9), Triple("p5", "五", 2),
                ),
            ),
        )
        val (loader, _) = loaderWith(texts)
        val query = EventsQuery(index, loader)

        val top = query.top(3)
        assertEquals(3, top.size)
        assertEquals(listOf(9, 5, 3), top.map { it.hits })
    }

    @Test
    fun `缺件分片返 Missing 不落缓存`() {
        // 红点：缺件被入缓存，二次加载不再走读取缝，调用次数断言会红。
        val metas = listOf(meta("a.json", "书甲"))
        val (loader, calls) = loaderWith(emptyMap())

        val first = loader.load(metas.first())
        assertTrue(first is ShardLoadResult.Missing)
        loader.load(metas.first())
        assertEquals(2, calls.size)
    }

    @Test
    fun `按人带分片提示只扫提示片`() {
        // 红点：分片提示未收口范围，仍扫全表，调用片数断言会红。
        val metas = listOf(meta("a.json", "书甲"), meta("b.json", "书乙"))
        val index = indexOf(*metas.toTypedArray())
        val texts = mapOf(
            EventsPath.shardRelPath("a.json") to shardText("书甲", listOf(Triple("p1", "甲", 1))),
            EventsPath.shardRelPath("b.json") to shardText("书乙", listOf(Triple("p1", "乙", 1))),
        )
        val (loader, calls) = loaderWith(texts)
        val query = EventsQuery(index, loader)

        val hits = query.byPerson("p1", shardHint = metas.first())
        assertEquals(1, hits.events.size)
        assertEquals(1, calls.size)
        assertEquals(EventsPath.shardRelPath("a.json"), calls[0])
    }
}
