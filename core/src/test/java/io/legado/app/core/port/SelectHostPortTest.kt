package io.legado.app.core.port

import io.legado.app.core.port.SelectHostPort.Companion.ALERT_RANGE_CORRUPT
import io.legado.app.core.port.SelectHostPort.Companion.CONFLICT_ORDER
import io.legado.app.core.port.SelectHostPort.Companion.PRIORITY_CORNER_LIFT
import io.legado.app.core.port.SelectHostPort.Companion.PRIORITY_LONG_PRESS
import io.legado.app.core.port.SelectHostPort.Companion.PRIORITY_ZOOM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SelectHostPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住选区状态口径、手势冲突优先级顺序与字段 / 参数顺序；
 * 不锁生产实现。断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class SelectHostPortTest {

    /** 内存桩：持有不可变选区状态；可注入损坏态以验证告警口径。 */
    private class FakeSelect : SelectHostPort {
        var state = SelectHostState(SelectHostRange(0, 0), emptyList())
        var corrupt = false
        var lastRange: SelectHostRange? = null
        private var lastAlert: String? = null

        override fun snapshot(): SelectHostState {
            if (corrupt) {
                lastAlert = ALERT_RANGE_CORRUPT
                return SelectHostState(SelectHostRange(0, 0), emptyList())
            }
            return state
        }

        override fun selectRange(range: SelectHostRange) {
            lastRange = range
            state = state.copy(range = range)
        }

        override fun clearSelection() {
            state = SelectHostState(SelectHostRange(0, 0), emptyList())
        }

        override fun alertCode(): String? = lastAlert
    }

    // ---- 正常口径 ----

    @Test
    fun `snapshot returns stored range`() {
        val port = FakeSelect()
        port.selectRange(SelectHostRange(3, 9))
        assertEquals(3, port.snapshot().range.start)
        assertEquals(9, port.snapshot().range.end)
    }

    @Test
    fun `handles roundtrip through snapshot`() {
        val port = FakeSelect()
        val handles = listOf(SelectHandle(0, 12f, 34f), SelectHandle(1, 56f, 78f))
        port.state = port.state.copy(handles = handles)
        assertEquals(2, port.snapshot().handles.size)
    }

    @Test
    fun `handle index roundtrips`() {
        val port = FakeSelect()
        port.state = port.state.copy(handles = listOf(SelectHandle(1, 5f, 6f)))
        assertEquals(1, port.snapshot().handles.first().index)
    }

    @Test
    fun `selectRange updates current range`() {
        val port = FakeSelect()
        val range = SelectHostRange(2, 5)
        port.selectRange(range)
        assertEquals(range, port.lastRange)
    }

    @Test
    fun `clearSelection empties the range`() {
        val port = FakeSelect()
        port.selectRange(SelectHostRange(4, 8))
        port.clearSelection()
        assertEquals(0, port.snapshot().range.start)
        assertEquals(0, port.snapshot().range.end)
    }

    // ---- 边界口径 ----

    @Test
    fun `empty snapshot yields empty handle list`() {
        val port = FakeSelect()
        assertTrue(port.snapshot().handles.isEmpty())
    }

    @Test
    fun `clear after select yields zero width range`() {
        val port = FakeSelect()
        port.selectRange(SelectHostRange(6, 12))
        port.clearSelection()
        val range = port.snapshot().range
        assertEquals(range.start, range.end)
    }

    @Test
    fun `corrupt snapshot leaves a non blank alert code`() {
        val port = FakeSelect()
        port.corrupt = true
        port.snapshot()
        assertNotNull(port.alertCode())
        assertTrue(port.alertCode()!!.isNotBlank())
    }

    @Test
    fun `corrupt alert code matches the declared constant`() {
        val port = FakeSelect()
        port.corrupt = true
        port.snapshot()
        assertEquals(ALERT_RANGE_CORRUPT, port.alertCode())
    }

    @Test
    fun `corrupt snapshot returns empty handle list`() {
        val port = FakeSelect()
        port.state = port.state.copy(handles = listOf(SelectHandle(0, 1f, 2f)))
        port.corrupt = true
        assertTrue(port.snapshot().handles.isEmpty())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `selectRange argument order is range only`() {
        val port = FakeSelect()
        val range = SelectHostRange(1, 7)
        port.selectRange(range)
        assertEquals(range, port.lastRange)
    }

    @Test
    fun `SelectHostRange positional order is start then end`() {
        val range = SelectHostRange(4, 10)
        assertEquals(4, range.start)
        assertEquals(10, range.end)
    }

    @Test
    fun `SelectHandle positional order is index x y`() {
        val handle = SelectHandle(1, 3.5f, 6.5f)
        assertEquals(1, handle.index)
        assertEquals(3.5f, handle.x, 0f)
        assertEquals(6.5f, handle.y, 0f)
    }

    @Test
    fun `conflict order is long press corner lift zoom`() {
        assertEquals(
            listOf(PRIORITY_LONG_PRESS, PRIORITY_CORNER_LIFT, PRIORITY_ZOOM),
            CONFLICT_ORDER,
        )
    }

    @Test
    fun `priority values descend along conflict order`() {
        assertTrue(PRIORITY_LONG_PRESS > PRIORITY_CORNER_LIFT)
        assertTrue(PRIORITY_CORNER_LIFT > PRIORITY_ZOOM)
    }
}
