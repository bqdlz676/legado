package io.legado.app.core.timeline

import io.legado.app.core.timeline.lane.LaneAssignResult.Empty
import io.legado.app.core.timeline.lane.LaneAssignResult.Invalid
import io.legado.app.core.timeline.lane.LaneAssignResult.Success
import io.legado.app.core.timeline.lane.LaneAssigner
import io.legado.app.core.timeline.lane.LaneConflict
import io.legado.app.core.timeline.lane.LaneEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LaneAssigner] / [LaneConflict] 泳道分道纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空输入出空道、单事件一道、不相交同道、重叠分道、道数=最大并发、
 * 相接不另开道、重叠对排除相接、倒置归一、重复 / 空 id 非法、落道回查一致、确定性可复算、
 * 链式重叠两道。每条用例标注「改坏哪条生产规则会让它红」。
 */
class LaneTest {

    /** 夹具快捷构造事件。 */
    private fun ev(id: String, start: Long, end: Long) = LaneEvent(id, start, end)

    @Test
    fun `空输入出空道不崩溃`() {
        // 红点：空表被当成非法或抛异常，本用例命中非 Empty 即红。
        val result = LaneAssigner.assign(emptyList())
        assertEquals(true, result is Empty)
        assertTrue((result as Empty).reason.isNotBlank())
    }

    @Test
    fun `单事件落一道`() {
        val result = LaneAssigner.assign(listOf(ev("a", 0, 10)))
        assertEquals(true, result is Success)
        val success = result as Success
        assertEquals(1, success.laneCount)
        assertEquals(1, success.lanes[0].size)
    }

    @Test
    fun `不相交两事件同道`() {
        // 红点：前后相接之外的真正不相交区间被多开道，道数 > 1 即红。
        val result = LaneAssigner.assign(listOf(ev("a", 0, 10), ev("b", 12, 20)))
        val success = result as Success
        assertEquals(1, success.laneCount)
        assertEquals(2, success.assignment.size)
    }

    @Test
    fun `重叠两事件分两道`() {
        val result = LaneAssigner.assign(listOf(ev("a", 0, 10), ev("b", 5, 15)))
        val success = result as Success
        assertEquals(2, success.laneCount)
        assertEquals(1, success.lanes[0].size)
        assertEquals(1, success.lanes[1].size)
    }

    @Test
    fun `三事件并发重叠道数等于最大并发`() {
        // 红点：贪心着色多出道或少出道；最大并发 3 而道数 ≠ 3 即红。
        val result = LaneAssigner.assign(
            listOf(ev("a", 0, 10), ev("b", 2, 8), ev("c", 4, 6)),
        )
        assertEquals(3, (result as Success).laneCount)
    }

    @Test
    fun `相接区间同道不另开道`() {
        // 红点：闭区间相接（end == start）被判成重叠另开一道，道数 > 1 即红。
        val result = LaneAssigner.assign(listOf(ev("a", 0, 10), ev("b", 10, 20)))
        assertEquals(1, (result as Success).laneCount)
    }

    @Test
    fun `重叠对清单含真重叠且排除相接`() {
        val pairs = LaneConflict.pairs(
            listOf(ev("a", 0, 10), ev("b", 5, 15), ev("c", 15, 25)),
        )
        assertEquals(1, pairs.size)
        assertEquals("a", pairs[0].a)
        assertEquals("b", pairs[0].b)
        assertTrue(pairs[0].overlapMs > 0)
    }

    @Test
    fun `倒置区间归一后按正确跨度参与分道`() {
        // 红点：倒置区间未归一，起点终点颠倒导致重叠判定错位。
        val result = LaneAssigner.assign(listOf(ev("a", 10, 0)))
        val slot = (result as Success).assignment[0]
        assertEquals(0L, slot.startMs)
        assertEquals(10L, slot.endMs)
    }

    @Test
    fun `重复id判非法并留痕`() {
        val result = LaneAssigner.assign(listOf(ev("a", 0, 10), ev("a", 20, 30)))
        assertEquals(true, result is Invalid)
        assertTrue((result as Invalid).badIds.contains("a"))
    }

    @Test
    fun `空id判非法`() {
        val result = LaneAssigner.assign(listOf(ev("", 0, 10)))
        assertEquals(true, result is Invalid)
    }

    @Test
    fun `落道记录与道清单一致可回查`() {
        val result = LaneAssigner.assign(listOf(ev("a", 0, 10), ev("b", 5, 15)))
        val success = result as Success
        for (slot in success.assignment) {
            assertTrue(success.lanes[slot.lane].contains(slot.eventId))
        }
        assertEquals(2, success.assignment.size)
    }

    @Test
    fun `同输入两次调用结果确定性一致`() {
        // 红点：排序 tie-break 缺失，输出随入参顺序漂移。
        val input = listOf(ev("b", 5, 15), ev("a", 0, 10), ev("c", 0, 6))
        val first = LaneAssigner.assign(input) as Success
        val second = LaneAssigner.assign(input) as Success
        assertEquals(first.lanes, second.lanes)
        assertEquals(first.laneCount, second.laneCount)
    }

    @Test
    fun `链式重叠事件只占两道`() {
        // A 叠 B，B 与 C 相接；最大并发 2，道数应为 2。
        val result = LaneAssigner.assign(
            listOf(ev("a", 0, 10), ev("b", 5, 15), ev("c", 15, 25)),
        )
        assertEquals(2, (result as Success).laneCount)
    }
}
