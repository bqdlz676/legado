package io.legado.app.ui.tool.party

import io.legado.app.ui.card.SourceLicense
import io.legado.app.ui.map.crossing.model.BranchSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 入口与路由对接层单测（纯 JVM）。
 *
 * 覆盖：进入 / 退出状态机、选中节点命中与未命中、发现页卡片接线回调、crossing 分支存档只读承接。
 * 不拉起 Activity / Fragment；回调以计数器断言触发次数。
 */
class PartyEntryTest {

    private fun node(
        id: String = "chishui-1",
        order: Int = 1,
        name: String = "一渡赤水",
    ) = PartyCrossingNode(
        id = id,
        order = order,
        name = name,
        dateText = "1935-01-29",
        placeText = "渡口",
        decisionPoint = "决策",
        counterfactualBranch = null,
        source = "src",
        nonFactual = false,
        disclaimer = "disclaimer",
    )

    private fun readyModel() = PartyTopicModel.resolve(
        category = PartyTopicCategory.CHISHUI_COUNTERFACTUAL,
        nodes = listOf(node(), node(id = "chishui-2", order = 2, name = "二渡赤水")),
        license = SourceLicense(sourceName = "synthetic-source"),
    )

    private fun degradedModel() = PartyTopicModel.resolve(
        category = PartyTopicCategory.MARCH_TIMELINE,
        nodes = listOf(node()),
        license = null,
    )

    // ─────────────────────────── 进入 / 退出 ───────────────────────────

    @Test
    fun `enter ready model opens and marks active`() {
        val entry = PartyEntry()
        val result = entry.enter(readyModel())
        assertEquals(PartyEntryResult.Opened, result)
        assertTrue(entry.active)
        assertNotNull(entry.currentModel())
    }

    @Test
    fun `enter degraded model rejected and stays inactive`() {
        val entry = PartyEntry()
        val result = entry.enter(degradedModel())
        assertEquals(PartyEntryResult.RejectedDegraded, result)
        assertFalse(entry.active)
        assertNull(entry.currentModel())
    }

    @Test
    fun `enter empty model rejected`() {
        val empty = PartyTopicModel.resolve(PartyTopicCategory.CHISHUI_COUNTERFACTUAL, null, null)
        val entry = PartyEntry()
        assertEquals(PartyEntryResult.RejectedDegraded, entry.enter(empty))
        assertFalse(entry.active)
    }

    @Test
    fun `exit clears active selection model and snapshot`() {
        val entry = PartyEntry()
        entry.enter(readyModel())
        entry.selectNode("chishui-1")
        entry.attachBranchSnapshot(BranchSnapshot(turn = 1, elapsedDays = 0, corps = emptyList(), firedEventIds = emptySet()))

        val result = entry.exit()

        assertEquals(PartyEntryResult.Exited, result)
        assertFalse(entry.active)
        assertNull(entry.selectedNodeId)
        assertNull(entry.currentModel())
        assertNull(entry.branchSnapshot())
    }

    @Test
    fun `re enter after exit works again`() {
        val entry = PartyEntry()
        entry.enter(readyModel())
        entry.exit()
        assertEquals(PartyEntryResult.Opened, entry.enter(readyModel()))
        assertTrue(entry.active)
    }

    @Test
    fun `rejected enter leaves prior active model intact`() {
        val entry = PartyEntry()
        entry.enter(readyModel())
        entry.enter(degradedModel())
        assertTrue(entry.active)
        assertNotNull(entry.currentModel())
    }

    // ─────────────────────────── 选中节点 ───────────────────────────

    @Test
    fun `select existing node returns node and sets selection`() {
        val entry = PartyEntry()
        entry.enter(readyModel())
        val selected = entry.selectNode("chishui-2")
        assertEquals("chishui-2", selected?.id)
        assertEquals("chishui-2", entry.selectedNodeId)
        assertEquals("chishui-2", entry.currentNode()?.id)
    }

    @Test
    fun `select unknown node returns null and keeps prior selection`() {
        val entry = PartyEntry()
        entry.enter(readyModel())
        entry.selectNode("chishui-1")
        val unknown = entry.selectNode("chishui-99")
        assertNull(unknown)
        assertEquals("chishui-1", entry.selectedNodeId)
    }

    @Test
    fun `select null clears selection`() {
        val entry = PartyEntry()
        entry.enter(readyModel())
        entry.selectNode("chishui-1")
        assertNull(entry.selectNode(null))
        assertNull(entry.selectedNodeId)
        assertNull(entry.currentNode())
    }

    @Test
    fun `current node null before any selection`() {
        val entry = PartyEntry()
        entry.enter(readyModel())
        assertNull(entry.currentNode())
    }

    // ─────────────────────────── 发现页卡片接线 ───────────────────────────

    @Test
    fun `bound discover card callback fires on notify`() {
        val entry = PartyEntry()
        var calls = 0
        entry.bindDiscoverCard { calls += 1 }
        entry.notifyDiscoverCard()
        entry.notifyDiscoverCard()
        assertEquals(2, calls)
    }

    @Test
    fun `notify without binding does not crash`() {
        val entry = PartyEntry()
        entry.notifyDiscoverCard()
        assertFalse(entry.active)
    }

    @Test
    fun `discover card binding survives exit`() {
        val entry = PartyEntry()
        var calls = 0
        entry.bindDiscoverCard { calls += 1 }
        entry.enter(readyModel())
        entry.exit()
        entry.notifyDiscoverCard()
        assertEquals(1, calls)
    }

    // ─────────────────────────── crossing 分支存档只读承接 ───────────────────────────

    @Test
    fun `attach branch snapshot stores reference`() {
        val entry = PartyEntry()
        val snapshot = BranchSnapshot(turn = 7, elapsedDays = 12, corps = emptyList(), firedEventIds = setOf(3))
        entry.attachBranchSnapshot(snapshot)
        assertEquals(snapshot, entry.branchSnapshot())
    }

    @Test
    fun `attach null snapshot clears stored reference`() {
        val entry = PartyEntry()
        entry.attachBranchSnapshot(BranchSnapshot(turn = 1, elapsedDays = 0, corps = emptyList(), firedEventIds = emptySet()))
        entry.attachBranchSnapshot(null)
        assertNull(entry.branchSnapshot())
    }

    private fun assertNotNull(value: Any?) {
        assertTrue(value != null)
    }
}
