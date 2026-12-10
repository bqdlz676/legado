package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ArtifactQueryPort] 契约语义与内存实现单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉的是端口 KDoc 契约语义与 [InMemoryArtifactQueryPort] 的过滤 / 排序 / 四态分支；
 * 真实库表实现另单交付，不在本件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（关键字 / 别名 / 类目 / 章范围 / 上限 / 确定性）+ 边界分支
 *（无命中 / 未就绪 / 空白关键字 / 上限 0 / 类目未知 / 章范围倒序 / 上限超界 / 库存空 /
 * 负章号 / 别名开关关闭）。
 */
class ArtifactQueryPortTest {

    /** 已知类目基线：与内存实现注入的类目集对齐；测试不复制第二份类目表。 */
    private val knownCategories = setOf("人物", "草木", "名楼(台阁)")

    /** 造一条内存原料记录；字段缺省值只服务测试简洁，不代表生产默认口径。 */
    private fun record(
        id: String,
        primaryName: String,
        aliases: List<String> = emptyList(),
        category: String = "人物",
        chapters: Set<Int> = emptySet(),
        snippet: String = "",
    ) = ArtifactRecord(
        id = id,
        primaryName = primaryName,
        aliases = aliases,
        category = category,
        chapters = chapters,
        snippet = snippet,
    )

    /** 按原料装配内存端口；[ready] 可关以打 Unavailable 分支。 */
    private fun port(
        records: List<ArtifactRecord>,
        ready: Boolean = true,
    ) = InMemoryArtifactQueryPort(
        records = records,
        knownCategories = knownCategories,
        ready = ready,
    )

    @Test
    fun `keyword matches primary name returns Found with primary source`() {
        // 主路径：正名子串命中，来源标 PRIMARY_NAME，条目字段原样回读。
        val subject = port(
            listOf(
                record(id = "p1", primaryName = "林黛玉", aliases = listOf("颦颦"), chapters = setOf(1)),
            ),
        )

        val result = subject.query(ArtifactQueryRequest(keyword = "林"))

        assertEquals(true, result is ArtifactQueryResult.Found)
        val hits = (result as ArtifactQueryResult.Found).hits
        assertEquals(1, hits.size)
        val hit = hits.first()
        assertEquals("p1", hit.id)
        assertEquals("林黛玉", hit.primaryName)
        assertEquals("人物", hit.category)
        assertEquals(ArtifactMatchSource.PRIMARY_NAME, hit.source)
    }

    @Test
    fun `primary name hit ranks ahead of alias only hit`() {
        // 正名优先排序：同一关键字既中正名又中别名时，正名命中排在别名命中之前。
        val subject = port(
            listOf(
                record(id = "a1", primaryName = "潇湘馆", category = "名楼(台阁)"),
                record(id = "p1", primaryName = "林黛玉", aliases = listOf("潇湘妃子")),
            ),
        )

        val result = subject.query(ArtifactQueryRequest(keyword = "潇湘"))

        val hits = (result as ArtifactQueryResult.Found).hits
        assertEquals(2, hits.size)
        assertEquals("a1", hits[0].id)
        assertEquals(ArtifactMatchSource.PRIMARY_NAME, hits[0].source)
        assertEquals("p1", hits[1].id)
        assertEquals(ArtifactMatchSource.ALIAS, hits[1].source)
    }

    @Test
    fun `alias hit counted when include aliases enabled`() {
        // 别名命中：开关默认开启时，别名子串命中计入结果，来源标 ALIAS。
        val subject = port(
            listOf(
                record(id = "p1", primaryName = "林黛玉", aliases = listOf("颦颦")),
            ),
        )

        val result = subject.query(ArtifactQueryRequest(keyword = "颦"))

        val hits = (result as ArtifactQueryResult.Found).hits
        assertEquals(1, hits.size)
        assertEquals("p1", hits.first().id)
        assertEquals(ArtifactMatchSource.ALIAS, hits.first().source)
    }

    @Test
    fun `category filter keeps only requested category`() {
        // 类目过滤：请求类目集非空时，类目不在集内的条目被剔除；关键字两路都中以隔离类目条件。
        val subject = port(
            listOf(
                record(id = "p1", primaryName = "金麒麟", category = "人物"),
                record(id = "p2", primaryName = "金银花", category = "草木"),
            ),
        )

        val result = subject.query(
            ArtifactQueryRequest(keyword = "金", categories = setOf("草木")),
        )

        val hits = (result as ArtifactQueryResult.Found).hits
        assertEquals(1, hits.size)
        assertEquals("p2", hits.first().id)
        assertEquals("草木", hits.first().category)
    }

    @Test
    fun `chapter range filter keeps entries intersecting closed range`() {
        // 章范围过滤：条目章次集合与闭区间有交集才算命中；区间外条目被剔除。
        val subject = port(
            listOf(
                record(id = "r1", primaryName = "石呆子", chapters = setOf(1, 3)),
                record(id = "r2", primaryName = "石林渡", category = "草木", chapters = setOf(9, 10)),
            ),
        )

        val result = subject.query(
            ArtifactQueryRequest(
                keyword = "石",
                chapterRange = ArtifactChapterRange(fromChapter = 1, toChapter = 3),
            ),
        )

        val hits = (result as ArtifactQueryResult.Found).hits
        assertEquals(1, hits.size)
        assertEquals("r1", hits.first().id)
    }

    @Test
    fun `limit truncates hit list to requested cap`() {
        // 上限截断：命中数超上限时清单截到上限条数，不丢上限内的排序稳定性。
        val subject = port(
            listOf(
                record(id = "b1", primaryName = "贾宝玉"),
                record(id = "b2", primaryName = "薛宝钗"),
                record(id = "b3", primaryName = "薛宝琴"),
            ),
        )

        val result = subject.query(ArtifactQueryRequest(keyword = "宝", limit = 2))

        val hits = (result as ArtifactQueryResult.Found).hits
        assertEquals(2, hits.size)
        assertTrue(hits.all { it.primaryName.contains("宝") })
    }

    @Test
    fun `no match falls to NoHit carrying query and reason`() {
        // 无命中：数据源就绪、参数合法，但全库无条目对上；NoHit 必须回传原请求且原因非空。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉")),
        )

        val request = ArtifactQueryRequest(keyword = "不存在的名物词")
        val result = subject.query(request)

        assertEquals(true, result is ArtifactQueryResult.NoHit)
        val noHit = result as ArtifactQueryResult.NoHit
        assertEquals(request, noHit.query)
        assertTrue(noHit.reason.isNotEmpty())
    }

    @Test
    fun `data source not ready falls to Unavailable`() {
        // 数据源未就绪：ready=false 时不扫库、不校验参数，一律落 Unavailable。
        val subject = port(
            records = listOf(record(id = "p1", primaryName = "林黛玉")),
            ready = false,
        )

        val result = subject.query(ArtifactQueryRequest(keyword = "林"))

        assertEquals(true, result is ArtifactQueryResult.Unavailable)
        assertTrue((result as ArtifactQueryResult.Unavailable).reason.isNotEmpty())
    }

    @Test
    fun `blank keyword rejected as InsufficientData`() {
        // 关键字空白：trim 后为空串直接拒绝，不拿空串匹配全库。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉")),
        )

        val result = subject.query(ArtifactQueryRequest(keyword = "   "))

        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        assertTrue((result as ArtifactQueryResult.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `zero limit rejected as InsufficientData`() {
        // 上限 0：没有可承载任何命中的语义，属参数错误，显式拒绝。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉")),
        )

        val result = subject.query(ArtifactQueryRequest(keyword = "林", limit = 0))

        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        val reason = (result as ArtifactQueryResult.InsufficientData).reason
        assertTrue(reason.contains("≥1"))
    }

    @Test
    fun `unknown category rejected as InsufficientData`() {
        // 类目未知：请求类目不在已知类目集内，显式拒绝，不静默归默认类目。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉")),
        )

        val result = subject.query(
            ArtifactQueryRequest(keyword = "林", categories = setOf("虚构类目")),
        )

        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        val reason = (result as ArtifactQueryResult.InsufficientData).reason
        assertTrue(reason.contains("虚构类目"))
    }

    @Test
    fun `reversed chapter range rejected as InsufficientData`() {
        // 章范围倒序：起章晚于止章属非法闭区间，显式拒绝。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉", chapters = setOf(3))),
        )

        val result = subject.query(
            ArtifactQueryRequest(
                keyword = "林",
                chapterRange = ArtifactChapterRange(fromChapter = 5, toChapter = 2),
            ),
        )

        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        assertTrue((result as ArtifactQueryResult.InsufficientData).reason.contains("倒序"))
    }

    @Test
    fun `repeated identical query yields deterministic ordered hits`() {
        // 确定性：同一快照两次查询，多命中场景下 id 序列逐字一致；不依赖哈希序 / 调用序。
        val subject = port(
            listOf(
                record(id = "d3", primaryName = "惜春"),
                record(id = "d1", primaryName = "迎春"),
                record(id = "d2", primaryName = "探春"),
            ),
        )

        val first = subject.query(ArtifactQueryRequest(keyword = "春"))
        val second = subject.query(ArtifactQueryRequest(keyword = "春"))

        val firstHits = (first as ArtifactQueryResult.Found).hits
        val secondHits = (second as ArtifactQueryResult.Found).hits
        assertEquals(3, firstHits.size)
        assertEquals(firstHits.map { it.id }, secondHits.map { it.id })
        assertEquals(firstHits.map { it.primaryName }, secondHits.map { it.primaryName })
    }

    @Test
    fun `alias excluded when include aliases disabled`() {
        // 别名开关关闭：正名不中、别名命中也不计入，落 NoHit 而不是兜底放别名。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉", aliases = listOf("颦颦"))),
        )

        val result = subject.query(
            ArtifactQueryRequest(keyword = "颦", includeAliases = false),
        )

        assertEquals(true, result is ArtifactQueryResult.NoHit)
    }

    @Test
    fun `limit above hard cap rejected as InsufficientData`() {
        // 上限超界：超过 [MAX_QUERY_LIMIT] 属上层未先截断，显式拒绝而不是实现层硬砍。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉")),
        )

        val result = subject.query(
            ArtifactQueryRequest(keyword = "林", limit = MAX_QUERY_LIMIT + 1),
        )

        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        assertTrue((result as ArtifactQueryResult.InsufficientData).reason.contains("上界"))
    }

    @Test
    fun `empty inventory rejected as InsufficientData rather than NoHit`() {
        // 库存为空：数据源就绪但零条目，属数据不足；与有库无命中的 NoHit 显式区分。
        val subject = port(records = emptyList())

        val result = subject.query(ArtifactQueryRequest(keyword = "林"))

        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        assertTrue((result as ArtifactQueryResult.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `negative chapter number rejected as InsufficientData`() {
        // 负章号：章序号必须 ≥1；0 / 负数属非法闭区间端点，显式拒绝。
        val subject = port(
            listOf(record(id = "p1", primaryName = "林黛玉", chapters = setOf(1))),
        )

        val result = subject.query(
            ArtifactQueryRequest(
                keyword = "林",
                chapterRange = ArtifactChapterRange(fromChapter = 0, toChapter = 3),
            ),
        )

        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        assertTrue((result as ArtifactQueryResult.InsufficientData).reason.contains("≥1"))
    }

    @Test
    fun `ready probe reflects injected ready flag`() {
        // 就绪探测：端口对外暴露数据源是否就绪；断库态探测返回 false，供上层先走待补分支。
        val down = port(records = listOf(record(id = "p1", primaryName = "林黛玉")), ready = false)
        val up = port(records = listOf(record(id = "p1", primaryName = "林黛玉")))

        assertFalse(down.isDataSourceReady())
        assertEquals(true, up.isDataSourceReady())
    }
}
