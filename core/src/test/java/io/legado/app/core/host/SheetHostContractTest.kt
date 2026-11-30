package io.legado.app.core.host

import io.legado.app.core.host.SheetHostContract.HostAction
import io.legado.app.core.host.SheetHostContract.HostState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U6 半屏 Sheet 交互状态机单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 断言全部针对真实状态值：开合标志、展开进度、返回键吞并标记、内容槽顺序；
 * 不写恒真断言。迁移口径沿用既有 `HalfSheetAnchors.shouldDismiss`
 * （`HalfSheetModel.kt:75-79`），阈值常数镜像见 [SheetHostContract.Contract]。
 */
class SheetHostContractTest {

    private fun openState(slots: List<String>) = HostState(
        open = true,
        progress = 1f,
        closable = true,
        contentSlots = slots,
    )

    @Test
    fun `drag below threshold then release closes sheet`() {
        // ① 拖拽占屏比例低于 0.15 阈值、慢速松手 → 关闭态。
        var state = openState(listOf("action", "cast"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.10f, 0f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(0f))

        assertFalse("低阈值松手必须转关闭态", result.next.open)
        assertEquals("关闭态进度归 0", 0f, result.next.progress, 1e-6f)
    }

    @Test
    fun `drag above threshold slow release springs back to open`() {
        // ② 中段高度 + 慢速松手、未过阈值 → 回弹到全升锚点，不关闭。
        var state = openState(listOf("pronunciation", "shuowen"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.50f, 100f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(100f))

        assertTrue("未过阈值必须回弹保持展开", result.next.open)
        assertEquals("回弹进度回到全升 1", 1f, result.next.progress, 1e-6f)
    }

    @Test
    fun `back pressed while open is consumed and transitions to closed`() {
        // ③ 展开态按返回键：吞并返回键（不上溯宿主），同时转关闭态。
        val openResult = SheetHostReducer.reduce(openState(listOf("action")), HostAction.BackPressed)
        assertTrue("展开态返回键必须被吞并", openResult.consumeBack)
        assertFalse("吞并后必须转关闭态", openResult.next.open)

        // 反向边界：收起态按返回键不吞并，状态原样交还宿主。
        val closedResult = SheetHostReducer.reduce(HostState.Closed, HostAction.BackPressed)
        assertFalse("收起态返回键不得吞并", closedResult.consumeBack)
        assertFalse("收起态保持关闭", closedResult.next.open)
    }

    @Test
    fun `content slot order survives close and reopen`() {
        // ④ §5.4 关闭后状态不变：开合前后内容槽顺序逐项相等，不丢槽、不重排。
        val slots = listOf("action", "cast", "timeline", "archive", "doublets")
        var state = openState(slots)

        state = SheetHostReducer.reduce(state, HostAction.Close).next
        assertEquals("关闭后槽位顺序不变", slots, state.contentSlots)

        state = SheetHostReducer.reduce(state, HostAction.Open).next
        assertEquals("重开后槽位顺序仍与打开前一致", slots, state.contentSlots)
    }

    @Test
    fun `fast fling at mid height dismisses sheet`() {
        // 补充边界：中段高度下快速下甩（速度超 600 px/s）→ 关闭，口径同 shouldDismiss 第二支。
        var state = openState(listOf("action"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.40f, 800f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(800f))

        assertFalse("快速下甩必须关闭", result.next.open)
    }
}
