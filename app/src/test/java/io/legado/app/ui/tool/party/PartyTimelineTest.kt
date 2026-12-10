package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 四渡赤水时间线纯函数单测（纯 JVM）。
 *
 * 强制边界各有测试：空数据 → Empty 态；同年同名节点 → 去重；反事实分支缺失 → 节点保留但不进分支表。
 * 正例覆盖有序装配、分支标记、时间线两端文案；非法覆盖非法次序、空白分支文本。
 */
class PartyTimelineTest {

    private fun node(
        id: String = "n",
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

    private fun ready(result: PartyTimelineResult): PartyTimelineResult.Ready =
        result as PartyTimelineResult.Ready

    // ─────────────────────────── 边界：空数据 → Empty ───────────────────────────

    @Test
    fun `null input resolves to empty result`() {
        val result = organizePartyTimeline(null)
        assertTrue(result is PartyTimelineResult.Empty)
    }

    @Test
    fun `empty list resolves to empty result`() {
        val result = organizePartyTimeline(emptyList())
        assertTrue(result is PartyTimelineResult.Empty)
    }

    @Test
    fun `blank name only list resolves to empty result`() {
        val result = organizePartyTimeline(listOf(node(name = "  "), node(id = "x", name = "")))
        assertTrue(result is PartyTimelineResult.Empty)
    }

    // ─────────────────────────── 正例：有序装配 ───────────────────────────

    @Test
    fun `ready result keeps all named nodes`() {
        val result = ready(organizePartyTimeline(listOf(node(id = "a"), node(id = "b", order = 2))))
        assertEquals(2, result.nodes.size)
        assertTrue(result.branchNodes.isEmpty())
    }

    @Test
    fun `nodes sorted ascending by crossing order`() {
        val result = ready(
            organizePartyTimeline(
                listOf(
                    node(id = "four", order = 4, name = "四渡赤水"),
                    node(id = "one", order = 1, name = "一渡赤水"),
                    node(id = "three", order = 3, name = "三渡赤水"),
                    node(id = "two", order = 2, name = "二渡赤水"),
                ),
            ),
        )
        assertEquals(listOf("one", "two", "three", "four"), result.nodes.map { it.id })
    }

    @Test
    fun `equal order falls back to date text ascending`() {
        val result = ready(
            organizePartyTimeline(
                listOf(
                    node(id = "later", order = 2, dateText = "1935-02-21"),
                    node(id = "earlier", order = 2, dateText = "1935-02-18"),
                ),
            ),
        )
        assertEquals(listOf("earlier", "later"), result.nodes.map { it.id })
    }

    @Test
    fun `invalid non positive order placed last`() {
        val result = ready(
            organizePartyTimeline(
                listOf(
                    node(id = "bad", order = 0, name = "次序缺失"),
                    node(id = "one", order = 1, name = "一渡赤水"),
                    node(id = "minus", order = -3, name = "次序非法"),
                ),
            ),
        )
        assertEquals("one", result.nodes.first().id)
        assertEquals(2, result.nodes.count { it.order <= 0 })
    }

    // ─────────────────────────── 边界：同年同名去重 ───────────────────────────

    @Test
    fun `duplicate id keeps first occurrence`() {
        val first = node(id = "chishui-1", name = "一渡赤水", dateText = "1935-01-29")
        val second = node(id = "chishui-1", name = "一渡赤水", dateText = "1935-01-30")
        val result = ready(organizePartyTimeline(listOf(first, second)))
        assertEquals(1, result.nodes.size)
        assertEquals("1935-01-29", result.nodes.first().dateText)
    }

    @Test
    fun `blank id deduped by name and date`() {
        val first = node(id = "", name = "二渡赤水", dateText = "1935-02-18")
        val second = node(id = "", name = "二渡赤水", dateText = "1935-02-18")
        val third = node(id = "", name = "二渡赤水", dateText = "1935-02-19")
        val result = ready(organizePartyTimeline(listOf(first, second, third)))
        assertEquals(2, result.nodes.size)
    }

    @Test
    fun `same year and same name with distinct ids are both kept`() {
        val a = node(id = "a", name = "遵义会议", dateText = "1935-01-15")
        val b = node(id = "b", name = "遵义会议", dateText = "1935-01-15")
        val result = ready(organizePartyTimeline(listOf(a, b)))
        assertEquals(2, result.nodes.size)
    }

    // ─────────────────────────── 边界：反事实分支缺失 ───────────────────────────

    @Test
    fun `branch nodes only include resolved branches`() {
        val withBranch = node(id = "b", order = 2, branch = "若增援提前到达")
        val without = node(id = "a", order = 1)
        val result = ready(organizePartyTimeline(listOf(withBranch, without)))
        assertEquals(2, result.nodes.size)
        assertEquals(1, result.branchNodes.size)
        assertEquals("b", result.branchNodes.first().id)
    }

    @Test
    fun `missing branch node stays in nodes but excluded from branch nodes`() {
        val result = ready(organizePartyTimeline(listOf(node(id = "plain", branch = null))))
        assertEquals(1, result.nodes.size)
        assertTrue(result.branchNodes.isEmpty())
    }

    @Test
    fun `blank branch text treated as missing branch`() {
        val result = ready(organizePartyTimeline(listOf(node(id = "blank", branch = "   "))))
        assertTrue(result.branchNodes.isEmpty())
        assertFalse(hasCounterfactualBranch(result.nodes.first()))
    }

    @Test
    fun `branch helper returns true only for non blank branch`() {
        assertTrue(hasCounterfactualBranch(node(branch = "分支")))
        assertFalse(hasCounterfactualBranch(node(branch = null)))
        assertFalse(hasCounterfactualBranch(node(branch = "")))
    }

    // ─────────────────────────── 时间线两端文案 ───────────────────────────

    @Test
    fun `span of empty list falls back to pending year text`() {
        val (start, end) = partyTimelineSpan(emptyList())
        assertEquals(PartySpecs.pendingYearText, start)
        assertEquals(PartySpecs.pendingYearText, end)
    }

    @Test
    fun `span uses first and last node date text`() {
        val nodes = listOf(
            node(id = "one", dateText = "1935-01-29"),
            node(id = "four", order = 4, dateText = "1935-03-22"),
        )
        val (start, end) = partyTimelineSpan(nodes)
        assertEquals("1935-01-29", start)
        assertEquals("1935-03-22", end)
    }

    @Test
    fun `blank date falls back to pending year text`() {
        val nodes = listOf(node(id = "a", dateText = "  "), node(id = "b", dateText = null))
        val (start, end) = partyTimelineSpan(nodes)
        assertEquals(PartySpecs.pendingYearText, start)
        assertEquals(PartySpecs.pendingYearText, end)
    }
}
