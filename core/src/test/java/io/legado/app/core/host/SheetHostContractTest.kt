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

    @Test
    fun `占屏比例恰等于低段阈值松手保持展开`() {
        // 临界等值一：fraction 恰等于 DISMISS_THRESHOLD 0.15f；判定式为严格 <，等值不关闭。
        var state = openState(listOf("action", "cast"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.15f, 0f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(0f))

        assertTrue("恰等于低段阈值不得关闭", result.next.open)
        assertEquals("未达标回弹到全升锚点", 1f, result.next.progress, 1e-6f)
    }

    @Test
    fun `下甩速度恰等于关闭阈值中段松手保持展开`() {
        // 临界等值二：velocity 恰等于 DISMISS_VELOCITY_PX_PER_SEC 600f；判定式为严格 >，等值不关闭。
        var state = openState(listOf("pronunciation"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.40f, 0f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(600f))

        assertTrue("恰等于速度阈值不得关闭", result.next.open)
        assertEquals("未达标回弹到全升锚点", 1f, result.next.progress, 1e-6f)
    }

    @Test
    fun `占屏比例恰等于高度上限快甩仍保持展开`() {
        // 临界等值三：fraction 恰等于 MAX_HEIGHT_FRACTION 0.60f；第二支要求严格 < 上限，等值不关闭。
        var state = openState(listOf("shuowen"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.60f, 800f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(800f))

        assertTrue("恰等于高度上限不得凭快甩关闭", result.next.open)
        assertEquals("未达标回弹到全升锚点", 1f, result.next.progress, 1e-6f)
    }

    @Test
    fun `收起态拖拽松手均原样早退`() {
        // 未打开态早退：!state.open 时 Drag / Release 均原样返回，不迁移开合进度，也不吞并返回键。
        val slots = listOf("action", "cast")
        val closed = HostState(open = false, progress = 0f, closable = true, contentSlots = slots)

        val dragged = SheetHostReducer.reduce(closed, HostAction.Drag(0.30f, 500f))
        assertFalse("收起态拖拽不展开", dragged.next.open)
        assertEquals("收起态拖拽进度仍为零", 0f, dragged.next.progress, 1e-6f)
        assertEquals("收起态拖拽槽位原样", slots, dragged.next.contentSlots)
        assertFalse("拖拽早退不吞并返回键", dragged.consumeBack)

        val released = SheetHostReducer.reduce(closed, HostAction.Release(900f))
        assertFalse("收起态松手不展开", released.next.open)
        assertEquals("收起态松手进度仍为零", 0f, released.next.progress, 1e-6f)
        assertEquals("收起态松手槽位原样", slots, released.next.contentSlots)
        assertFalse("松手早退不吞并返回键", released.consumeBack)
    }

    @Test
    fun `不可关闭态返回键不吞并且状态原样`() {
        // closable=false 分支：展开但降级不可关时 BackPressed 不吞并，状态原样交还宿主。
        val slots = listOf("action", "timeline")
        val locked = HostState(open = true, progress = 0.80f, closable = false, contentSlots = slots)

        val result = SheetHostReducer.reduce(locked, HostAction.BackPressed)

        assertFalse("不可关闭态返回键不得吞并", result.consumeBack)
        assertTrue("不可关闭态保持展开", result.next.open)
        assertEquals("不可关闭态进度原样", 0.80f, result.next.progress, 1e-6f)
        assertFalse("不可关闭标志原样", result.next.closable)
        assertEquals("不可关闭态槽位原样", slots, result.next.contentSlots)
    }
}
