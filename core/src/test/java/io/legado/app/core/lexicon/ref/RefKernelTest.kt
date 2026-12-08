package io.legado.app.core.lexicon.ref

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 典章 / 类书检索内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：两域分账不串桶、分类桶与按书桶互为一致、锚端点精确命中、
 * 标题 / 引文双路包含、坏行只计数不抛、单域缺件不拖垮另一域、台账缺件跳过不抛、
 * 统计与输入手算一致。每条用例标注「改坏哪条规则会让它红」。
 */
class RefKernelTest {

    /** 典章夹具：通典三条、文献通考一条；第三条引文空。 */
    private val dianzhangText = """
        book	division	subject	title	line	head
        通典	食货典	食货二	田制下	38	北齐给授田令
        通典	食货典	食货七	丁中	192	历代盛衰户口
        通典	吉礼	卷四	祀圜丘	50	
        文献通考	田赋考	卷一	屯田	120	管子曰粟行三百里
    """.trimIndent()

    /** 类书夹具：太平御览两条、艺文类聚一条。 */
    private val leishuText = """
        # book	volume	section	title	line	head
        太平御览	卷一	天部一	元气	1008	三五历记曰未有天地
        太平御览	卷一	天部一	太易	1037	老子曰有物混成
        艺文类聚	卷二	岁时部	初学	900	类聚引文一条
    """.trimIndent()

    /** 台账夹具：注释行 + 表头行 + 两条未解。 */
    private val ledgerText = """
        # dianzhang 域未解台账（对账生成）
        id	domain	subject	missingFields
        dz-1	dianzhang	候选题名甲	题名空
        dz-2	dianzhang	候选题名乙	锚点错位
    """.trimIndent()

    /** 按路径给行序列；null 表示缺件。 */
    private fun reader(
        dz: String? = dianzhangText,
        ls: String? = leishuText,
        ledger: String? = ledgerText,
    ): (String) -> Sequence<String>? = { path ->
        when (path) {
            RefIndex.DIANZHANG_PATH -> dz?.lineSequence()
            RefIndex.LEISHU_PATH -> ls?.lineSequence()
            RefCoverage.DIANZHANG_LEDGER_PATH, RefCoverage.LEISHU_LEDGER_PATH -> ledger?.lineSequence()
            else -> null
        }
    }

    private fun buildIndex(dz: String? = dianzhangText, ls: String? = leishuText) =
        RefIndex.build(reader(dz = dz, ls = ls))

    /** ① 两域互不串：典章条目不进类书桶，类书条目不进典章桶，书名互不相混。 */
    @Test
    fun `two domains do not cross buckets`() {
        val index = buildIndex()
        assertTrue(index.byBook(RefDomain.DIANZHANG, "通典").all { it.domain == RefDomain.DIANZHANG })
        assertTrue(index.byBook(RefDomain.LEISHU, "太平御览").all { it.domain == RefDomain.LEISHU })
        assertFalse(index.entries(RefDomain.DIANZHANG).any { it.book == "太平御览" })
        assertFalse(index.entries(RefDomain.LEISHU).any { it.book == "通典" })
    }

    /** ② 分类索引与按书索引一致：分类桶条目必归属其书，按书桶带分类条目必落在对应分类桶。 */
    @Test
    fun `category index agrees with book index`() {
        val index = buildIndex()
        RefDomain.values().forEach { domain ->
            index.categories(domain).forEach { category ->
                index.byCategory(domain, category).forEach { entry ->
                    assertTrue(index.byBook(domain, entry.book).contains(entry))
                }
            }
            index.entries(domain).filter { it.category != null }.forEach { entry ->
                assertTrue(index.byCategory(domain, entry.category!!).contains(entry))
            }
        }
    }

    /** ③ at 端点命中：同书同行精确取条；邻行 / 邻书不串，空命中返空表。 */
    @Test
    fun `at resolves exact book and line endpoint`() {
        val index = buildIndex()
        assertEquals("田制下", index.at(RefDomain.DIANZHANG, "通典", 38).single().title)
        assertTrue(index.at(RefDomain.DIANZHANG, "通典", 39).isEmpty())
        assertEquals(192, index.at(RefDomain.DIANZHANG, "通典", 192).single().line)
        assertEquals("元气", index.at(RefDomain.LEISHU, "太平御览", 1008).single().title)
        assertTrue(index.at(RefDomain.LEISHU, "太平御览", 1009).isEmpty())
        assertTrue(index.at(RefDomain.DIANZHANG, "太平御览", 1008).isEmpty())
    }

    /** ④ search 双路命中：关键词命中标题一条、命中引文另一条；无命中返空表。 */
    @Test
    fun `search matches both title and quote`() {
        val query = RefQuery.build(buildIndex())
        val titleHits = query.search(RefDomain.DIANZHANG, "田制")
        assertEquals(1, titleHits.size)
        assertEquals("田制下", titleHits.single().title)

        val quoteHits = query.search(RefDomain.DIANZHANG, "管子")
        assertEquals(1, quoteHits.size)
        assertEquals("屯田", quoteHits.single().title)

        assertTrue(query.search(RefDomain.LEISHU, "不存在的词").isEmpty())
    }

    /** ⑤ 畸形行跳过不抛：缺列 / 行号非整数 / 书名空 / 题名空四行进 skipped，有效行保留。 */
    @Test
    fun `malformed rows skipped and counted without throwing`() {
        val broken = """
            book	division	subject	title	line	head
            通典	食货典	食货九	缺列行	30
            通典	食货典	食货九	行号坏	abc	引文片段
            	食货典	食货九	书名空	40	引文片段
            通典	食货典	食货九		50	题名空
            通典	食货典	食货十	有效行	60	有效引文
        """.trimIndent()
        val index = RefIndex.build(reader(dz = broken))
        assertEquals(4, index.skipped)
        assertEquals(1, index.entryCount(RefDomain.DIANZHANG))
        assertEquals("有效行", index.entries(RefDomain.DIANZHANG).single().title)
    }

    /** ⑥ 单域缺件只降级该域：典章缺表落空索引并留痕，类书照常入账，互不拖累。 */
    @Test
    fun `missing one domain degrades only that domain`() {
        val log = DegradationLog()
        val index = RefIndex.build(reader(dz = null), log)
        assertEquals(0, index.entryCount(RefDomain.DIANZHANG))
        assertTrue(index.entryCount(RefDomain.LEISHU) > 0)
        assertEquals(listOf(RefIndex.DIANZHANG_PATH), index.degraded)
        assertEquals(1, log.size())
    }

    /** ⑦ 未解台账缺件跳过不抛：台账 null 时报告 ledgerPresent=false、未解记 0；在场时按行计数。 */
    @Test
    fun `missing unresolved ledger skips without throwing`() {
        val index = buildIndex()
        val absent = RefCoverage.evaluate(index) { _ -> null }
        absent.values.forEach { report ->
            assertFalse(report.ledgerPresent)
            assertEquals(0, report.unresolved)
        }

        val present = RefCoverage.evaluate(index, reader())
        assertEquals(2, present.getValue(RefDomain.DIANZHANG).unresolved)
        assertEquals(2, present.getValue(RefDomain.LEISHU).unresolved)
        assertTrue(present.getValue(RefDomain.DIANZHANG).ledgerPresent)
    }

    /** ⑧ 统计与输入一致：入账数、有分类数、有引文数、按书分布 Top N 全对手算。 */
    @Test
    fun `stats match hand counted input`() {
        val stats = RefStats.build(buildIndex())
        val dz = stats.getValue(RefDomain.DIANZHANG)
        assertEquals(4, dz.entryCount)
        assertEquals(4, dz.withCategory)
        assertEquals(3, dz.withQuote)
        assertEquals(listOf("通典" to 3, "文献通考" to 1), dz.byBook)

        val ls = stats.getValue(RefDomain.LEISHU)
        assertEquals(3, ls.entryCount)
        assertEquals(3, ls.withCategory)
        assertEquals(3, ls.withQuote)
        assertEquals(listOf("太平御览" to 2, "艺文类聚" to 1), ls.byBook)
    }

    /** ⑧b topN 非正时按书分布返空表，不抛异常。 */
    @Test
    fun `stats topN non positive yields empty by book`() {
        val stats = RefStats.build(buildIndex(), topN = 0)
        assertTrue(stats.values.all { it.byBook.isEmpty() })
    }
}
