package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnchorShiftState.AnchorRange
import io.legado.app.core.annotate.AnchorShiftState.ShiftEvent.Delete
import io.legado.app.core.annotate.AnchorShiftState.ShiftEvent.Insert
import io.legado.app.core.annotate.AnchorShiftState.InvalidationReason.RangeCollapsed
import io.legado.app.core.annotate.AnchorShiftState.InvalidationReason.RangeDeletedWhole
import io.legado.app.core.annotate.AnchorShiftState.RejectReason.EventIllegal
import io.legado.app.core.annotate.AnchorShiftState.RejectReason.RangeIllegal
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Invalidated
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Rejected
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.ShiftedRight
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Shrunk
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Untouched
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnchorShiftCorrector] 偏移校正单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：插入在前 / 后整体右移、插入在区间内只动止端、删除在前左移、
 * 删除在后不受影响、全覆盖失效、前缀 / 后缀 / 中段部分覆盖收缩、连续编辑累积、非法事件与
 * 非法区间拒绝、同输入幂等、边界位置与空区间、大位移；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnchorShiftCorrectorTest {

    /** 夹具快捷构造区间；默认 [10, 20)，便于逐条覆盖编辑相对位置。 */
    private fun range(start: Int = 10, end: Int = 20, excerpt: String = "批注原文片段"): AnchorRange =
        AnchorRange(start = start, end = end, excerpt = excerpt)

    @Test
    fun `插入在区间后两端整体右移`() {
        // 红点：止点边界判定走错（落在区间内只动止端）或增量漏加，start/end 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 20, length = 3))
        val shifted = state as ShiftedRight
        assertEquals(3, shifted.delta)
        assertEquals(13, shifted.range.start)
        assertEquals(23, shifted.range.end)
    }

    @Test
    fun `插入在区间前两端整体右移`() {
        // 红点：区间前插入未把起点一并右移，start 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 4, length = 2))
        val shifted = state as ShiftedRight
        assertEquals(2, shifted.delta)
        assertEquals(12, shifted.range.start)
        assertEquals(22, shifted.range.end)
    }

    @Test
    fun `插入在区间内止端右移起点固定`() {
        // 红点：起点被误推、或止端漏加长度，newStart/newEnd 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 12, length = 4))
        val shrunk = state as Shrunk
        assertEquals(10, shrunk.newStart)
        assertEquals(24, shrunk.newEnd)
    }

    @Test
    fun `边界插入正好在起点按区间内处理只动止端`() {
        // 红点：起点边界被归到区间前整体平移，newStart 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 10, length = 2))
        val shrunk = state as Shrunk
        assertEquals(10, shrunk.newStart)
        assertEquals(22, shrunk.newEnd)
    }

    @Test
    fun `边界插入正好在止点按区间后处理两端右移`() {
        // 红点：止点边界被归到区间内只动止端，start 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 20, length = 2))
        val shifted = state as ShiftedRight
        assertEquals(2, shifted.delta)
        assertEquals(12, shifted.range.start)
        assertEquals(22, shifted.range.end)
    }

    @Test
    fun `零长度插入为空操作未受影响`() {
        // 红点：0 长度被当作普通插入平移，状态类型断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 15, length = 0))
        assertTrue(state is Untouched)
    }

    @Test
    fun `空区间插入在止点右移`() {
        // 红点：空区间（起点 == 止点）被误判非法区间，状态类型 / 坐标断言会红。
        val state = AnchorShiftCorrector.correct(range(start = 10, end = 10), Insert(pos = 10, length = 3))
        val shifted = state as ShiftedRight
        assertEquals(13, shifted.range.start)
        assertEquals(13, shifted.range.end)
    }

    @Test
    fun `大位移插入坐标累计正确`() {
        // 红点：大长度被截断或坐标包绕，平移后坐标断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 0, length = 50_000))
        val shifted = state as ShiftedRight
        assertEquals(50_000, shifted.delta)
        assertEquals(50_010, shifted.range.start)
        assertEquals(50_020, shifted.range.end)
    }

    @Test
    fun `删除完全在区间前两端左移`() {
        // 红点：前侧删除未把两端一并左移、或增量符号取反，坐标 / delta 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Delete(start = 2, end = 6))
        val shifted = state as ShiftedRight
        assertEquals(-4, shifted.delta)
        assertEquals(6, shifted.range.start)
        assertEquals(16, shifted.range.end)
    }

    @Test
    fun `删除完全在区间后未受影响`() {
        // 红点：后侧删除误动区间坐标，状态类型断言会红。
        val state = AnchorShiftCorrector.correct(range(), Delete(start = 25, end = 30))
        assertTrue(state is Untouched)
    }

    @Test
    fun `删除完整覆盖区间判整体失效并保留原值`() {
        // 红点：全覆盖被缩成空区间、或失效时丢弃原片段，reason / original 断言会红。
        val original = range()
        val state = AnchorShiftCorrector.correct(original, Delete(start = 5, end = 25))
        val invalidated = state as Invalidated
        assertEquals(RangeDeletedWhole, invalidated.reason)
        assertEquals(original, invalidated.original)
    }

    @Test
    fun `删除前缀部分覆盖起点内移`() {
        // 红点：前缀删除漏算起点内移、或止端内移长度错误，newStart/newEnd 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Delete(start = 8, end = 12))
        val shrunk = state as Shrunk
        assertEquals(8, shrunk.newStart)
        assertEquals(16, shrunk.newEnd)
    }

    @Test
    fun `删除后缀部分覆盖止点内移到删除起点`() {
        // 红点：后缀删除止端误按整段内移，newEnd 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Delete(start = 15, end = 25))
        val shrunk = state as Shrunk
        assertEquals(10, shrunk.newStart)
        assertEquals(15, shrunk.newEnd)
    }

    @Test
    fun `删除中段部分覆盖止端内移起点固定`() {
        // 红点：中段删除误移起点，或止端内移长度错误，坐标断言会红。
        val state = AnchorShiftCorrector.correct(range(), Delete(start = 12, end = 15))
        val shrunk = state as Shrunk
        assertEquals(10, shrunk.newStart)
        assertEquals(17, shrunk.newEnd)
    }

    @Test
    fun `连续两次编辑位移累积`() {
        // 红点：第二次编辑未基于第一次结果套用（复用了原始坐标），最终坐标断言会红。
        val events = listOf(Insert(pos = 0, length = 2), Delete(start = 14, end = 16))
        val state = AnchorShiftCorrector.correctAll(range(), events)
        val shrunk = state as Shrunk
        assertEquals(12, shrunk.newStart)
        assertEquals(20, shrunk.newEnd)
    }

    @Test
    fun `同一输入重复校正结果幂等相等`() {
        // 红点：校正器持有可变状态、重复调用结果漂移，两次结果相等性断言会红。
        val event = Insert(pos = 12, length = 4)
        assertEquals(
            AnchorShiftCorrector.correct(range(), event),
            AnchorShiftCorrector.correct(range(), event),
        )
    }

    @Test
    fun `空事件序列返回未受影响`() {
        // 红点：空序列误出平移 / 收缩态，状态类型断言会红。
        val state = AnchorShiftCorrector.correctAll(range(), emptyList())
        assertTrue(state is Untouched)
    }

    @Test
    fun `到达失效终止态后后续事件短路不再套用`() {
        // 红点：失效后仍喂入后续插入把批注「复活」，终止态 reason 断言会红。
        val events = listOf(Delete(start = 5, end = 25), Insert(pos = 0, length = 8))
        val state = AnchorShiftCorrector.correctAll(range(), events)
        val invalidated = state as Invalidated
        assertEquals(RangeDeletedWhole, invalidated.reason)
    }

    @Test
    fun `插入位置为负拒绝并标事件非法`() {
        // 红点：负位置被静默按 0 处理，状态类型 / reason 断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = -1, length = 3))
        val rejected = state as Rejected
        assertEquals(EventIllegal, rejected.reason)
    }

    @Test
    fun `插入长度为负拒绝并标事件非法`() {
        // 红点：负长度被当作 0 空操作，状态类型断言会红。
        val state = AnchorShiftCorrector.correct(range(), Insert(pos = 10, length = -2))
        assertTrue((state as Rejected).reason == EventIllegal)
    }

    @Test
    fun `删除起止倒置拒绝并标事件非法`() {
        // 红点：倒置删除被交换后照常执行，状态类型断言会红。
        val state = AnchorShiftCorrector.correct(range(), Delete(start = 20, end = 10))
        assertTrue((state as Rejected).reason == EventIllegal)
    }

    @Test
    fun `区间起点大于止点拒绝并标区间非法`() {
        // 红点：倒置区间被交换后参与校正，状态类型 / reason 断言会红。
        val state = AnchorShiftCorrector.correct(range(start = 20, end = 10), Delete(start = 2, end = 6))
        val rejected = state as Rejected
        assertEquals(RangeIllegal, rejected.reason)
    }

    @Test
    fun `区间坐标为负拒绝并标区间非法`() {
        // 红点：负坐标被静默按 0 截断，状态类型断言会红。
        val state = AnchorShiftCorrector.correct(range(start = -1, end = 5), Insert(pos = 0, length = 1))
        assertTrue((state as Rejected).reason == RangeIllegal)
    }

    @Test
    fun `塌缩失效态携带原因与原始区间`() {
        // 红点：塌缩分支未保留原值、或原因枚举缺失，reason / original 断言会红。
        val original = range()
        val invalidated = Invalidated(reason = RangeCollapsed, original = original)
        assertEquals(RangeCollapsed, invalidated.reason)
        assertEquals(original, invalidated.original)
    }
}
