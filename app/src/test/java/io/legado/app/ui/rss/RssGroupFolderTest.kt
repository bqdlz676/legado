package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RssGroupFolder] 与 [RssGroupFoldState] 订阅分组折叠 / 展开状态机纯函数单测。
 *
 * 覆盖：默认展开 / 默认折叠、单组切换、重复切换幂等、全展开、全折叠、组不存在拒绝、空集合法、
 * 新增组保留旧态、字典序稳定、多组混合、单组来回、全折叠后再展开一组、组键非法拒绝、批量事件、
 * 默认展开集与显式持久态合并、幂等重复应用、重复折叠请求拒绝、输入序不影响结论、展开 / 折叠视图互补。
 * 本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class RssGroupFolderTest {

    /** 按给定键构造分组快照；默认展开，成员数默认 1。 */
    private fun group(
        key: String,
        memberCount: Int = 1,
        defaultExpanded: Boolean = true,
    ): RssFoldGroup = RssFoldGroup(key, memberCount, defaultExpanded)

    @Test
    fun `default expanded group starts expanded`() {
        val state = RssGroupFolder.initial(listOf(group("科技", defaultExpanded = true)))
        assertTrue(state is RssGroupFoldState.AllExpanded)
        assertEquals(setOf("科技"), (state as RssGroupFoldState.AllExpanded).knownKeys)
    }

    @Test
    fun `default collapsed group starts collapsed`() {
        val state = RssGroupFolder.initial(listOf(group("人文", defaultExpanded = false)))
        assertTrue(state is RssGroupFoldState.AllCollapsed)
        assertEquals(setOf("人文"), (state as RssGroupFoldState.AllCollapsed).knownKeys)
    }

    @Test
    fun `toggle single expanded group collapses it`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ToggleGroup("A"))
        val collapsed = state as RssGroupFoldState.Collapsed
        assertEquals(setOf("A"), collapsed.collapsedKeys)
        assertEquals(setOf("A", "B"), collapsed.knownKeys)
    }

    @Test
    fun `toggle twice is idempotent and returns to original state`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ToggleGroup("A"))
        assertTrue(state is RssGroupFoldState.Collapsed)
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ToggleGroup("A"))
        assertTrue("二次切换应回到全展开", state is RssGroupFoldState.AllExpanded)
    }

    @Test
    fun `expand all clears collapsed memory`() {
        var state = RssGroupFolder.initial(
            listOf(group("A", defaultExpanded = false), group("B", defaultExpanded = false)),
        )
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ExpandAll)
        assertTrue(state is RssGroupFoldState.AllExpanded)
        assertEquals(setOf("A", "B"), (state as RssGroupFoldState.AllExpanded).knownKeys)
    }

    @Test
    fun `collapse all folds every known group`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseAll)
        val all = state as RssGroupFoldState.AllCollapsed
        assertEquals(setOf("A", "B"), all.knownKeys)
    }

    @Test
    fun `unknown group reject carries reason and group key`() {
        val state = RssGroupFolder.reduce(
            RssGroupFolder.initial(listOf(group("A"))),
            RssGroupFoldEvent.CollapseGroup("幽灵组"),
        )
        val rejected = state as RssGroupFoldState.Rejected
        assertEquals(RssFoldRejectReason.UNKNOWN_GROUP_KEY, rejected.reason)
        assertEquals("幽灵组", rejected.groupKey)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `empty group set is valid and treated as all collapsed`() {
        val state = RssGroupFolder.initial(emptyList())
        val all = state as RssGroupFoldState.AllCollapsed
        assertTrue(all.knownKeys.isEmpty())
    }

    @Test
    fun `added group preserves existing fold state and follows its own default`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("A"))
        state = RssGroupFolder.reduce(
            state,
            RssGroupFoldEvent.GroupAdded("C", memberCount = 2, defaultExpanded = true),
        )
        val collapsed = state as RssGroupFoldState.Collapsed
        assertEquals("既有折叠态必须保留", setOf("A"), collapsed.collapsedKeys)
        assertEquals(setOf("A", "B", "C"), collapsed.knownKeys)

        state = RssGroupFolder.reduce(
            state,
            RssGroupFoldEvent.GroupAdded("D", memberCount = 1, defaultExpanded = false),
        )
        val after = state as RssGroupFoldState.Collapsed
        assertEquals("默认折叠的新组进入折叠集", setOf("A", "D"), after.collapsedKeys)
    }

    @Test
    fun `collapsed keys output in dictionary order regardless of input order`() {
        var state = RssGroupFolder.initial(listOf(group("Z"), group("A"), group("M")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("Z"))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("A"))
        assertEquals(listOf("A", "Z"), RssGroupFolder.sortedCollapsedKeys(state))
        assertEquals(listOf("A", "M", "Z"), RssGroupFolder.sortedKnownKeys(state))
    }

    @Test
    fun `mixed multi group keeps known and collapsed subsets correct`() {
        var state = RssGroupFolder.initial(listOf(group("X"), group("Y"), group("Z")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("X"))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("Z"))
        val collapsed = state as RssGroupFoldState.Collapsed
        assertEquals(3, collapsed.knownKeys.size)
        assertEquals(setOf("X", "Z"), collapsed.collapsedKeys)
        assertTrue(RssGroupFolder.isExpanded(state, "Y"))
        assertFalse(RssGroupFolder.isExpanded(state, "X"))
    }

    @Test
    fun `single group toggles back and forth`() {
        var state = RssGroupFolder.initial(listOf(group("唯一")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ToggleGroup("唯一"))
        assertTrue(state is RssGroupFoldState.AllCollapsed)
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ToggleGroup("唯一"))
        assertTrue(state is RssGroupFoldState.AllExpanded)
    }

    @Test
    fun `after collapse all, expanding one group yields partial state`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B"), group("C")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseAll)
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ExpandGroup("B"))
        val collapsed = state as RssGroupFoldState.Collapsed
        assertEquals(setOf("A", "C"), collapsed.collapsedKeys)
        assertTrue(RssGroupFolder.isExpanded(state, "B"))
    }

    @Test
    fun `blank group key rejected on operation`() {
        val state = RssGroupFolder.reduce(
            RssGroupFolder.initial(listOf(group("A"))),
            RssGroupFoldEvent.CollapseGroup("   "),
        )
        val rejected = state as RssGroupFoldState.Rejected
        assertEquals(RssFoldRejectReason.BLANK_GROUP_KEY, rejected.reason)
    }

    @Test
    fun `blank group key rejected on first frame`() {
        val state = RssGroupFolder.initial(listOf(group("  ")))
        val rejected = state as RssGroupFoldState.Rejected
        assertEquals(RssFoldRejectReason.BLANK_GROUP_KEY, rejected.reason)
    }

    @Test
    fun `batch event sequence converges to expected state`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B"), group("C")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseAll)
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ExpandGroup("A"))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ToggleGroup("B"))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ExpandAll)
        assertTrue("批量事件收尾应为全展开", state is RssGroupFoldState.AllExpanded)
    }

    @Test
    fun `persisted collapsed set overrides default expanded on first frame`() {
        val state = RssGroupFolder.initial(
            listOf(group("A", defaultExpanded = true), group("B", defaultExpanded = true)),
            persistedCollapsed = setOf("A"),
        )
        val collapsed = state as RssGroupFoldState.Collapsed
        assertEquals(setOf("A"), collapsed.collapsedKeys)
    }

    @Test
    fun `repeat reject is idempotent and keeps previous snapshot`() {
        var state = RssGroupFolder.initial(listOf(group("A")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("A"))
        val first = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("A")) as RssGroupFoldState.Rejected
        val second = RssGroupFolder.reduce(first, RssGroupFoldEvent.CollapseGroup("A")) as RssGroupFoldState.Rejected
        assertEquals(RssFoldRejectReason.REPEATED_COLLAPSE, second.reason)
        assertEquals(first.previous, second.previous)
    }

    @Test
    fun `repeated collapse request on collapsed group is rejected`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("A"))
        val rejected = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("A")) as RssGroupFoldState.Rejected
        assertEquals(RssFoldRejectReason.REPEATED_COLLAPSE, rejected.reason)
        assertEquals("A", rejected.groupKey)
    }

    @Test
    fun `repeated expand on expanded group is idempotent no-op`() {
        var state = RssGroupFolder.initial(listOf(group("A")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ExpandGroup("A"))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.ExpandGroup("A"))
        assertTrue(state is RssGroupFoldState.AllExpanded)
    }

    @Test
    fun `result does not depend on input set hash order`() {
        val forward = RssGroupFolder.initial(listOf(group("甲"), group("乙"), group("丙")))
        val reverse = RssGroupFolder.initial(listOf(group("丙"), group("乙"), group("甲")))
        assertEquals(RssGroupFolder.sortedKnownKeys(forward), RssGroupFolder.sortedKnownKeys(reverse))

        var s1 = RssGroupFolder.reduce(forward, RssGroupFoldEvent.CollapseGroup("乙"))
        var s2 = RssGroupFolder.reduce(reverse, RssGroupFoldEvent.CollapseGroup("乙"))
        assertEquals(RssGroupFolder.sortedCollapsedKeys(s1), RssGroupFolder.sortedCollapsedKeys(s2))
    }

    @Test
    fun `member count lower bound constant is zero`() {
        assertEquals(0, RssFoldLimits.MIN_MEMBER_COUNT)
    }

    @Test
    fun `expanded and collapsed views are complements`() {
        var state = RssGroupFolder.initial(listOf(group("A"), group("B"), group("C")))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("A"))
        state = RssGroupFolder.reduce(state, RssGroupFoldEvent.CollapseGroup("C"))
        val expanded = RssGroupFolder.expandedView(state)
        val collapsed = RssGroupFolder.collapsedView(state)
        assertEquals(collapsed.knownKeys, expanded.knownKeys)
        assertEquals(
            collapsed.knownKeys,
            expanded.expandedKeys + collapsed.collapsedKeys,
        )
        assertEquals(setOf("B"), expanded.expandedKeys)
        assertEquals(setOf("A", "C"), collapsed.collapsedKeys)
    }
}
