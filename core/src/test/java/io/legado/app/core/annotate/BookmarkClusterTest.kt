package io.legado.app.core.annotate

import io.legado.app.core.annotate.BookmarkCluster.BookmarkEntry
import io.legado.app.core.annotate.BookmarkCluster.ClusterOutcome.Ambiguous
import io.legado.app.core.annotate.BookmarkCluster.ClusterOutcome.Clustered
import io.legado.app.core.annotate.BookmarkCluster.ClusterOutcome.InsufficientData
import io.legado.app.core.annotate.BookmarkCluster.ClusterOutcome.Merged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookmarkCluster] 书签语义分组与聚类单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同章 / 相邻章邻近、时间窗内邻近、名字公共子串相似、三维并查集
 * 传递合并、代表名取最长公共词、同名跨章分列标歧义、超上限合并最小簇不丢条目；空列表 /
 * 章序负 / 时间负 / 时间戳重复 / 上限非正 / 名称全空落数据不足。每条用例标注「改坏哪条生产
 * 规则会让它红」。
 */
class BookmarkClusterTest {

    /** 远离时间窗的时间戳：默认夹具时间差必须拉开，避免误入时间邻近维度。 */
    private val farTime: Long = 10_000_000L

    /** 夹具快捷构造书签；默认章 0、时间 1000，便于逐条覆盖章节 / 时间 / 名字字段。 */
    private fun entry(
        id: String,
        chapterIndex: Int = 0,
        timestamp: Long = 1_000L,
        name: String = "书签 $id",
    ): BookmarkEntry = BookmarkEntry(
        id = id,
        chapterIndex = chapterIndex,
        timestamp = timestamp,
        name = name,
    )

    @Test
    fun `同章书签经章节邻近聚成一簇`() {
        // 红点：章节邻近判据失效，两条会被拆成两簇，簇数 / 成员断言会红。
        val bookmarks = listOf(
            entry("a1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("a2", chapterIndex = 0, timestamp = farTime, name = "石上流"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        assertEquals(1, outcome.clusters.size)
        assertEquals(2, outcome.clusters.first().memberCount)
    }

    @Test
    fun `相邻两章书签经章节邻近聚成一簇`() {
        // 红点：邻近距离阈值被改成 0 或更大，0 章与 1 章会被拆开，簇数断言会红。
        val bookmarks = listOf(
            entry("b1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("b2", chapterIndex = 1, timestamp = farTime, name = "石上流"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        assertEquals(1, outcome.clusters.size)
        assertEquals(setOf("b1", "b2"), outcome.clusters.first().members.map { it.id }.toSet())
    }

    @Test
    fun `相隔两章且时间名字皆远的书签各自成簇`() {
        // 反向对照：章节差 ≥2、时间出窗、名字无公共词，不得并入；拆不开即邻近判据过宽。
        val bookmarks = listOf(
            entry("c1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("c2", chapterIndex = 3, timestamp = farTime, name = "石上流"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        assertEquals(2, outcome.clusters.size)
    }

    @Test
    fun `时间窗内书签经时间邻近聚成一簇`() {
        // 红点：时间窗判据失效，跨章近时刻两条会被拆成两簇。
        val bookmarks = listOf(
            entry("d1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("d2", chapterIndex = 5, timestamp = 2_000L, name = "石上流"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        assertEquals(1, outcome.clusters.size)
        assertEquals(2, outcome.clusters.first().memberCount)
    }

    @Test
    fun `名字共享关键词经相似维度聚成一簇`() {
        // 红点：公共子串判据失效，跨章跨时刻两条会被拆成两簇。
        val bookmarks = listOf(
            entry("e1", chapterIndex = 0, timestamp = 1_000L, name = "落花时节"),
            entry("e2", chapterIndex = 5, timestamp = farTime, name = "落花人独立"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        assertEquals(1, outcome.clusters.size)
        assertEquals("落花", outcome.clusters.first().representative)
    }

    @Test
    fun `三维任一重合沿并查集传递并入同一簇`() {
        // 红点：连通只比直接两两关系、不做传递闭包，链条会断成两簇以上。
        val bookmarks = listOf(
            entry("f1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("f2", chapterIndex = 1, timestamp = farTime, name = "石上流"),
            entry("f3", chapterIndex = 8, timestamp = farTime + 1_000L, name = "落花人独立"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        assertEquals(1, outcome.clusters.size)
        assertEquals(3, outcome.clusters.first().memberCount)
    }

    @Test
    fun `代表名取簇内最长公共词`() {
        // 红点：代表名回首条整名而非公共词，或公共词取成单字，代表名断言会红。
        val bookmarks = listOf(
            entry("g1", chapterIndex = 0, timestamp = 1_000L, name = "落花时节又逢君"),
            entry("g2", chapterIndex = 0, timestamp = 2_000L, name = "落花人独立"),
            entry("g3", chapterIndex = 0, timestamp = 3_000L, name = "落花满径"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        assertEquals("落花", outcome.clusters.first().representative)
    }

    @Test
    fun `同名不同章分列成簇并标记歧义`() {
        // 红点：同名跨章被名字维度硬并成一簇，或歧义标记 / 冲突清单缺失，类型与断言会红。
        val bookmarks = listOf(
            entry("h1", chapterIndex = 0, timestamp = 1_000L, name = "旧梦"),
            entry("h2", chapterIndex = 5, timestamp = farTime, name = "旧梦"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Ambiguous
        assertEquals(2, outcome.clusters.size)
        assertTrue(outcome.clusters.all { it.ambiguous })
        assertEquals(1, outcome.conflicts.size)
        assertEquals("旧梦", outcome.conflicts.first().name)
        assertEquals(listOf(0, 5), outcome.conflicts.first().chapters)
    }

    @Test
    fun `簇数超上限反复合并最小簇且成员不丢`() {
        // 红点：超限时丢条目、合并非最小簇，或合并后成员数对不上，条数 / 记录断言会红。
        val bookmarks = listOf(
            entry("i1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("i2", chapterIndex = 2, timestamp = farTime, name = "石上流"),
            entry("i3", chapterIndex = 4, timestamp = 2 * farTime, name = "明月光"),
            entry("i4", chapterIndex = 6, timestamp = 3 * farTime, name = "清风来"),
            entry("i5", chapterIndex = 8, timestamp = 4 * farTime, name = "星子稀"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks, maxClusters = 2) as Merged
        assertEquals(2, outcome.clusters.size)
        assertEquals(3, outcome.merged.size)
        val flatIds = outcome.clusters.flatMap { it.members }.map { it.id }.toSet()
        assertEquals(bookmarks.map { it.id }.toSet(), flatIds)
        assertEquals(5, flatIds.size)
    }

    @Test
    fun `书签列表为空返回数据不足`() {
        // 红点：空列表被兜成空簇或空结果，类型断言会红。
        val outcome = BookmarkCluster.cluster(emptyList())
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.contains("书签列表为空"))
    }

    @Test
    fun `章节序号为负拒绝并给出原因`() {
        // 红点：负章序被当成 0 参与聚类，类型 / 原因断言会红。
        val bookmarks = listOf(
            entry("j1", chapterIndex = -1, timestamp = 1_000L, name = "松间照"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks)
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.contains("章节序号为负"))
    }

    @Test
    fun `簇上限为零拒绝并给出原因`() {
        // 红点：上限非正被兜成默认上限，类型 / 原因断言会红。
        val bookmarks = listOf(entry("k1", name = "松间照"))
        val outcome = BookmarkCluster.cluster(bookmarks, maxClusters = 0)
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.contains("簇上限"))
    }

    @Test
    fun `同一输入乱序两次聚类结果确定一致`() {
        // 红点：簇次序或成员次序依赖输入顺序，反转后代表名 / 成员清单断言会红。
        val bookmarks = listOf(
            entry("l1", chapterIndex = 0, timestamp = 1_000L, name = "落花时节"),
            entry("l2", chapterIndex = 5, timestamp = farTime, name = "落花人独立"),
            entry("l3", chapterIndex = 2, timestamp = 2_000L, name = "松间照"),
        )
        val first = BookmarkCluster.cluster(bookmarks) as Clustered
        val second = BookmarkCluster.cluster(bookmarks.reversed()) as Clustered
        assertEquals(
            first.clusters.map { it.representative to it.members.map { m -> m.id } },
            second.clusters.map { it.representative to it.members.map { m -> m.id } },
        )
    }

    @Test
    fun `成簇成员不重不漏与输入逐条对应`() {
        // 红点：成员被去重丢弃或重复挂进多簇，集合 / 条数断言会红。
        val bookmarks = listOf(
            entry("m1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("m2", chapterIndex = 1, timestamp = farTime, name = "石上流"),
            entry("m3", chapterIndex = 4, timestamp = 2_000L, name = "明月光"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks) as Clustered
        val flat = outcome.clusters.flatMap { it.members }
        assertEquals(bookmarks.size, flat.size)
        assertEquals(bookmarks.map { it.id }.toSet(), flat.map { it.id }.toSet())
    }

    @Test
    fun `全部书签名称为空拒绝并给出原因`() {
        // 红点：空白名被兜成「未命名」参与相似匹配，类型 / 原因断言会红。
        val bookmarks = listOf(
            entry("n1", name = "   "),
            entry("n2", name = ""),
        )
        val outcome = BookmarkCluster.cluster(bookmarks)
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.contains("名称为空"))
    }

    @Test
    fun `时间戳重复拒绝并给出原因`() {
        // 红点：同刻书签被静默并列或按名字 / 章节硬并，类型 / 原因断言会红。
        val bookmarks = listOf(
            entry("o1", chapterIndex = 0, timestamp = 1_000L, name = "松间照"),
            entry("o2", chapterIndex = 2, timestamp = 1_000L, name = "石上流"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks)
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.contains("时间戳 1000 重复"))
    }

    @Test
    fun `时间戳为负拒绝并给出原因`() {
        // 红点：负时间被当成 0 参与时间邻近，类型 / 原因断言会红。
        val bookmarks = listOf(
            entry("p1", chapterIndex = 0, timestamp = -1L, name = "松间照"),
        )
        val outcome = BookmarkCluster.cluster(bookmarks)
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.contains("时间戳为负"))
    }
}
