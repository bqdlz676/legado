package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮选区手柄调整状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：拖起点柄、拖终点柄、起点越终点交换、终点越起点交换、钳到首、钳到尾、最小长度 1 钳回
 * （起点侧 / 终点侧）、超长度拒绝、负位置拒绝、抬手回静止、幂等、连续两次拖动累积、零长度选区
 * 拒绝、初始负位拒绝、初始超长度拒绝、文本长度 1 的拖动、事件归约序列、拒绝态不被后续拖动改写、
 * 交换后抬手归一；断言落到具体端点、手柄、钳回归类与拒绝原因。
 */
class SelectionHandleMachineTest {

    private companion object {
        const val TEXT_LENGTH: Int = 10
        const val BASE_START: Int = 2
        const val BASE_END: Int = 6
    }

    private fun baseIdle(): HandleState.Idle =
        SelectionHandleMachine.idle(BASE_START, BASE_END, TEXT_LENGTH) as HandleState.Idle

    // ---------- 拖动主路径 ----------

    @Test
    fun `drag start handle moves lower bound inward`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.START,
            position = 4,
        )

        assertTrue(state is HandleState.Dragging)
        val dragging = state as HandleState.Dragging
        assertEquals(SelectionHandle.START, dragging.handle)
        assertEquals(4, dragging.start)
        assertEquals(BASE_END, dragging.end)
        assertEquals(4, dragging.draftPosition)
    }

    @Test
    fun `drag end handle moves upper bound inward`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.END,
            position = 8,
        )

        assertTrue(state is HandleState.Dragging)
        val dragging = state as HandleState.Dragging
        assertEquals(SelectionHandle.END, dragging.handle)
        assertEquals(BASE_START, dragging.start)
        assertEquals(8, dragging.end)
        assertEquals(8, dragging.draftPosition)
    }

    // ---------- 越界交换 ----------

    @Test
    fun `start handle crossing end swaps range`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.START,
            position = 8,
        )

        assertTrue(state is HandleState.Swapped)
        val swapped = state as HandleState.Swapped
        assertEquals(BASE_END, swapped.start)
        assertEquals(8, swapped.end)
        assertEquals(SelectionHandle.START, swapped.activeHandle)
    }

    @Test
    fun `end handle crossing start swaps range`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.END,
            position = 1,
        )

        assertTrue(state is HandleState.Swapped)
        val swapped = state as HandleState.Swapped
        assertEquals(1, swapped.start)
        assertEquals(BASE_START, swapped.end)
        assertEquals(SelectionHandle.END, swapped.activeHandle)
    }

    // ---------- 边界钳回 ----------

    @Test
    fun `start handle clamped to head boundary`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.START,
            position = 0,
        )

        assertTrue(state is HandleState.ClampedBack)
        val clamped = state as HandleState.ClampedBack
        assertEquals(ClampKind.HEAD, clamped.kind)
        assertEquals(SelectionHandle.START, clamped.clampedHandle)
        assertEquals(0, clamped.start)
        assertEquals(BASE_END, clamped.end)
        assertEquals(0, clamped.clampedPosition)
    }

    @Test
    fun `end handle clamped to tail boundary`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.END,
            position = TEXT_LENGTH,
        )

        assertTrue(state is HandleState.ClampedBack)
        val clamped = state as HandleState.ClampedBack
        assertEquals(ClampKind.TAIL, clamped.kind)
        assertEquals(SelectionHandle.END, clamped.clampedHandle)
        assertEquals(BASE_START, clamped.start)
        assertEquals(TEXT_LENGTH, clamped.end)
        assertEquals(TEXT_LENGTH, clamped.clampedPosition)
    }

    @Test
    fun `start handle clamped back to minimum length`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.START,
            position = BASE_END,
        )

        assertTrue(state is HandleState.ClampedBack)
        val clamped = state as HandleState.ClampedBack
        assertEquals(ClampKind.MIN_LENGTH, clamped.kind)
        assertEquals(BASE_END - SelectionHandleMachine.MIN_SELECTION_LENGTH, clamped.start)
        assertEquals(BASE_END, clamped.end)
        assertEquals(BASE_END - SelectionHandleMachine.MIN_SELECTION_LENGTH, clamped.clampedPosition)
    }

    @Test
    fun `end handle clamped back to minimum length`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.END,
            position = BASE_START,
        )

        assertTrue(state is HandleState.ClampedBack)
        val clamped = state as HandleState.ClampedBack
        assertEquals(ClampKind.MIN_LENGTH, clamped.kind)
        assertEquals(BASE_START, clamped.start)
        assertEquals(BASE_START + SelectionHandleMachine.MIN_SELECTION_LENGTH, clamped.end)
        assertEquals(
            BASE_START + SelectionHandleMachine.MIN_SELECTION_LENGTH,
            clamped.clampedPosition,
        )
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `position beyond text length is rejected`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.END,
            position = TEXT_LENGTH + 1,
        )

        assertTrue(state is HandleState.Rejected)
        assertEquals(HandleRejectReason.POSITION_OUT_OF_RANGE, (state as HandleState.Rejected).reason)
    }

    @Test
    fun `negative position is rejected`() {
        val state = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.START,
            position = -1,
        )

        assertTrue(state is HandleState.Rejected)
        assertEquals(HandleRejectReason.NEGATIVE_POSITION, (state as HandleState.Rejected).reason)
    }

    @Test
    fun `zero length initial selection is rejected`() {
        val state = SelectionHandleMachine.idle(start = 3, end = 3, textLength = TEXT_LENGTH)

        assertTrue(state is HandleState.Rejected)
        assertEquals(HandleRejectReason.ZERO_LENGTH_SELECTION, (state as HandleState.Rejected).reason)
    }

    @Test
    fun `negative initial endpoint is rejected`() {
        val state = SelectionHandleMachine.idle(start = -1, end = 5, textLength = TEXT_LENGTH)

        assertTrue(state is HandleState.Rejected)
        assertEquals(HandleRejectReason.NEGATIVE_POSITION, (state as HandleState.Rejected).reason)
    }

    @Test
    fun `initial endpoint beyond text length is rejected`() {
        val state = SelectionHandleMachine.idle(start = 2, end = TEXT_LENGTH + 1, textLength = TEXT_LENGTH)

        assertTrue(state is HandleState.Rejected)
        assertEquals(
            HandleRejectReason.POSITION_OUT_OF_RANGE,
            (state as HandleState.Rejected).reason,
        )
    }

    // ---------- 拖动生命周期 ----------

    @Test
    fun `end drag settles back to idle`() {
        val dragging = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.START,
            position = 4,
        )
        val settled = SelectionHandleMachine.endDrag(dragging)

        assertTrue(settled is HandleState.Idle)
        assertEquals(4, (settled as HandleState.Idle).start)
        assertEquals(BASE_END, settled.end)
    }

    @Test
    fun `same position repeated drag is idempotent`() {
        val first = SelectionHandleMachine.move(baseIdle(), SelectionHandle.START, position = 4)
        val second = SelectionHandleMachine.move(first, SelectionHandle.START, position = 4)

        assertEquals(first, second)
    }

    @Test
    fun `two consecutive drags accumulate on current range`() {
        val first = SelectionHandleMachine.move(baseIdle(), SelectionHandle.START, position = 4)
        val second = SelectionHandleMachine.move(first, SelectionHandle.START, position = 1)

        assertTrue(second is HandleState.Dragging)
        val dragging = second as HandleState.Dragging
        assertEquals(1, dragging.start)
        assertEquals(BASE_END, dragging.end)
    }

    @Test
    fun `swapped range settles to idle normalized`() {
        val swapped = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.START,
            position = 8,
        )
        val settled = SelectionHandleMachine.endDrag(swapped)

        assertTrue(settled is HandleState.Idle)
        assertEquals(BASE_END, (settled as HandleState.Idle).start)
        assertEquals(8, settled.end)
    }

    @Test
    fun `rejected state is not mutated by later drag`() {
        val rejected = SelectionHandleMachine.move(
            baseIdle(),
            SelectionHandle.END,
            position = TEXT_LENGTH + 1,
        )
        val later = SelectionHandleMachine.move(rejected, SelectionHandle.START, position = 3)

        assertTrue(later is HandleState.Rejected)
        assertEquals(HandleRejectReason.POSITION_OUT_OF_RANGE, (later as HandleState.Rejected).reason)
    }

    // ---------- 事件归约与短文本 ----------

    @Test
    fun `reduce drag start then drag end follows event sequence`() {
        val started = SelectionHandleMachine.reduce(
            HandleEvent.DragStart(SelectionHandle.END, 7),
            baseIdle(),
        )
        val settled = SelectionHandleMachine.reduce(HandleEvent.DragEnd, started)

        assertTrue(started is HandleState.Dragging)
        assertTrue(settled is HandleState.Idle)
        assertEquals(7, (settled as HandleState.Idle).end)
    }

    @Test
    fun `text length one selection keeps single code unit under drag`() {
        val oneChar = SelectionHandleMachine.idle(start = 0, end = 1, textLength = 1)
        val head = SelectionHandleMachine.move(oneChar, SelectionHandle.START, position = 0)
        val tail = SelectionHandleMachine.move(oneChar, SelectionHandle.END, position = 1)

        assertTrue(head is HandleState.ClampedBack)
        assertEquals(ClampKind.HEAD, (head as HandleState.ClampedBack).kind)
        assertTrue(tail is HandleState.ClampedBack)
        assertEquals(ClampKind.TAIL, (tail as HandleState.ClampedBack).kind)
        assertEquals(1, (tail as HandleState.ClampedBack).end)
    }

    @Test
    fun `idle state stays idle on drag end`() {
        val settled = SelectionHandleMachine.endDrag(baseIdle())

        assertTrue(settled is HandleState.Idle)
        assertEquals(BASE_START, (settled as HandleState.Idle).start)
        assertEquals(BASE_END, settled.end)
    }
}
