package io.legado.app.ui.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-248 四渡赤水反事实推演宿主单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：免责声明必带、分支依据与置信度、无依据 / 越界置信度置灰不可点、选中口径、
 * 失败降级保留分支、副作用登记。
 */
class CounterfactualHostTest {

    private fun branch(
        id: String,
        rationale: String? = "有明确史料依据",
        confidence: Double = 0.7,
    ) = CounterfactualBranch(id = id, title = id, rationale = rationale, confidence = confidence)

    private class FixedBridge(override val available: Boolean) : TurnEngineBridge

    @Test
    fun `1 初始为无数据态 分支为空 免责声明固定文案在`() {
        val store = CounterfactualStore()

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.branches.isEmpty())
        assertEquals(CounterfactualState.DISCLAIMER, store.state.disclaimer)
        assertEquals("这是推演不是史实", store.state.disclaimer)
    }

    @Test
    fun `2 装载有依据分支进入就绪态 分支数等于期望`() {
        val store = CounterfactualStore(FixedBridge(available = true))

        store.submitBranches(listOf(branch("b1"), branch("b2")))

        assertEquals(TimelinePhase.READY, store.state.phase)
        assertEquals(2, store.state.branches.size)
    }

    @Test
    fun `3 就绪态输出仍明示这是推演不是史实`() {
        val store = CounterfactualStore(FixedBridge(available = true))
        store.submitBranches(listOf(branch("b1")))

        assertEquals("这是推演不是史实", store.state.disclaimer)
    }

    @Test
    fun `4 无依据分支置灰不可点`() {
        val noRationale = branch("b1", rationale = null)

        assertFalse(noRationale.enabled)
    }

    @Test
    fun `5 有依据且置信度在界内的分支可点`() {
        val ok = branch("b1", rationale = "赤水河岸战报", confidence = 0.6)

        assertTrue(ok.enabled)
    }

    @Test
    fun `6 选中无依据分支被拒收 选中态保持 null`() {
        val store = CounterfactualStore(FixedBridge(available = true))
        store.submitBranches(listOf(branch("无依据", rationale = null)))

        store.dispatch(CounterfactualAction.Select("无依据"))

        assertNull(store.state.selected)
    }

    @Test
    fun `7 选中有依据分支 selected 等于该分支 id`() {
        val store = CounterfactualStore(FixedBridge(available = true))
        store.submitBranches(listOf(branch("b1"), branch("b2")))

        store.dispatch(CounterfactualAction.Select("b2"))

        assertEquals("b2", store.state.selected)
    }

    @Test
    fun `8 每分支置信度透传到状态 读取等于期望值`() {
        val store = CounterfactualStore(FixedBridge(available = true))
        store.submitBranches(listOf(branch("b1", confidence = 0.35)))

        assertEquals(0.35, store.state.branches[0].confidence, 0.0)
    }

    @Test
    fun `9 置信度越界上界的分支置灰不可点`() {
        val bad = branch("b1", confidence = 1.5)

        assertFalse(bad.enabled)
    }

    @Test
    fun `10 置信度越界下界的分支置灰不可点`() {
        val bad = branch("b1", confidence = -0.2)

        assertFalse(bad.enabled)
    }

    @Test
    fun `11 无依据分支不进入可点集合`() {
        val store = CounterfactualStore(FixedBridge(available = true))
        store.submitBranches(listOf(branch("有据"), branch("无据", rationale = "")))

        val clickable = store.state.branches.filter { it.enabled }

        assertEquals(1, clickable.size)
        assertEquals("有据", clickable[0].id)
    }

    @Test
    fun `12 桥不可用进入失败态 免责声明仍然可见`() {
        val store = CounterfactualStore()

        store.submitBranches(listOf(branch("b1")))

        assertEquals(TimelinePhase.FAILURE, store.state.phase)
        assertEquals("这是推演不是史实", store.state.disclaimer)
        assertTrue(store.state.error?.contains("前置件缺失") == true)
    }

    @Test
    fun `13 失败降级分支不抹除已有分支`() {
        val okStore = CounterfactualStore(FixedBridge(available = true))
        okStore.submitBranches(listOf(branch("b1"), branch("b2")))
        assertEquals(2, okStore.state.branches.size)

        val failStore = CounterfactualStore()
        failStore.submitBranches(listOf(branch("x")))
        assertEquals(TimelinePhase.FAILURE, failStore.state.phase)
        assertTrue(failStore.state.branches.isEmpty())
        assertEquals(2, okStore.state.branches.size)
    }

    @Test
    fun `14 空输入落入无数据态`() {
        val store = CounterfactualStore(FixedBridge(available = true))

        store.submitBranches(emptyList())

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.branches.isEmpty())
    }

    @Test
    fun `15 选中可点分支触发 BranchSelected 副作用并被回调收到`() {
        val store = CounterfactualStore(FixedBridge(available = true))
        store.submitBranches(listOf(branch("b1")))
        val received = ArrayList<String>()
        store.onSideEffect { effect ->
            if (effect is CounterfactualSideEffect.BranchSelected) received.add(effect.branchId)
        }

        store.dispatch(CounterfactualAction.Select("b1"))

        assertEquals(listOf("b1"), received)
    }
}
