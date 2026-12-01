package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CatalogFoldState] 折叠态编解码、跨版本按 id 恢复、孤儿留痕、批量折展与路径收口单测
 * （纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：编码解码往返、只存非默认态、树变动按 id 求交、孤儿保留、
 * 新节点默认态、按卷批量折 / 展、全部折 / 展、折到当前章路径、非法串拒绝、id 重复拒绝、
 * 孤儿超上限部分恢复、确定性、卷次越界、目标为空、空记录重置；每条用例标注「改坏哪条
 * 规则会让它红」。
 */
class CatalogFoldStateTest {

    /** 造一个折叠态输入节点：参数显式传入，不做树结构推断（建树归 W46）。 */
    private fun node(
        id: String,
        volume: String?,
        parentId: String?,
        hasChildren: Boolean,
    ): CatalogFoldState.FoldNode =
        CatalogFoldState.FoldNode(id = id, volume = volume, parentId = parentId, hasChildren = hasChildren)

    /** 标准两层六节点夹具：卷一含篇一 / 篇二，卷二含第三章；r2 / r3 / r5 为叶子。 */
    private fun fixtureTree(): List<CatalogFoldState.FoldNode> = listOf(
        node("r0", "卷一", null, hasChildren = true),
        node("r1", "卷一", "r0", hasChildren = true),
        node("r2", "卷一", "r0", hasChildren = false),
        node("r3", "卷一", "r1", hasChildren = false),
        node("r4", "卷二", null, hasChildren = true),
        node("r5", "卷二", "r4", hasChildren = false),
    )

    /** 取 Decoded 分支；非 Decoded 态直接红，避免空断言。 */
    private fun asDecoded(result: CatalogFoldState.FoldDecodeResult): CatalogFoldState.FoldDecodeResult.Decoded {
        assertTrue(result is CatalogFoldState.FoldDecodeResult.Decoded)
        return result as CatalogFoldState.FoldDecodeResult.Decoded
    }

    /** 取 Invalid 分支；非 Invalid 态直接红。 */
    private fun asInvalid(result: CatalogFoldState.FoldDecodeResult): CatalogFoldState.FoldDecodeResult.Invalid {
        assertTrue(result is CatalogFoldState.FoldDecodeResult.Invalid)
        return result as CatalogFoldState.FoldDecodeResult.Invalid
    }

    /** 取 Restored 分支；非 Restored 态直接红。 */
    private fun asRestored(result: CatalogFoldState.FoldRestoreResult): CatalogFoldState.FoldRestoreResult.Restored {
        assertTrue(result is CatalogFoldState.FoldRestoreResult.Restored)
        return result as CatalogFoldState.FoldRestoreResult.Restored
    }

    /** 取 PartialRestored 分支；非该态直接红。 */
    private fun asPartial(result: CatalogFoldState.FoldRestoreResult): CatalogFoldState.FoldRestoreResult.PartialRestored {
        assertTrue(result is CatalogFoldState.FoldRestoreResult.PartialRestored)
        return result as CatalogFoldState.FoldRestoreResult.PartialRestored
    }

    /** 取 Reset 分支；非该态直接红。 */
    private fun asReset(result: CatalogFoldState.FoldRestoreResult): CatalogFoldState.FoldRestoreResult.Reset {
        assertTrue(result is CatalogFoldState.FoldRestoreResult.Reset)
        return result as CatalogFoldState.FoldRestoreResult.Reset
    }

    /** 取 InsufficientData 分支；非该态直接红。 */
    private fun asInsufficient(result: CatalogFoldState.FoldRestoreResult): CatalogFoldState.FoldRestoreResult.InsufficientData {
        assertTrue(result is CatalogFoldState.FoldRestoreResult.InsufficientData)
        return result as CatalogFoldState.FoldRestoreResult.InsufficientData
    }

    /** 取 Applied 分支；非 Applied 态直接红。 */
    private fun asApplied(result: CatalogFoldState.FoldMutationResult): CatalogFoldState.FoldMutationResult.Applied {
        assertTrue(result is CatalogFoldState.FoldMutationResult.Applied)
        return result as CatalogFoldState.FoldMutationResult.Applied
    }

    /** 取 Rejected 分支；非 Rejected 态直接红。 */
    private fun asRejected(result: CatalogFoldState.FoldMutationResult): CatalogFoldState.FoldMutationResult.Rejected {
        assertTrue(result is CatalogFoldState.FoldMutationResult.Rejected)
        return result as CatalogFoldState.FoldMutationResult.Rejected
    }

    @Test
    fun `编码解码往返-全展开默认偏离集还原一致`() {
        // 红点：编码丢模式 / 丢 id，或解码把偏离集改错集合，往返断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = setOf("r1", "r4"),
        )
        val encoded = CatalogFoldState.encode(state, fixtureTree())
        val decoded = asDecoded(CatalogFoldState.decode(encoded))
        assertEquals(CatalogFoldState.FoldDefault.AllExpanded, decoded.defaultMode)
        assertEquals(setOf("r1", "r4"), decoded.deviationIds)
    }

    @Test
    fun `只存非默认态-全展开默认无收起落空偏离段`() {
        // 红点：全展开仍把全量节点写进偏离串，编码串长度 / 末段断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = emptySet(),
        )
        val encoded = CatalogFoldState.encode(state, fixtureTree())
        assertEquals("v1;E;", encoded)
        val decoded = asDecoded(CatalogFoldState.decode(encoded))
        assertTrue(decoded.deviationIds.isEmpty())
    }

    @Test
    fun `只存非默认态-全折叠默认偏离集只记展开节点`() {
        // 红点：全折叠默认把收起节点也存进偏离集，反推展开集断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllCollapsed,
            collapsedIds = setOf("r2", "r3", "r5"),
        )
        val encoded = CatalogFoldState.encode(state, fixtureTree())
        val decoded = asDecoded(CatalogFoldState.decode(encoded))
        assertEquals(CatalogFoldState.FoldDefault.AllCollapsed, decoded.defaultMode)
        assertEquals(setOf("r0", "r1", "r4"), decoded.deviationIds)
    }

    @Test
    fun `树变动按id恢复-存活节点折叠记录保留`() {
        // 红点：求交把存活记录误清，或按位置错配到新节点，收起集合断言红。
        val oldState = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = setOf("r1", "r4"),
        )
        val encoded = CatalogFoldState.encode(oldState, fixtureTree())
        val restored = asRestored(CatalogFoldState.restore(encoded, fixtureTree()))
        assertEquals(setOf("r1", "r4"), restored.state.collapsedIds)
    }

    @Test
    fun `消失节点折叠记录保留为孤儿不丢`() {
        // 红点：孤儿被静默丢弃，回滚对照无记录，orphans 断言红。
        val encoded = "v1;E;r1,r9"
        val restored = asRestored(CatalogFoldState.restore(encoded, fixtureTree()))
        assertEquals(setOf("r1"), restored.state.collapsedIds)
        assertEquals(listOf("r9"), restored.orphans)
    }

    @Test
    fun `新节点按默认态落位不猜历史折叠`() {
        // 红点：新节点被旧记录误收起，或默认态被猜成折叠，新节点收起断言红。
        val encoded = "v1;E;r1"
        val restored = asRestored(CatalogFoldState.restore(encoded, fixtureTree()))
        assertTrue("r4" !in restored.state.collapsedIds)
        assertTrue("r2" !in restored.state.collapsedIds)
        assertEquals(setOf("r1"), restored.state.collapsedIds)
    }

    @Test
    fun `按卷批量收起-卷二含子节点并入收起集合`() {
        // 红点：卷匹配漏节点 / 把叶子也收起，收起集合断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = emptySet(),
        )
        val applied = asApplied(CatalogFoldState.collapseByVolume(state, fixtureTree(), "卷二"))
        assertEquals(setOf("r4"), applied.state.collapsedIds)
    }

    @Test
    fun `按卷批量展开-卷二收起节点移出集合`() {
        // 红点：批量展开误删他卷收起节点，移出集合断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = setOf("r1", "r4"),
        )
        val applied = asApplied(CatalogFoldState.expandByVolume(state, fixtureTree(), "卷二"))
        assertEquals(setOf("r1"), applied.state.collapsedIds)
    }

    @Test
    fun `全部收起-所有含子节点节点进入收起集合`() {
        // 红点：叶子被误收起，或含子节点节点漏收，收起集合断言红。
        val collapsed = CatalogFoldState.collapseAll(fixtureTree())
        assertEquals(setOf("r0", "r1", "r4"), collapsed.collapsedIds)
    }

    @Test
    fun `全部展开-收起集合清空`() {
        // 红点：展开后残留收起节点，清空断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = setOf("r1", "r4"),
        )
        val expanded = CatalogFoldState.expandAll(state)
        assertTrue(expanded.collapsedIds.isEmpty())
    }

    @Test
    fun `折到当前章路径-祖先链展开旁支收起`() {
        // 红点：祖先被误收、旁支漏收，或当前章自身被收起，路径断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = emptySet(),
        )
        val applied = asApplied(CatalogFoldState.collapseToPath(state, fixtureTree(), "r3"))
        // r3 路径：r0 → r1 → r3 保持展开；旁支卷二根 r4 收起；叶子不进收起集合。
        assertFalse("r0" in applied.state.collapsedIds)
        assertFalse("r1" in applied.state.collapsedIds)
        assertFalse("r3" in applied.state.collapsedIds)
        assertEquals(setOf("r4"), applied.state.collapsedIds)
    }

    @Test
    fun `编码串分段残缺拒绝`() {
        // 红点：残缺串被猜成默认态放行，Invalid 分支断言红。
        val invalid = asInvalid(CatalogFoldState.decode("v1;E"))
        assertTrue(invalid.reason.contains("分段残缺"))
        val result = CatalogFoldState.restore("v1;E", fixtureTree())
        assertTrue(result is CatalogFoldState.FoldRestoreResult.InsufficientData)
    }

    @Test
    fun `编码串模式未知拒绝`() {
        // 红点：未知模式被默认成全展开，Invalid 分支断言红。
        val invalid = asInvalid(CatalogFoldState.decode("v1;X;r1"))
        assertTrue(invalid.reason.contains("模式未知"))
    }

    @Test
    fun `编码串内id重复拒绝`() {
        // 红点：重复 id 被去重放行，身份键撞车无显式分支，Invalid 断言红。
        val invalid = asInvalid(CatalogFoldState.decode("v1;E;r1,r1"))
        assertTrue(invalid.reason.contains("重复"))
    }

    @Test
    fun `当前树节点id重复拒绝恢复`() {
        // 红点：树内撞 id 被静默去重，恢复结果错配到同名节点，InsufficientData 断言红。
        val tree = fixtureTree() + node("r0", "卷三", null, hasChildren = false)
        val result = asInsufficient(CatalogFoldState.restore("v1;E;r1", tree))
        assertTrue(result.reason.contains("重复"))
    }

    @Test
    fun `孤儿超上限走部分恢复-超出部分留痕丢弃`() {
        // 红点：超限孤儿被静默截断无留痕，或整串拒绝丢存活记录，PartialRestored 断言红。
        val orphans = (1..CatalogFoldState.MAX_ORPHANS + 5).map { "z$it" }
        val encoded = "v1;E;" + orphans.joinToString(",")
        val partial = asPartial(CatalogFoldState.restore(encoded, fixtureTree()))
        assertEquals(5, partial.dropped.size)
        assertTrue(partial.dropped.all { it.startsWith("z") })
        assertTrue(partial.reason.contains("超上限"))
    }

    @Test
    fun `两次编码确定性一致-偏离集顺序不影响产物`() {
        // 红点：编码受集合迭代顺序影响，同输入两次串不等，往返断言红。
        val stateA = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = setOf("r4", "r1"),
        )
        val stateB = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = setOf("r1", "r4"),
        )
        assertEquals(CatalogFoldState.encode(stateA, fixtureTree()), CatalogFoldState.encode(stateB, fixtureTree()))
    }

    @Test
    fun `卷次越界拒绝-树内无该卷`() {
        // 红点：不存在的卷被当成空操作放行，Rejected 分支断言红。
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = emptySet(),
        )
        val rejected = asRejected(CatalogFoldState.collapseByVolume(state, fixtureTree(), "卷九"))
        assertTrue(rejected.reason.contains("越界"))
    }

    @Test
    fun `批量目标为空拒绝-卷下全为叶子无可收起节点`() {
        // 红点：空目标被静默应用成空变更，Rejected 分支断言红。
        val tree = fixtureTree() + node("r6", "卷三", null, hasChildren = false)
        val state = CatalogFoldState.FoldState(
            defaultMode = CatalogFoldState.FoldDefault.AllExpanded,
            collapsedIds = emptySet(),
        )
        val rejected = asRejected(CatalogFoldState.collapseByVolume(state, tree, "卷三"))
        assertTrue(rejected.reason.contains("目标为空"))
    }

    @Test
    fun `空持久化记录走重置分支-按默认全展开重建`() {
        // 红点：空串落非法 / 抛异常，或重置成收起态，Reset 分支断言红。
        val reset = asReset(CatalogFoldState.restore(null, fixtureTree()))
        assertTrue(reset.state.collapsedIds.isEmpty())
        assertEquals(CatalogFoldState.FoldDefault.AllExpanded, reset.state.defaultMode)
        assertTrue(reset.reason.contains("无持久化"))
    }
}
