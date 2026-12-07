package io.legado.app.core.battleformation

import io.legado.app.core.battleformation.order.OrderAction
import io.legado.app.core.battleformation.order.OrderCommand
import io.legado.app.core.battleformation.order.OrderQueue
import io.legado.app.core.battleformation.order.OrderTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * order 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：合法受理、非法闸门（序号 / 目标 / 时间）、先令为准的冲突驳回、
 * 非冲突并行、计数与留痕对账、动作解析。
 */
class OrderQueueTest {

    private fun cmd(seq: Int, action: OrderAction, target: String, atMs: Long = 1000L) =
        OrderCommand(seq = seq, action = action, targetId = target, issuedAtMs = atMs, note = "")

    @Test
    fun `合法指令接受入账`() {
        val queue = OrderQueue()
        val trace = queue.submit(cmd(1, OrderAction.ADVANCE, "unit-a"))
        assertTrue(trace is OrderTrace.Accepted)
        assertEquals(1, queue.acceptedCount)
        assertEquals(0, queue.rejectedIllegalCount)
    }

    @Test
    fun `序号为零按非法拒绝`() {
        val queue = OrderQueue()
        val trace = queue.submit(cmd(0, OrderAction.HOLD, "unit-a"))
        assertTrue(trace is OrderTrace.Rejected)
        assertEquals(OrderTrace.Rejected::class.java, trace::class.java)
    }

    @Test
    fun `负序号按非法拒绝`() {
        val queue = OrderQueue()
        val trace = queue.submit(cmd(-3, OrderAction.HOLD, "unit-a"))
        val rejected = trace as OrderTrace.Rejected
        assertEquals(io.legado.app.core.battleformation.order.RejectKind.ILLEGAL, rejected.kind)
    }

    @Test
    fun `目标空白按非法拒绝`() {
        val queue = OrderQueue()
        val trace = queue.submit(cmd(1, OrderAction.FLANK, "  "))
        val rejected = trace as OrderTrace.Rejected
        assertEquals("受令目标标识为空", rejected.reason)
    }

    @Test
    fun `负时间戳按非法拒绝`() {
        val queue = OrderQueue()
        val bad = OrderCommand(1, OrderAction.RETREAT, "unit-a", issuedAtMs = -1L, note = "")
        val result = queue.submit(bad)
        assertTrue(result is OrderTrace.Rejected)
        assertEquals(1, queue.rejectedIllegalCount)
    }

    @Test
    fun `前进遇撤退先令为准后令被冲突驳回`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.ADVANCE, "unit-a"))
        val clash = queue.submit(cmd(2, OrderAction.RETREAT, "unit-a"))
        val rejected = clash as OrderTrace.Rejected
        assertEquals(io.legado.app.core.battleformation.order.RejectKind.CONFLICT, rejected.kind)
        assertEquals(1, queue.acceptedCount)
    }

    @Test
    fun `突击与固守互斥后令驳回`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.ASSAULT, "unit-b"))
        val clash = queue.submit(cmd(2, OrderAction.HOLD, "unit-b"))
        assertTrue(clash is OrderTrace.Rejected)
        assertEquals(1, queue.rejectedConflictCount)
    }

    @Test
    fun `包抄与固守互斥后令驳回`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.FLANK, "unit-c"))
        val clash = queue.submit(cmd(2, OrderAction.HOLD, "unit-c"))
        assertTrue(clash is OrderTrace.Rejected)
    }

    @Test
    fun `非冲突动作同目标并行接受`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.ADVANCE, "unit-d"))
        val second = queue.submit(cmd(2, OrderAction.FLANK, "unit-d"))
        assertTrue(second is OrderTrace.Accepted)
        assertEquals(2, queue.acceptedCount)
    }

    @Test
    fun `同一动作重复下达仍接受`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.HOLD, "unit-e"))
        val repeat = queue.submit(cmd(2, OrderAction.HOLD, "unit-e"))
        assertTrue(repeat is OrderTrace.Accepted)
        assertEquals(2, queue.acceptedCount)
    }

    @Test
    fun `非法指令不进入已生效表`() {
        val queue = OrderQueue()
        queue.submit(cmd(0, OrderAction.HOLD, "unit-f"))
        assertTrue(queue.acceptedFor("unit-f").isEmpty())
    }

    @Test
    fun `拒绝计数与留痕总数对账一致`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.ADVANCE, "unit-g"))
        queue.submit(cmd(2, OrderAction.RETREAT, "unit-g"))
        queue.submit(cmd(-1, OrderAction.HOLD, "unit-g"))
        assertEquals(1, queue.acceptedCount)
        assertEquals(1, queue.rejectedConflictCount)
        assertEquals(1, queue.rejectedIllegalCount)
        assertEquals(3, queue.traceCount())
    }

    @Test
    fun `拒绝留痕带非空理由`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.ADVANCE, "unit-h"))
        val clash = queue.submit(cmd(2, OrderAction.RETREAT, "unit-h"))
        assertTrue((clash as OrderTrace.Rejected).reason.isNotEmpty())
    }

    @Test
    fun `不同目标互不冲突`() {
        val queue = OrderQueue()
        queue.submit(cmd(1, OrderAction.ADVANCE, "unit-i"))
        val other = queue.submit(cmd(2, OrderAction.RETREAT, "unit-j"))
        assertTrue(other is OrderTrace.Accepted)
        assertEquals(2, queue.acceptedCount)
    }

    @Test
    fun `动作解析未知返回 null`() {
        assertNull(OrderAction.parse("诈降"))
        assertEquals(OrderAction.ASSAULT, OrderAction.parse("突击"))
        assertEquals(OrderAction.FLANK, OrderAction.parse("flank"))
    }
}
