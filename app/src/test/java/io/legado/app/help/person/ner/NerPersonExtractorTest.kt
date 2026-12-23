package io.legado.app.help.person.ner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KNOW-NER-01 样章分层单测：30% / 10% / 3 次分层、现代文关系动词、空章节空态。
 * 纯 JVM，不读资产 / 不依赖 Context。
 */
class NerPersonExtractorTest {

    private fun chapter(title: String, body: String) = title to body

    @Test
    fun `主角出场占比超30%分层为lead配角超10%为supporting路人不进图`() {
        // 10 章：林黛玉 4 章（40% 主角）；贾宝玉 3 章 4 段命中（30% 配角，先越过 ≤3 次路人门槛再占比分档）；王二 1 段 1 次（路人）
        val chapters = buildList {
            add(chapter("第1回", "林黛玉独坐潇湘馆，贾宝玉来访叙话。"))
            add(chapter("第2回", "林黛玉与贾宝玉在园中同读西厢。"))
            add(chapter("第3回", "贾宝玉寻林黛玉，两人拌嘴又和好。\n贾宝玉临别又折回来，与林黛玉道别。"))
            add(chapter("第4回", "林黛玉伤春，潇湘馆内独坐垂泪。"))
            add(chapter("第5回", "王二在后门扫洒，王二又搬运杂物。"))
            repeat(5) { add(chapter("第${6 + it}回", "园中无事，众人各自歇息。")) }
        }

        val graph = NerPersonExtractor.extract(chapters, "样章")
        assertFalse(graph.isEmpty)

        val lin = graph.nodes.firstOrNull { it.name == "林黛玉" }
        val jia = graph.nodes.firstOrNull { it.name == "贾宝玉" }
        assertTrue("林黛玉应入图", lin != null)
        assertTrue("贾宝玉应入图", jia != null)
        assertEquals(NerTier.LEAD, lin!!.tier)
        assertEquals(NerTier.SUPPORTING, jia!!.tier)
        assertTrue(lin.ratio > NerPersonExtractor.LEAD_RATIO)
        assertTrue(jia.ratio > NerPersonExtractor.SUPPORTING_RATIO)
        assertTrue(jia.ratio <= NerPersonExtractor.LEAD_RATIO)

        assertFalse("≤3 次路人不进图", graph.nodes.any { it.name == "王二" })
    }

    @Test
    fun `现代文关系动词判爱慕`() {
        val chapters = listOf(
            chapter("第1回", "贾宝玉深爱林黛玉，百般呵护照顾。"),
            chapter("第2回", "贾宝玉劝慰林黛玉，两人和好。"),
            chapter("第3回", "贾宝玉牵挂林黛玉，日日往潇湘馆探望。"),
            chapter("第4回", "贾宝玉怜惜林黛玉，二人灯下对坐。"),
        )
        val graph = NerPersonExtractor.extract(chapters, "样章")

        val loveEdge = graph.edges.firstOrNull { it.relation == "爱慕" }
        assertTrue("同段「爱」应判爱慕", loveEdge != null)
    }

    @Test
    fun `关系动词词表覆盖规格列举的现代文关系`() {
        // 规格列举：爱/恨/杀/救/追/求婚/背叛/陷害/保护/照顾
        assertEquals("爱慕", NerRelationType.label("深爱"))
        assertEquals("仇怨", NerRelationType.label("恨之入骨"))
        assertEquals("敌对", NerRelationType.label("一棒打死"))
        assertEquals("救助", NerRelationType.label("搭救脱险"))
        assertEquals("追求", NerRelationType.label("苦苦追求"))
        assertEquals("求婚", NerRelationType.label("登门求婚"))
        assertEquals("背叛", NerRelationType.label("背叛故主"))
        assertEquals("陷害", NerRelationType.label("陷害忠良"))
        assertEquals("保护", NerRelationType.label("保护幼主"))
        assertEquals("照顾", NerRelationType.label("悉心照顾"))
        assertTrue(NerRelationType.isHostile(NerRelationType.label("杀死")))
    }

    @Test
    fun `无人物章节回落空态卡不崩`() {
        val chapters = listOf(
            chapter("第1回", "风雨敲窗，满院竹影婆娑，无人言语。"),
            chapter("第2回", "落花流水，春去无声。"),
        )
        val graph = NerPersonExtractor.extract(chapters, "样章")
        assertTrue(graph.isEmpty)
        assertEquals("本章未识别到人物", graph.emptyMessage)
        assertTrue(graph.nodes.isEmpty())
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun `空章节列表回落空态`() {
        val graph = NerPersonExtractor.extract(emptyList(), "无书")
        assertTrue(graph.isEmpty)
        assertTrue(graph.nodes.isEmpty())
    }

    @Test
    fun `legacy 图谱出口与古籍链路共用结构`() {
        val chapters = listOf(
            chapter("第1回", "林黛玉独坐，贾宝玉来访。"),
            chapter("第2回", "林黛玉伤春，贾宝玉劝慰。"),
        )
        val graph = NerPersonExtractor.extract(chapters, "样章")
        val legacy = graph.toLegacyGraph()
        assertEquals("样章", legacy.source)
        assertEquals(graph.nodes.size, legacy.nodes.size)
        assertEquals(graph.edges.size, legacy.edges.size)
    }
}
