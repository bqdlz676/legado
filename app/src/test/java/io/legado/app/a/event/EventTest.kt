package io.legado.app.a.event

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * event 三件（UiEvent / Reducer / EventStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走入队出队主路径，
 * 边界兜空栈与队首查看，非法校验空栈 Dismiss 不抛、不扣成负。
 */
class EventTest {

    /** 正常：Input 事件入队尾，待处理数增长。 */
    @Test
    fun inputEnqueued() {
        val q = Reducer.reduce(EventQueue(), UiEvent.Input("甲"))
        assertEquals(1, q.pendingCount)
    }

    /** 正常：连续两次 Input 按到达顺序保留。 */
    @Test
    fun inputOrderPreserved() {
        var q = EventQueue()
        q = Reducer.reduce(q, UiEvent.Input("甲"))
        q = Reducer.reduce(q, UiEvent.Input("乙"))
        assertEquals(2, q.pendingCount)
        assertEquals("甲", (q.pending[0] as UiEvent.Input).text)
        assertEquals("乙", (q.pending[1] as UiEvent.Input).text)
    }

    /** 正常：Dismiss 弹出队顶（最后一条）。 */
    @Test
    fun dismissPopsTop() {
        var q = Reducer.reduce(EventQueue(), UiEvent.Input("甲"))
        q = Reducer.reduce(q, UiEvent.Input("乙"))
        q = Reducer.reduce(q, UiEvent.Dismiss)
        assertEquals(1, q.pendingCount)
        assertEquals("甲", (q.peek() as UiEvent.Input).text)
    }

    /** 正常：Refresh 为即刻消费事件，不改队列。 */
    @Test
    fun refreshLeavesQueue() {
        val q0 = Reducer.reduce(EventQueue(), UiEvent.Input("甲"))
        val q1 = Reducer.reduce(q0, UiEvent.Refresh)
        assertEquals(q0.pendingCount, q1.pendingCount)
    }

    /** 正常：Retry 为即刻消费事件，不改队列。 */
    @Test
    fun retryLeavesQueue() {
        val q1 = Reducer.reduce(EventQueue(), UiEvent.Retry)
        assertEquals(emptyList<UiEvent>(), q1.pending)
    }

    /** 正常：Load 为即刻消费事件，不改队列。 */
    @Test
    fun loadLeavesQueue() {
        val q0 = Reducer.reduce(EventQueue(), UiEvent.Input("甲"))
        val q1 = Reducer.reduce(q0, UiEvent.Load)
        assertEquals(1, q1.pendingCount)
    }

    /** 非法：空事件栈 Dismiss 不抛异常，状态保持原态。 */
    @Test
    fun dismissOnEmptyNoThrow() {
        val q = Reducer.reduce(EventQueue(), UiEvent.Dismiss)
        assertEquals(emptyList<UiEvent>(), q.pending)
        assertEquals(0, q.pendingCount)
    }

    /** 边界：空栈 peek 返回 null，不抛。 */
    @Test
    fun peekEmptyIsNull() {
        assertNull(EventQueue().peek())
    }

    /** 边界：入队后 peek 指向队顶。 */
    @Test
    fun peekTopAfterInput() {
        val q = Reducer.reduce(EventQueue(), UiEvent.Input("丙"))
        assertEquals("丙", (q.peek() as UiEvent.Input).text)
    }

    /** 边界：逐条 Dismiss 排空后，再 Dismiss 仍是空栈 no-op。 */
    @Test
    fun dismissDrainsThenNoOp() {
        var q = Reducer.reduce(EventQueue(), UiEvent.Input("甲"))
        q = Reducer.reduce(q, UiEvent.Dismiss)
        q = Reducer.reduce(q, UiEvent.Dismiss)
        assertEquals(emptyList<UiEvent>(), q.pending)
    }

    /** 边界：统计空基线三项归零，类型表为空。 */
    @Test
    fun statsEmptyBaselineZero() {
        val s = EventStats.Empty
        assertEquals(0L, s.total)
        assertEquals(0L, s.unconsumed)
        assertEquals(emptyMap<String, Long>(), s.byType)
    }

    /** 正常：入队计未消费，出队扣减，未消费不出现负值。 */
    @Test
    fun statsEnqueueAndConsume() {
        val rec = EventStatsRecorder()
        rec.record(UiEvent.Input("甲"), enqueued = true)
        rec.record(UiEvent.Refresh, enqueued = false)
        rec.consume()
        rec.consume()
        val s = rec.snapshot()
        assertEquals(2L, s.total)
        assertEquals(0L, s.unconsumed)
    }

    /** 正常：按类型计数可对账 Input / Refresh 两路。 */
    @Test
    fun statsByTypeBreakdown() {
        val rec = EventStatsRecorder()
        rec.record(UiEvent.Input("甲"), enqueued = true)
        rec.record(UiEvent.Input("乙"), enqueued = true)
        rec.record(UiEvent.Refresh, enqueued = false)
        val s = rec.snapshot()
        assertEquals(2L, s.byType["Input"])
        assertEquals(1L, s.byType["Refresh"])
        assertNull(s.byType["Load"])
    }
}
