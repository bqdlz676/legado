package io.legado.app.ui.tool.party

import io.legado.app.ui.card.SourceLicense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 党史专题模型单测（纯 JVM，不拉起 Compose / Android 运行时）。
 *
 * 覆盖三类：正例（可交付类别装配 READY、字段透传）、边界（空表 / 全空白名 / 未知类别）、
 * 非法（分支文本空白视同未推演、不可交付类别不开放推演）。样例为合成串，无语料种子依赖。
 */
class PartyTopicModelTest {

    private fun node(
        id: String = "chishui-1",
        order: Int = 1,
        name: String = "一渡赤水",
        branch: String? = null,
    ) = PartyCrossingNode(
        id = id,
        order = order,
        name = name,
        dateText = "1935-01-29",
        placeText = "土城浑溪口",
        decisionPoint = "决策要点",
        counterfactualBranch = branch,
        source = "synthetic-source",
        nonFactual = false,
        disclaimer = "推演非史实",
    )

    // ─────────────────────────── 正例 ───────────────────────────

    @Test
    fun `deliverable category with nodes resolves to ready`() {
        val model = PartyTopicModel.resolve(
            category = PartyTopicCategory.CHISHUI_COUNTERFACTUAL,
            nodes = listOf(node()),
            license = SourceLicense(sourceName = "synthetic-source"),
        )
        assertEquals(PartyTopicState.READY, model.state)
        assertTrue(model.ready)
        assertEquals(1, model.nodes.size)
        assertEquals("synthetic-source", model.license?.sourceName)
    }

    @Test
    fun `node fields pass through unchanged`() {
        val n = node(id = "chishui-2", order = 2, name = "二渡赤水", branch = "分支结论")
        val model = PartyTopicModel.resolve(PartyTopicCategory.CHISHUI_COUNTERFACTUAL, listOf(n), null)
        val out = model.nodes.first()
        assertEquals("chishui-2", out.id)
        assertEquals(2, out.order)
        assertEquals("二渡赤水", out.name)
        assertEquals("1935-01-29", out.dateText)
        assertEquals("土城浑溪口", out.placeText)
        assertEquals("决策要点", out.decisionPoint)
        assertEquals("分支结论", out.counterfactualBranch)
    }

    @Test
    fun `only chishui counterfactual category is deliverable`() {
        assertTrue(PartyTopicCategory.CHISHUI_COUNTERFACTUAL.deliverable)
        assertFalse(PartyTopicCategory.MARCH_TIMELINE.deliverable)
        assertFalse(PartyTopicCategory.BASE_AREAS.deliverable)
        assertFalse(PartyTopicCategory.MARCH_SEGMENTS.deliverable)
        assertFalse(PartyTopicCategory.KEY_MEETINGS.deliverable)
        assertFalse(PartyTopicCategory.PERSON_RELATIONS.deliverable)
        assertFalse(PartyTopicCategory.UNKNOWN.deliverable)
    }

    // ─────────────────────────── 边界：空数据 ───────────────────────────

    @Test
    fun `null node list resolves to empty state`() {
        val model = PartyTopicModel.resolve(PartyTopicCategory.CHISHUI_COUNTERFACTUAL, null, null)
        assertEquals(PartyTopicState.EMPTY, model.state)
        assertTrue(model.nodes.isEmpty())
        assertFalse(model.ready)
    }

    @Test
    fun `empty node list resolves to empty state`() {
        val model = PartyTopicModel.resolve(PartyTopicCategory.CHISHUI_COUNTERFACTUAL, emptyList(), null)
        assertEquals(PartyTopicState.EMPTY, model.state)
        assertTrue(model.nodes.isEmpty())
    }

    @Test
    fun `all blank name nodes resolve to empty state`() {
        val blank = listOf(node(name = "   "), node(id = "x2", name = ""))
        val model = PartyTopicModel.resolve(PartyTopicCategory.CHISHUI_COUNTERFACTUAL, blank, null)
        assertEquals(PartyTopicState.EMPTY, model.state)
        assertTrue(model.nodes.isEmpty())
    }

    @Test
    fun `blank name nodes are filtered but named nodes kept`() {
        val mixed = listOf(node(id = "keep", name = "一渡赤水"), node(id = "drop", name = "  "))
        val model = PartyTopicModel.resolve(PartyTopicCategory.CHISHUI_COUNTERFACTUAL, mixed, null)
        assertEquals(1, model.nodes.size)
        assertEquals("keep", model.nodes.first().id)
    }

    // ─────────────────────────── 边界：不可交付类别 ───────────────────────────

    @Test
    fun `non deliverable category resolves to degraded even with nodes`() {
        val model = PartyTopicModel.resolve(
            category = PartyTopicCategory.MARCH_TIMELINE,
            nodes = listOf(node()),
            license = null,
        )
        assertEquals(PartyTopicState.DEGRADED, model.state)
        assertFalse(model.ready)
        assertEquals(1, model.nodes.size)
    }

    @Test
    fun `unknown label resolves to unknown non deliverable category`() {
        val category = PartyTopicCategory.fromLabel("不存在的专题")
        assertEquals(PartyTopicCategory.UNKNOWN, category)
        assertFalse(category.deliverable)
    }

    @Test
    fun `fromLabel matches enum name ignoring case`() {
        assertEquals(
            PartyTopicCategory.CHISHUI_COUNTERFACTUAL,
            PartyTopicCategory.fromLabel("chishui_counterfactual"),
        )
    }

    @Test
    fun `fromLabel matches chinese label exactly`() {
        assertEquals(
            PartyTopicCategory.BASE_AREAS,
            PartyTopicCategory.fromLabel("根据地逐年多边形"),
        )
    }

    @Test
    fun `null and blank label resolve to unknown`() {
        assertEquals(PartyTopicCategory.UNKNOWN, PartyTopicCategory.fromLabel(null))
        assertEquals(PartyTopicCategory.UNKNOWN, PartyTopicCategory.fromLabel("   "))
    }

    // ─────────────────────────── 非法：分支口径 ───────────────────────────

    @Test
    fun `non blank branch counts as resolved counterfactual branch`() {
        val n = node(branch = "若土城增援提前到达")
        assertTrue(n.hasCounterfactualBranch)
    }

    @Test
    fun `null and blank branch treated as not resolved`() {
        assertFalse(node(branch = null).hasCounterfactualBranch)
        assertFalse(node(branch = "   ").hasCounterfactualBranch)
    }

    @Test
    fun `license null passes through without fabricated conclusion`() {
        val model = PartyTopicModel.resolve(PartyTopicCategory.CHISHUI_COUNTERFACTUAL, listOf(node()), null)
        assertNull(model.license)
    }

    // ─────────────────────────── 名册口径 ───────────────────────────

    @Test
    fun `roster exposes four crossings in order one to four`() {
        val roster = PartyChishuiRoster.nodes()
        assertEquals(4, roster.size)
        assertEquals(listOf(1, 2, 3, 4), roster.map { it.order })
        assertEquals(listOf("一渡赤水", "二渡赤水", "三渡赤水", "四渡赤水"), roster.map { it.name })
    }

    @Test
    fun `roster leaves every counterfactual branch unresolved and flags non factual false`() {
        PartyChishuiRoster.nodes().forEach { n ->
            assertNull(n.counterfactualBranch)
            assertFalse(n.nonFactual)
            // source 在模型里是可空字段（PartyTopicModel.kt:89 val source: String?，无来源的节点为 null），
            // 故断言收窄为「有出处则必须非空白，无出处不判」——这仍能挡住「有 source 却是空白串」的脏数据。
            assertTrue("source 若存在必须非空白", n.source == null || n.source.isNotBlank())
        }
    }
}
