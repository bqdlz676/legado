package io.legado.app.core.astro.deity

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 神祇谱系检索单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 覆盖：①单神取到；②父 / 子双向可查；③未知关系类型归 other 并计数；④kinOf 限深 2 且环不栈溢；
 * ⑤按星官反查；⑥无星位返空不编造；⑦畸形行跳过不抛；⑧统计与输入一致；另补检索与缺件降级留痕。
 * 每条用例标注「改坏哪条规则会红」。
 */
class DeityIndexTest {

    private val deityPath = DeityIndex.DEITY_PATH
    private val relationPath = DeityIndex.RELATION_PATH

    /** 内存假源：按 relPath 给行序列；未登记路径返 null，模拟缺表。 */
    private fun loader(rows: Map<String, List<String>>): (String) -> Sequence<String> =
        { path -> rows[path]?.asSequence() }

    private fun baseDeityRows(vararg extra: String): List<String> = listOf(
        "# id\tname\talias\tpantheon\trank\tdomain\toffice\tsource_book\tsource_line\tnote",
        "d-zhu\t黄帝\t轩辕\t上古\t中央土正\t月令五方帝\t中央之帝\t吕氏春秋.txt\t285\t注",
        "d-shao\t少皥\t\t上古\t\t月令五方帝\t西方之帝\t吕氏春秋.txt\t315\t注",
        "d-gou\t句芒\t\t上古\t\t月令五方佐\t木神\t吕氏春秋.txt\t155\t注",
        "d-yan\t炎帝\t\t上古\t\t月令五方帝\t南方之帝\t吕氏春秋.txt\t229\t注",
        "d-yi\t羿\t\t上古\t\t淮南古神\t善射之神\t淮南子.txt\t113\t注",
        "d-heng\t恒娥\t\t上古\t\t淮南古神\t月神\t淮南子.txt\t113\t注",
        "d-a\t甲神\t\t小说\t\t封神正神\t甲部正神\t封神演义.txt\t5458\t注",
        "d-b\t乙神\t\t小说\t\t封神正神\t乙部正神\t封神演义.txt\t5458\t注",
        "d-c\t丙神\t\t小说\t\t封神正神\t丙部正神\t封神演义.txt\t5458\t注",
        "d-d\t丁神\t\t小说\t\t封神正神\t丁部正神\t封神演义.txt\t5458\t注",
    ) + extra.toList()

    private fun baseRelationRows(vararg extra: String): List<String> = listOf(
        "# from_id\trelation\tto_id\tsource_book\tsource_line",
        "d-gou\t主从\td-zhu\t礼记.txt\t875",
        "d-yi\t配偶\td-heng\t淮南子.txt\t113",
        "d-a\t亲族\td-b\t封神演义.txt\t5476",
        "d-zhu\t敌对\td-yan\t淮南子.txt\t38",
        "d-b\t主从\td-c\t礼记.txt\t875",
        "d-c\t主从\td-d\t礼记.txt\t875",
        "d-shao\t同门\td-zhu\t礼记.txt\t100",
    ) + extra.toList()

    private fun buildIndex(
        deities: List<String> = baseDeityRows(),
        relations: List<String> = baseRelationRows(),
    ): DeityIndex = DeityIndex.build(loader(mapOf(deityPath to deities, relationPath to relations)))

    // ---- ① 单神取到 ----

    /** 主表一行：名 / 别名 / 位阶 / 司职 / 锚点都要落进条目；改坏列序映射会红。 */
    @Test
    fun singleDeityFieldsTaken() {
        val index = buildIndex()
        val deity = index.deity("d-zhu")
        assertNotNull(deity)
        assertEquals("黄帝", deity!!.name)
        assertEquals("轩辕", deity.alias)
        assertEquals("中央土正", deity.rank)
        assertEquals("中央之帝", deity.domain)
        assertEquals("吕氏春秋.txt:285", deity.source)
        assertNull(deity.asterismId)
    }

    // ---- ② 父 / 子双向可查 ----

    /** 主从边：句芒从属黄帝；parentsOf(句芒)=[黄帝]，childrenOf(黄帝)=[句芒]，反向必须都通。 */
    @Test
    fun parentChildBidirectional() {
        val index = buildIndex()
        val graph = DeityGraph(index.edges())
        assertEquals(listOf("d-zhu"), graph.parentsOf("d-gou"))
        assertEquals(listOf("d-gou"), graph.childrenOf("d-zhu"))
    }

    // ---- ③ 未知关系类型归 other 并计数 ----

    /** 敌对、同门不在白名单：边保留、类别 OTHER，other 计数 2；归类改白名单会红。 */
    @Test
    fun unknownRelationFallsIntoOtherAndCounted() {
        val index = buildIndex()
        val otherEdges = index.edges().filter { it.category == RelationCategory.OTHER }
        assertEquals(2, otherEdges.size)
        assertTrue(otherEdges.all { it.relation == "敌对" || it.relation == "同门" })
        assertEquals(2, index.otherRelationCount())
    }

    // ---- ④ kinOf 限深 2 且环不栈溢 ----

    /**
     * 链条 a-亲族-b-主从-c-主从-d：kinOf(a) 两代内到 b、c，不到第三代 d；
     * 羿 ↔ 恒娥配偶成环，遍历须 visited 收口，不栈溢不死循环。改深上限或去 visited 会红 / 崩。
     */
    @Test
    fun kinOfBoundedDepthAndCycleSafe() {
        val index = buildIndex()
        val graph = DeityGraph(index.edges())

        val kinOfA = graph.kinOf("d-a")
        assertTrue(kinOfA.contains("d-b"))
        assertTrue(kinOfA.contains("d-c"))
        assertFalse(kinOfA.contains("d-d"))

        // 配偶双向边天然成环；这里连跑两轮，验证重复访问被 visited 挡住。
        repeat(2) {
            val kinOfYi = graph.kinOf("d-yi")
            assertEquals(listOf("d-heng"), kinOfYi)
        }
    }

    // ---- ⑤ 按星官反查 ----

    /** 条目带 asterism_id：byAsterism 反查到该条目，asterismOf 回指星官键；双向通。 */
    @Test
    fun asterismLookupBothDirections() {
        // 条目带 asterism_id：byAsterism 反查到该条目，asterismOf 回指星官键；双向通。
        val header = "# id\tname\talias\tpantheon\trank\tdomain\toffice\tsource_book\tsource_line\tasterism_id\tnote"
        val header = "# id\tname\talias\tpantheon\trank\tdomain\toffice\tsource_book\tsource_line\tasterism_id\tnote"
        val seeded = DeityIndex.build(
            loader(
                mapOf(
                    deityPath to listOf(
                        header,
                        "d-zhu\t黄帝\t轩辕\t上古\t中央土正\t月令五方帝\t中央之帝\t吕氏春秋.txt\t285\tjiao\t注",
                    ),
                    relationPath to emptyList(),
                ),
            ),
        )
        val seededAsterism = DeityAsterism(seeded.deities())
        assertEquals(listOf("d-zhu"), seededAsterism.byAsterism("jiao").map { it.id })
        assertEquals("jiao", seededAsterism.asterismOf("d-zhu"))
    }

    // ---- ⑥ 无星位返空不编造 ----

    /** 主表无星官列：任何星官反查返空表，神祇未对应返 null；不据名猜配。 */
    @Test
    fun missingAsterismReturnsEmptyNoFabrication() {
        val index = buildIndex()
        val asterism = DeityAsterism(index.deities())
        assertTrue(asterism.byAsterism("jiao").isEmpty())
        assertTrue(asterism.byAsterism("ziwei").isEmpty())
        assertNull(asterism.asterismOf("d-zhu"))
    }

    // ---- ⑦ 畸形行跳过不抛 ----

    /** 缺列、空名、关系端点悬空三类坏行：构建不抛，skipped 入账，有效行不受影响。 */
    @Test
    fun malformedRowsSkippedWithoutThrow() {
        val deities = baseDeityRows(
            "bad-row\t只给两列\t缺后续",            // 列数不符
            "\t无名\t上古\t\t\t\t\t书.txt\t1\t注", // 空名
        )
        val relations = baseRelationRows(
            "d-ghost\t主从\td-zhu\t礼记.txt\t1",   // 端点悬空
        )
        val index = buildIndex(deities = deities, relations = relations)
        assertEquals(10, index.deities().size)
        assertEquals(3, index.skipped)
    }

    // ---- ⑧ 统计与输入一致 ----

    /** 手数 fixture：10 条目、7 关系边、other 2、星位对应 0；统计逐项对齐。 */
    @Test
    fun statsMatchInput() {
        val index = buildIndex()
        val stats = DeityStats.compute(index)
        assertEquals(10, stats.total)
        assertEquals(0, stats.asterismBound)
        assertEquals(7, stats.relationEdges)
        assertEquals(2, stats.otherRelations)
    }

    // ---- 补：检索命中名 / 别名 / 司职三字段 ----

    /** 别名命中「轩辕」，司职命中「木神」；空词返空表，不联想。 */
    @Test
    fun searchHitsNameAliasDuty() {
        val index = buildIndex()
        val search = DeitySearch(index.deities())
        assertEquals(listOf("d-zhu"), search.search("轩辕").map { it.id })
        assertEquals(listOf("d-gou"), search.search("木神").map { it.id })
        assertTrue(search.search("").isEmpty())
    }

    // ---- 补：缺件空索引且记降级日志 ----

    /** reader 对两表都返 null：索引为空、degraded 入账，DegradationLog 留痕，不抛。 */
    @Test
    fun missingFilesEmptyIndexAndLogged() {
        val log = DegradationLog()
        val index = DeityIndex.build({ null }, log)
        assertTrue(index.deities().isEmpty())
        assertTrue(index.edges().isEmpty())
        assertEquals(2, index.degraded.size)
        assertTrue(log.snapshot().isNotEmpty())
    }
}
