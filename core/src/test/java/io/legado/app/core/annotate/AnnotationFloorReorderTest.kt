package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.AuthorKeyEmptyRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.DuplicateAnchorRejected
import io.legado.app.core.annotate.AnnotationReorderState.MAX_COORDINATE
import io.legado.app.core.annotate.AnnotationReorderState.MAX_FLOOR_COUNT
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.OffsetOutOfRangeRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.OverLimitRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderEvent
import io.legado.app.core.annotate.AnnotationReorderState.ReorderFloor
import io.legado.app.core.annotate.AnnotationReorderState.ReorderedFloor
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.ReversedOffsetRejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationFloorReorder] 批注回复楼层按正文位置重排单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按正文起点稳定排序、同偏移按原序号保序、新序号自 1 连续、回报被
 * 移动条数与逐条位移、跨度 = 止 - 起；空批 / 偏移倒置 / 偏移越界 / 锚点重复 / 超上限 / 作者键空
 * 整批拒绝并带明细；幂等、单楼、大样本抽样、确定序不依赖输入原序或 hash 序；每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class AnnotationFloorReorderTest {

    /** 夹具快捷构造楼层；默认作者「砚秋」，区间随原序号可辨识。 */
    private fun floor(
        originalFloor: Int,
        start: Int,
        end: Int,
        authorKey: String = "砚秋",
    ): ReorderFloor = ReorderFloor(
        originalFloor = originalFloor,
        start = start,
        end = end,
        authorKey = authorKey,
    )

    /** 取已重排结果；拒绝态直接判红并带出原因。 */
    private fun reordered(result: ReorderState): ReorderState.Reordered {
        assertTrue("应为已重排态，实际 $result", result is ReorderState.Reordered)
        return result as ReorderState.Reordered
    }

    /** 取拒绝态；已重排直接判红。 */
    private fun rejected(result: ReorderState): ReorderState.Rejected {
        assertTrue("应为拒绝态，实际 $result", result is ReorderState.Rejected)
        return result as ReorderState.Rejected
    }

    @Test
    fun `已有序输入次序不变且位移全为零`() {
        // 改坏定序稳定性：把同起点兜底键换成 hash 序，原位序列可能被打乱。
        val input = listOf(
            floor(1, 0, 10),
            floor(2, 20, 30),
            floor(3, 40, 50),
        )
        val result = reordered(AnnotationFloorReorder.reorder(input))

        assertEquals(listOf(1, 2, 3), result.entries.map { it.originalFloor })
        assertEquals(0, result.movedCount)
        assertTrue(result.entries.all { it.shift == 0 })
    }

    @Test
    fun `两楼按正文位置互换`() {
        // 改坏起点升序：第二条（更靠前）应排到第一。
        val input = listOf(
            floor(1, 40, 50),
            floor(2, 10, 20),
        )
        val result = reordered(AnnotationFloorReorder.reorder(input))

        assertEquals(listOf(2, 1), result.entries.map { it.originalFloor })
        assertEquals(2, result.movedCount)
    }

    @Test
    fun `同偏移按原序号保序`() {
        // 改坏平局兜底：同起点不按原序号升序，保序口径被破坏。
        val input = listOf(
            floor(3, 10, 30),
            floor(1, 10, 20),
            floor(2, 10, 25),
        )
        val result = reordered(AnnotationFloorReorder.reorder(input))

        assertEquals(listOf(1, 2, 3), result.entries.map { it.originalFloor })
    }

    @Test
    fun `新序号自一起连续`() {
        // 改坏连续落号：新序号出现跳号 / 重号。
        val input = listOf(
            floor(5, 60, 70),
            floor(2, 10, 20),
            floor(8, 40, 50),
            floor(3, 30, 40),
        )
        val result = reordered(AnnotationFloorReorder.reorder(input))

        assertEquals(listOf(1, 2, 3, 4), result.entries.map { it.newFloor })
    }

    @Test
    fun `移动条数只统计序号变化的楼层`() {
        // 改坏 movedCount 口径：原位楼层被误计入移动。
        val input = listOf(
            floor(1, 0, 10),
            floor(2, 40, 50),
            floor(3, 20, 30),
        )
        val result = reordered(AnnotationFloorReorder.reorder(input))

        assertEquals(2, result.movedCount)
        assertEquals(0, result.entries.first { it.originalFloor == 1 }.shift)
    }

    @Test
    fun `位移量等于新序号减原序号并带正负号`() {
        // 改坏 shift 口径：符号或量级算错，前移 / 后移方向反掉。
        val input = listOf(
            floor(1, 40, 50),
            floor(2, 10, 20),
        )
        val result = reordered(AnnotationFloorReorder.reorder(input))

        val first = result.entries.first { it.originalFloor == 1 }
        val second = result.entries.first { it.originalFloor == 2 }
        // 按起点定序：orig2(start 10) 落新序号 1，orig1(start 40) 落新序号 2（AnnotationFloorReorder.kt:96-100）
        assertEquals(2, first.newFloor)
        assertEquals(1, first.shift)
        assertEquals(1, second.newFloor)
        assertEquals(-1, second.shift)
    }

    @Test
    fun `跨度等于止点减起点`() {
        // 改坏 span 口径：跨度算成绝对值 / 含端点长度。
        val input = listOf(floor(1, 10, 34))
        val result = reordered(AnnotationFloorReorder.reorder(input))

        assertEquals(24, result.entries.single().span)
    }

    @Test
    fun `锚点重复整批拒绝并带回重复明细`() {
        // 改坏重复闸：同区间两条被放行，无法按位置区分。
        val input = listOf(
            floor(1, 10, 20, "砚秋"),
            floor(2, 10, 20, "松云"),
        )
        val result = rejected(AnnotationFloorReorder.reorder(input))

        val duplicate = (result as DuplicateAnchorRejected).duplicates.single()
        assertEquals(10, duplicate.start)
        assertEquals(20, duplicate.end)
        assertEquals(listOf(1, 2), duplicate.originalFloors)
        assertTrue(result.reason.isNotBlank())
    }

    @Test
    fun `偏移倒置整批拒绝并带回涉事楼层`() {
        // 改坏倒置闸：起点 > 止点的脏区间被参与排序。
        val input = listOf(
            floor(1, 10, 20),
            floor(2, 30, 12),
        )
        val result = rejected(AnnotationFloorReorder.reorder(input))

        val violation = (result as ReversedOffsetRejected).violations.single()
        assertEquals(2, violation.originalFloor)
        assertEquals(30, violation.start)
        assertEquals(12, violation.end)
    }

    @Test
    fun `负偏移与超上界偏移均判越界拒绝`() {
        // 改坏越界闸：负坐标 / 超百万坐标被静默包绕参与排序。
        val input = listOf(
            floor(1, -5, 10),
            floor(2, MAX_COORDINATE + 1, MAX_COORDINATE + 9),
        )
        val result = rejected(AnnotationFloorReorder.reorder(input))

        val outOfRange = result as OffsetOutOfRangeRejected
        assertEquals(listOf(1, 2), outOfRange.violations.map { it.originalFloor })
        assertEquals(MAX_COORDINATE, outOfRange.limit)
    }

    @Test
    fun `空楼层列表拒绝`() {
        // 改坏空批闸：空输入落已重排空态而非封闭拒绝。
        val result = rejected(AnnotationFloorReorder.reorder(emptyList()))

        assertTrue(result is ReorderState.EmptyFloorRejected)
        assertTrue(result.reason.isNotBlank())
    }

    @Test
    fun `作者键空白拒绝并带回涉事楼层`() {
        // 改坏作者闸：空白作者键被放行，发言者无法指认。
        val input = listOf(
            floor(1, 10, 20, "砚秋"),
            floor(2, 30, 40, "   "),
        )
        val result = rejected(AnnotationFloorReorder.reorder(input))

        assertEquals(listOf(2), (result as AuthorKeyEmptyRejected).offendingFloors)
    }

    @Test
    fun `楼层数超上限整批拒绝`() {
        // 改坏条数闸：超限批次被静默截断参与重排。
        val input = (1..MAX_FLOOR_COUNT + 1).map { i ->
            floor(i, i * 10, i * 10 + 5)
        }
        val result = rejected(AnnotationFloorReorder.reorder(input))

        val overLimit = result as OverLimitRejected
        assertEquals(MAX_FLOOR_COUNT + 1, overLimit.count)
        assertEquals(MAX_FLOOR_COUNT, overLimit.limit)
    }

    @Test
    fun `单楼原位保留`() {
        // 改坏单楼口径：唯一一条被错算成移动。
        val result = reordered(AnnotationFloorReorder.reorder(listOf(floor(1, 100, 120))))

        val entry = result.entries.single()
        assertEquals(1, entry.newFloor)
        assertEquals(1, entry.originalFloor)
        assertEquals(0, entry.shift)
        assertEquals(0, result.movedCount)
    }

    @Test
    fun `已重排结果再重排幂等不变`() {
        // 改坏幂等口径：二次重排把序列打乱或新序号重排错位。
        val first = reordered(
            AnnotationFloorReorder.reorder(
                listOf(
                    floor(1, 40, 50),
                    floor(2, 10, 20),
                    floor(3, 30, 40),
                ),
            ),
        )
        val replay = first.entries.map {
            floor(it.newFloor, it.start, it.end, it.authorKey)
        }
        val second = reordered(AnnotationFloorReorder.reorder(replay))

        assertEquals(first.entries.map { it.start }, second.entries.map { it.start })
        assertEquals(first.entries.map { it.newFloor }, second.entries.map { it.newFloor })
        assertEquals(0, second.movedCount)
    }

    @Test
    fun `大样本按起点排定且序号连续`() {
        // 改坏大规模定序：百条样本出现逆序 / 跳号。
        val n = 100
        val input = (1..n).map { i ->
            floor(originalFloor = n - i + 1, start = i * 10, end = i * 10 + 6)
        }
        val result = reordered(AnnotationFloorReorder.reorder(input))

        assertEquals(n, result.entries.size)
        assertEquals((1..n).toList(), result.entries.map { it.newFloor })
        val starts = result.entries.map { it.start }
        assertEquals(starts.sorted(), starts)
        // 抽样：首条起点 10、末条起点 1000（start = i*10，i=100）。
        assertEquals(10, result.entries.first().start)
        assertEquals(1000, result.entries.last().start)
    }

    @Test
    fun `确定序：输入倒序与正序产出同一结果`() {
        // 改坏确定性：结果依赖输入原序或 hash 序，两次调用序列不一致。
        val forward = listOf(
            floor(1, 10, 20),
            floor(2, 30, 40),
            floor(3, 50, 60),
        )
        val backward = forward.reversed()
        val a = reordered(AnnotationFloorReorder.reorder(forward))
        val b = reordered(AnnotationFloorReorder.reorder(backward))

        assertEquals(a.entries, b.entries)
        assertEquals(a.movedCount, b.movedCount)
    }

    @Test
    fun `追溯事件先记批次后记落定`() {
        // 改坏事件流：缺批次 / 落定记录，或次序颠倒。
        val result = reordered(
            AnnotationFloorReorder.reorder(
                listOf(floor(1, 10, 20), floor(2, 30, 40)),
            ),
        )

        assertTrue(result.events.first() is ReorderEvent.BatchProvided)
        val resolved = result.events.last() as ReorderEvent.Resolved
        assertEquals(2, resolved.floorCount)
        assertEquals(0, resolved.movedCount)
    }

    @Test
    fun `拒绝态原因短句非空且明细可核对`() {
        // 改坏拒绝明细：原因空白或涉事清单丢失，上层无法核对脏数据。
        val result = rejected(
            AnnotationFloorReorder.reorder(listOf(floor(1, 20, 10))),
        )

        assertTrue(result.reason.length >= 4)
        assertFalse(result.reason.contains("null"))
    }
}
