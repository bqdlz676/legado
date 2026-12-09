package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * D19 党史卡片纯辅助函数单测（不拉起 Compose 运行时）。
 *
 * 卡片视觉装配走基座 [io.legado.app.ui.card.CardBase]，本测试只覆盖可在 JVM 直调的纯函数：
 * 竖排标题换行 / 截断、分支标签口径、时间线两端文案、空态兜底文案非空。
 */
class PartyCardTest {

    private fun node(
        id: String = "chishui-1",
        order: Int = 1,
        name: String = "一渡赤水",
        dateText: String? = "1935-01-29",
        branch: String? = null,
    ) = PartyCrossingNode(
        id = id,
        order = order,
        name = name,
        dateText = dateText,
        placeText = "渡口",
        decisionPoint = "决策",
        counterfactualBranch = branch,
        source = "src",
        nonFactual = false,
        disclaimer = "disclaimer",
    )

    // ─────────────────────────── 竖排标题 ───────────────────────────

    @Test
    fun `short title joins characters with newline`() {
        assertEquals("党\n史", verticalPartyTitle("党史"))
    }

    @Test
    fun `title of exactly six chars keeps every char`() {
        val title = "四渡赤水战役"
        assertEquals(title.toCharArray().joinToString("\n"), verticalPartyTitle(title))
        assertEquals(6, verticalPartyTitle(title).lines().size)
    }

    @Test
    fun `title longer than six chars truncates to five plus ellipsis`() {
        val out = verticalPartyTitle("四渡赤水反事实推演")
        val lines = out.lines()
        assertEquals(6, lines.size)
        assertEquals("…", lines.last())
        assertEquals("四", lines.first())
    }

    @Test
    fun `title surrounding whitespace is trimmed before wrapping`() {
        assertEquals("党\n史", verticalPartyTitle("  党史  "))
    }

    @Test
    fun `blank title resolves to empty text`() {
        assertEquals("", verticalPartyTitle(""))
        assertEquals("", verticalPartyTitle("   "))
    }

    // ─────────────────────────── 分支标签 ───────────────────────────

    @Test
    fun `resolved branch node carries non factual tag`() {
        val tag = branchTagOf(node(branch = "若增援提前到达"))
        assertEquals(PartySpecs.nonFactualTag, tag)
    }

    @Test
    fun `null branch node has no tag`() {
        assertNull(branchTagOf(node(branch = null)))
    }

    @Test
    fun `blank branch text has no tag`() {
        assertNull(branchTagOf(node(branch = "   ")))
    }

    @Test
    fun `non factual tag wording matches contract disclaimer`() {
        assertEquals("非史实 · 反事实推演", PartySpecs.nonFactualTag)
    }

    // ─────────────────────────── 时间线与空态文案 ───────────────────────────

    @Test
    fun `timeline span of empty nodes falls back to pending text`() {
        val (start, end) = partyTimelineSpan(emptyList())
        assertEquals(PartySpecs.pendingYearText, start)
        assertEquals(PartySpecs.pendingYearText, end)
    }

    @Test
    fun `timeline span passes first and last date`() {
        val nodes = listOf(node(dateText = "1935-01-29"), node(id = "four", order = 4, dateText = "1935-03-22"))
        val (start, end) = partyTimelineSpan(nodes)
        assertEquals("1935-01-29", start)
        assertEquals("1935-03-22", end)
    }

    @Test
    fun `pending node text is non blank for empty state rendering`() {
        assertEquals("节点待核 · 未接入公开源", PartySpecs.pendingNodeText)
    }

    @Test
    fun `pending year text is non blank for missing date rendering`() {
        assertEquals("时间待核", PartySpecs.pendingYearText)
    }
}
