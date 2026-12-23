package io.legado.app.core.book.catalog

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书目元数据内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：单书取到、同 id 多版本合并不覆盖、多语种进列表、畸形行跳过不抛、
 * 缺件空目录并记降级、朝代 / 类别 / 作者筛选条数正确、检索归一后命中、分组合计等于总数。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class BookCatalogKernelTest {

    /** 主表夹具：甲乙丙三部；甲同 id 第二行补异文版本且作者留空（验不覆盖）；两行坏行。 */
    private val catalogTsv = """
        file	bytes	chars	lines	sha256	title	author	底本(版本)	许可	来源	status
        甲.txt	10	20	3	sha1	甲书	清佚名	底本甲	公版	殆知阁 sparse 克隆 · 集藏/小说/甲.txt · https://example.com/a	已核
        乙.txt	10	20	3	sha2	乙书	明罗贯中	底本乙	公版	殆知阁 sparse 克隆 · 集藏/演义/乙.txt · https://example.com/b	待核
        丙.txt	10	20	3	sha3	The Tempest	Shakespeare	底本丙	公版	Project Gutenberg etext · https://example.com/c	已核
        甲.txt	11	21	4	sha4	甲书		底本甲·异文本	公版	殆知阁 sparse 克隆 · 集藏/小说/甲.txt · https://example.com/a	已核
        坏行.txt	只有两列
        	10	20	3	sha5	空名书	待核	底本	公版	待核	待核
    """.trimIndent()

    /** 语种夹具：甲双语种，丙单语种。 */
    private val languageTsv = """
        file	language	cjk_ratio	依据
        甲.txt	cn	0.9	夹具
        甲.txt	en	0.1	夹具
        丙.txt	en	0.0	夹具
    """.trimIndent()

    /** 骨架夹具：只入账乙书；hasSkeleton 按书名命中。 */
    private val skeletonTsv = """
        book	volume_no	volume_title	start_line	end_line	char_count	note
        乙书	1	卷一	1	10	100	夹具
    """.trimIndent()

    private fun buildCatalog(
        catalog: String? = catalogTsv,
        language: String? = languageTsv,
        skeleton: String? = skeletonTsv,
        log: DegradationLog? = null,
    ): BookCatalog = BookCatalog.build(
        load = { path ->
            val text = when (path) {
                BookCatalog.CATALOG_PATH -> catalog
                BookCatalog.LANGUAGE_PATH -> language
                BookCatalog.SKELETON_PATH -> skeleton
                else -> null
            }
            text?.lineSequence()
        },
        log = log,
    )

    /** ① 单书取到：id / 书名 / 朝代 / 作者 / 类别 / 子类别 / 链接 / 骨架标记逐字段回源一致。 */
    @Test
    fun `single book resolves every field`() {
        val meta = buildCatalog().byId("乙.txt")
        assertNotNull(meta)
        meta!!
        assertEquals("乙书", meta.title)
        assertEquals("明", meta.dynasty)
        assertEquals("罗贯中", meta.author)
        assertEquals("演义", meta.category)
        assertEquals("集藏", meta.subCategory)
        assertEquals("https://example.com/b", meta.sourceUrl)
        assertTrue(meta.hasSkeleton)
        assertFalse(buildCatalog().byId("甲.txt")!!.hasSkeleton)
    }

    /** ② 同 id 多版本合并：版本进列表去重，首条非空作者不被空行覆盖。 */
    @Test
    fun `same id editions merge without overwrite`() {
        val meta = buildCatalog().byId("甲.txt")!!
        assertEquals(listOf("底本甲", "底本甲·异文本"), meta.editions)
        assertEquals("底本甲", meta.edition)
        // KDoc：author 为去掉朝代前缀后的余部，朝代 清 单列在 dynasty 字段。
        assertEquals("佚名", meta.author)
    }

    /** ③ 多语种合并：同 file 两行语种进列表，首现语种落单数字段。 */
    @Test
    fun `languages merge into list`() {
        val jia = buildCatalog().byId("甲.txt")!!
        assertEquals(listOf("cn", "en"), jia.languages)
        assertEquals("cn", jia.language)
        val bing = buildCatalog().byId("丙.txt")!!
        assertEquals(listOf("en"), bing.languages)
        assertEquals("en", bing.language)
    }

    /** ④ 畸形行跳过不抛：列数不足与 file 空行进计数，有效条目照常入账。 */
    @Test
    fun `malformed rows skipped without throwing`() {
        val catalog = buildCatalog()
        assertEquals(3, catalog.size())
        assertEquals(2, catalog.skipped)
    }

    /** ⑤ 缺件空目录：三表全缺时 size 为 0，缺件路径进 degraded 并写降级缓冲。 */
    @Test
    fun `missing assets yield empty catalog and record degradation`() {
        val log = DegradationLog()
        val catalog = buildCatalog(catalog = null, language = null, skeleton = null, log = log)
        assertEquals(0, catalog.size())
        assertTrue(catalog.degraded.contains(BookCatalog.CATALOG_PATH))
        assertTrue(catalog.degraded.contains(BookCatalog.LANGUAGE_PATH))
        assertTrue(catalog.degraded.contains(BookCatalog.SKELETON_PATH))
        assertTrue(log.size() >= 3)
    }

    /** ⑥ 筛选条数正确：朝代 / 类别 / 作者各归其桶，查无返空表。 */
    @Test
    fun `filters by dynasty category author count correctly`() {
        val query = BookQuery(buildCatalog())
        assertEquals(1, query.byDynasty("清").size)
        assertEquals(1, query.byDynasty("明").size)
        assertEquals(1, query.byCategory("小说").size)
        assertEquals(1, query.byCategory("演义").size)
        assertEquals(1, query.byAuthor("罗贯中").size)
        assertEquals(0, query.byAuthor("查无此人").size)
    }

    /** ⑦ 检索归一后命中：大写 / 全角折叠后，标题与作者包含匹配都能召回。 */
    @Test
    fun `search matches after full-width and case normalization`() {
        val query = BookQuery(buildCatalog())
        assertEquals(1, query.search("SHAKESPEARE").size)
        assertEquals(1, query.search("ｓｈａｋｅ").size)
        assertEquals(1, query.search("ｔｅｍｐｅｓｔ").size)
        assertEquals(0, query.search("查无关键词").size)
    }

    /** ⑧ 分组计数之和等于总数：未题字段落「未题」桶，分桶不漏条。 */
    @Test
    fun `group counts sum equals total`() {
        val catalog = buildCatalog()
        val groups = BookGroups(catalog)
        assertEquals(catalog.size(), groups.dynastyCounts().values.sum())
        assertEquals(catalog.size(), groups.categoryCounts().values.sum())
        assertTrue(groups.byDynasty().containsKey(BookGroups.UNLABELED))
    }

    /** ⑨ 统计按条数对账：不写百分比；朝代 / 类别种数只数非空去重值。 */
    @Test
    fun `stats count by record not percent`() {
        val stats = BookCatalogStats(buildCatalog())
        assertEquals(3, stats.total())
        assertEquals(3, stats.withAuthorCount())
        assertEquals("有作者 3 条 / 总 3 条", stats.authorRecordText())
        assertEquals(2, stats.dynastyCount())
        assertEquals(2, stats.categoryCount())
    }
}
