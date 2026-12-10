package io.legado.app.core.port

import io.legado.app.core.port.InkHostPort.Companion.ALERT_STATE_CORRUPT
import io.legado.app.core.port.InkHostPort.Companion.MAX_UNDO_DEPTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkHostPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住状态快照口径、撤销栈上限常量与字段 / 参数顺序；
 * 不锁生产实现。断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class InkHostPortTest {

    /** 内存桩：持有不可变状态；可注入损坏态以验证告警口径。 */
    private class FakeInkHost : InkHostPort {
        var state = InkHostState(
            strokes = emptyList(),
            tool = InkHostTool("brush", "画笔"),
            undoDepth = 0,
        )
        var corrupt = false
        var lastTool: InkHostTool? = null
        private var lastAlert: String? = null

        override fun snapshot(): InkHostState {
            val clamped = state.copy(undoDepth = state.undoDepth.coerceIn(0, MAX_UNDO_DEPTH))
            state = clamped
            if (corrupt) {
                lastAlert = ALERT_STATE_CORRUPT
                return clamped.copy(strokes = emptyList())
            }
            return clamped
        }

        override fun applyTool(tool: InkHostTool) {
            lastTool = tool
            state = state.copy(tool = tool)
        }

        override fun undo(): InkHostState {
            val depth = (state.undoDepth - 1).coerceAtLeast(0)
            state = state.copy(undoDepth = depth)
            return state
        }

        override fun alertCode(): String? = lastAlert
    }

    private fun sampleStroke(id: String) = InkStroke(
        id = id,
        color = 0x224466,
        width = 2f,
        points = listOf(InkDot(0f, 0f), InkDot(1f, 1f)),
    )

    // ---- 正常口径 ----

    @Test
    fun `snapshot returns stored strokes`() {
        val port = FakeInkHost()
        port.state = port.state.copy(strokes = listOf(sampleStroke("s1")))
        assertEquals(1, port.snapshot().strokes.size)
    }

    @Test
    fun `tool roundtrips through snapshot`() {
        val port = FakeInkHost()
        port.applyTool(InkHostTool("eraser", "橡皮"))
        assertEquals("eraser", port.snapshot().tool.id)
    }

    @Test
    fun `undoDepth roundtrips through snapshot`() {
        val port = FakeInkHost()
        port.state = port.state.copy(undoDepth = 3)
        assertEquals(3, port.snapshot().undoDepth)
    }

    @Test
    fun `applyTool updates current tool`() {
        val port = FakeInkHost()
        val tool = InkHostTool("arrow", "箭头")
        port.applyTool(tool)
        assertEquals(tool, port.lastTool)
    }

    @Test
    fun `undo steps back one depth`() {
        val port = FakeInkHost()
        port.state = port.state.copy(undoDepth = 2)
        val after = port.undo()
        assertEquals(1, after.undoDepth)
    }

    // ---- 边界口径 ----

    @Test
    fun `empty snapshot yields empty stroke list`() {
        val port = FakeInkHost()
        assertTrue(port.snapshot().strokes.isEmpty())
    }

    @Test
    fun `undo with empty state stays at zero depth`() {
        val port = FakeInkHost()
        val after = port.undo()
        assertEquals(0, after.undoDepth)
    }

    @Test
    fun `undoDepth never exceeds the fixed cap`() {
        val port = FakeInkHost()
        port.state = port.state.copy(undoDepth = MAX_UNDO_DEPTH + 7)
        assertTrue(port.snapshot().undoDepth <= MAX_UNDO_DEPTH)
    }

    @Test
    fun `undo cap constant is fixed at fifty`() {
        assertEquals(50, MAX_UNDO_DEPTH)
    }

    @Test
    fun `corrupt snapshot leaves a non blank alert code`() {
        val port = FakeInkHost()
        port.corrupt = true
        port.snapshot()
        assertNotNull(port.alertCode())
        assertTrue(port.alertCode()!!.isNotBlank())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `applyTool argument order is tool only`() {
        val port = FakeInkHost()
        val tool = InkHostTool("line", "直线")
        port.applyTool(tool)
        assertEquals(tool, port.lastTool)
    }

    @Test
    fun `InkHostState positional order is strokes tool undoDepth`() {
        val tool = InkHostTool("brush", "画笔")
        val state = InkHostState(listOf(sampleStroke("s2")), tool, 4)
        assertEquals(1, state.strokes.size)
        assertEquals(tool, state.tool)
        assertEquals(4, state.undoDepth)
    }

    @Test
    fun `InkHostTool positional order is id then label`() {
        val tool = InkHostTool("rect", "矩形")
        assertEquals("rect", tool.id)
        assertEquals("矩形", tool.label)
    }

    @Test
    fun `stroke list keeps insertion order in state`() {
        val port = FakeInkHost()
        val strokes = listOf(sampleStroke("a"), sampleStroke("b"), sampleStroke("c"))
        port.state = port.state.copy(strokes = strokes)
        val saved = port.snapshot().strokes
        assertEquals("a", saved[0].id)
        assertEquals("b", saved[1].id)
        assertEquals("c", saved[2].id)
    }

    @Test
    fun `undoDepth is a scalar independent of stroke count`() {
        val port = FakeInkHost()
        port.state = port.state.copy(
            strokes = listOf(sampleStroke("x"), sampleStroke("y")),
            undoDepth = 6,
        )
        val saved = port.snapshot()
        assertEquals(6, saved.undoDepth)
        assertEquals(2, saved.strokes.size)
    }
}
