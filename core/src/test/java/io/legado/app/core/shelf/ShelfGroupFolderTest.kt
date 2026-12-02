package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架分组折叠状态机单测：锁定单组折叠 / 展开、全折叠 / 全展开、增删组记忆保留、
 * 新组默认态、超深拒绝、未知键拒绝、空组集、幂等与快照不可变。
 * 纯 JVM，无 android / androidx / ui 依赖；单测只写不跑，编译与断言真值留云端 CI / B 段。
 */
class ShelfGroupFolderTest {

    /** 起手登记三个已知组的全展开态。 */
    private fun initial(vararg keys: String): ShelfGroupFoldState =
        ShelfGroupFolder.initial(keys.toSet())

    /** 取部分折叠分支；非该分支直接失败，避免断言落空到 null。 */
    private fun asPartial(state: ShelfGroupFoldState): ShelfGroupFoldState.PartiallyCollapsed =
        when (state) {
            is ShelfGroupFoldState.PartiallyCollapsed -> state
            else -> error("期望 PartiallyCollapsed，实际：${state::class.simpleName}")
        }

    /** 取拒绝分支；非 [ShelfGroupFoldState.Rejected] 直接失败。 */
    private fun asRejected(state: ShelfGroupFoldState): ShelfGroupFoldState.Rejected =
        when (state) {
            is ShelfGroupFoldState.Rejected -> state
            else -> error("期望 Rejected，实际：${state::class.simpleName}")
        }

    @Test
    fun `折叠单个已知组落入部分折叠态`() {
        val state = initial("a", "b", "c")
        val next = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))

        val partial = asPartial(next)
        assertEquals(setOf("a"), partial.collapsedKeys)
        assertEquals(setOf("a", "b", "c"), partial.groupKeys)
    }

    @Test
    fun `展开单个折叠组回到全展开态`() {
        var state = initial("a", "b")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.ExpandGroup("a"))

        assertTrue("展开后应落全展开态", state is ShelfGroupFoldState.AllExpanded)
        assertEquals(setOf("a", "b"), (state as ShelfGroupFoldState.AllExpanded).groupKeys)
    }

    @Test
    fun `全折叠后已知组整体折叠`() {
        val state = initial("a", "b")
        val next = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseAll)

        assertTrue("全折叠应落 AllCollapsed", next is ShelfGroupFoldState.AllCollapsed)
        assertEquals(
            setOf("a", "b"),
            (next as ShelfGroupFoldState.AllCollapsed).groupKeys,
        )
    }

    @Test
    fun `全展开清空折叠记忆`() {
        var state = initial("a", "b")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("b"))
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.ExpandAll)

        assertTrue("全展开应落 AllExpanded", state is ShelfGroupFoldState.AllExpanded)
        assertEquals(setOf("a", "b"), (state as ShelfGroupFoldState.AllExpanded).groupKeys)
    }

    @Test
    fun `删除分组后其余组折叠记忆保留`() {
        var state = initial("a", "b", "c")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("b"))

        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.GroupRemoved("b"))

        val partial = asPartial(state)
        assertEquals(setOf("a"), partial.collapsedKeys)
        assertEquals(setOf("a", "c"), partial.groupKeys)
        assertFalse("被删组不应留在折叠记忆", "b" in partial.collapsedKeys)
    }

    @Test
    fun `新登记分组默认展开且不继承既有折叠`() {
        var state = initial("a", "b")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))

        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.GroupAdded("c", depth = 0))

        val partial = asPartial(state)
        assertEquals(setOf("a"), partial.collapsedKeys)
        assertEquals(setOf("a", "b", "c"), partial.groupKeys)
        assertFalse("新组默认展开，不应进折叠集", "c" in partial.collapsedKeys)
    }

    @Test
    fun `层级深度超过上限被超深拒绝并保留前态`() {
        val state = initial("a")
        val next = ShelfGroupFolder.reduce(
            state,
            ShelfGroupFoldEvent.GroupAdded("deep", depth = ShelfGroupFolder.MAX_GROUP_DEPTH + 1),
        )

        assertTrue("越界深度应落 DepthRejected", next is ShelfGroupFoldState.DepthRejected)
        val rejected = next as ShelfGroupFoldState.DepthRejected
        assertEquals(FoldRejectReason.DEPTH_EXCEEDED, rejected.reason)
        assertEquals(ShelfGroupFolder.MAX_GROUP_DEPTH, rejected.maxDepth)
        assertEquals(state, rejected.previous)
    }

    @Test
    fun `折叠未知组键显式拒绝不静默忽略`() {
        val state = initial("a")
        val next = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("ghost"))

        val rejected = asRejected(next)
        assertEquals(FoldRejectReason.UNKNOWN_GROUP_KEY, rejected.reason)
        assertTrue("拒绝细节须指明未知组键", rejected.detail.contains("ghost"))
        assertEquals(state, rejected.previous)
    }

    @Test
    fun `展开未知组键显式拒绝`() {
        val state = initial("a")
        val next = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.ExpandGroup("ghost"))

        val rejected = asRejected(next)
        assertEquals(FoldRejectReason.UNKNOWN_GROUP_KEY, rejected.reason)
        assertEquals(state, rejected.previous)
    }

    @Test
    fun `空组集首帧落全展开空态`() {
        val state = ShelfGroupFolder.initial()

        assertTrue(state is ShelfGroupFoldState.AllExpanded)
        assertTrue((state as ShelfGroupFoldState.AllExpanded).groupKeys.isEmpty())
    }

    @Test
    fun `重复折叠同一组幂等`() {
        var state = initial("a")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))
        val once = asPartial(state)
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))
        val twice = asPartial(state)

        assertEquals(once.collapsedKeys, twice.collapsedKeys)
        assertEquals(setOf("a"), twice.collapsedKeys)
    }

    @Test
    fun `重复展开同一组幂等`() {
        var state = initial("a")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.ExpandGroup("a"))
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.ExpandGroup("a"))

        assertTrue("重复展开不应改出折叠态", state is ShelfGroupFoldState.AllExpanded)
    }

    @Test
    fun `折叠集合快照不被外部原始集合改写`() {
        val source = mutableSetOf("a")
        var state = ShelfGroupFolder.initial(source)
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))

        source.add("b")
        source.add("c")

        val partial = asPartial(state)
        assertEquals(setOf("a"), partial.collapsedKeys)
        assertFalse("外部追加键不得进入状态快照", "b" in partial.groupKeys)
        assertFalse("外部追加键不得进入状态快照", "c" in partial.groupKeys)
    }

    @Test
    fun `空白组键折叠被拒收`() {
        val state = initial("a")
        val next = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("   "))

        val rejected = asRejected(next)
        assertEquals(FoldRejectReason.BLANK_GROUP_KEY, rejected.reason)
        assertEquals(state, rejected.previous)
    }

    @Test
    fun `负深度登记被超深拒绝`() {
        val state = initial("a")
        val next = ShelfGroupFolder.reduce(
            state,
            ShelfGroupFoldEvent.GroupAdded("bad", depth = -1),
        )

        assertTrue(next is ShelfGroupFoldState.DepthRejected)
        assertEquals(
            FoldRejectReason.DEPTH_EXCEEDED,
            (next as ShelfGroupFoldState.DepthRejected).reason,
        )
    }

    @Test
    fun `重复登记同一组幂等不改记忆`() {
        var state = initial("a")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.GroupAdded("a", depth = 1))

        assertTrue("重复登记已知组应保持全展开", state is ShelfGroupFoldState.AllExpanded)
        assertEquals(setOf("a"), (state as ShelfGroupFoldState.AllExpanded).groupKeys)
    }

    @Test
    fun `删除未知组键幂等原样返回`() {
        val state = initial("a")
        val next = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.GroupRemoved("ghost"))

        assertEquals(state, next)
    }

    @Test
    fun `全折叠后展开单组落入部分折叠态`() {
        var state = initial("a", "b", "c")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseAll)
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.ExpandGroup("b"))

        val partial = asPartial(state)
        assertEquals(setOf("a", "c"), partial.collapsedKeys)
        assertEquals(setOf("a", "b", "c"), partial.groupKeys)
    }

    @Test
    fun `拒绝态之后合法事件按前态记忆继续迁移`() {
        var state = initial("a")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("ghost"))
        assertTrue("前一事件应被拒收", state is ShelfGroupFoldState.Rejected)

        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))

        val partial = asPartial(state)
        assertEquals(setOf("a"), partial.collapsedKeys)
    }

    @Test
    fun `空集全折叠不落全折叠空壳`() {
        val state = ShelfGroupFolder.initial()
        val next = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseAll)

        assertTrue("空集全折叠仍落全展开空态", next is ShelfGroupFoldState.AllExpanded)
        assertTrue((next as ShelfGroupFoldState.AllExpanded).groupKeys.isEmpty())
    }

    @Test
    fun `超深拒绝不改写既有折叠记忆`() {
        var state = initial("a", "b")
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("a"))
        state = ShelfGroupFolder.reduce(
            state,
            ShelfGroupFoldEvent.GroupAdded("deep", depth = 9),
        )
        assertTrue("越界登记应被拒收", state is ShelfGroupFoldState.DepthRejected)

        val recovered = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.CollapseGroup("b"))
        val partial = asPartial(recovered)
        assertEquals(setOf("a", "b"), partial.collapsedKeys)
    }

    @Test
    fun `空表登记根组合法深度落入全展开`() {
        var state = ShelfGroupFolder.initial()
        state = ShelfGroupFolder.reduce(state, ShelfGroupFoldEvent.GroupAdded("root", depth = 0))

        assertTrue(state is ShelfGroupFoldState.AllExpanded)
        assertEquals(setOf("root"), (state as ShelfGroupFoldState.AllExpanded).groupKeys)
    }
}
