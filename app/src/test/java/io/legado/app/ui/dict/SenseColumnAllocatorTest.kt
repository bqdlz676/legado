package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SenseColumnAllocator] 分栏分配纯函数单测（纯 JVM，只引 org.junit）。
 *
 * 覆盖：单栏 / 多栏平衡落栏、栏高与条数折算、末栏余量、条数守恒、幂等；六类拒绝逐条各一测；
 * 最小栏高收缩后越界拒绝；常量锚点口径。断言都打到结论类型、拒绝类别、条数、栏高、余量与
 * 触发值，可失败；不引平台 / 视图类型。
 *
 * 夹具口径：单条估高 40、可用高度 200（单栏容量 5 条）、最大栏数 4、最小栏高 40；
 * 各测按需覆写对应输入。
 */
class SenseColumnAllocatorTest {

    private fun allocate(
        senseCount: Int,
        availableHeight: Int = 200,
        perItemHeight: Int = 40,
        maxColumns: Int = 4,
        minColumnHeight: Int = 40,
    ): SenseColumnResult = SenseColumnAllocator.allocate(
        senseCount = senseCount,
        availableHeight = availableHeight,
        perItemHeight = perItemHeight,
        maxColumns = maxColumns,
        minColumnHeight = minColumnHeight,
    )

    private fun asAllocated(result: SenseColumnResult): SenseColumnResult.Allocated {
        assertTrue(result is SenseColumnResult.Allocated)
        return result as SenseColumnResult.Allocated
    }

    private fun asRejected(result: SenseColumnResult): SenseColumnResult.Rejected {
        assertTrue(result is SenseColumnResult.Rejected)
        return result as SenseColumnResult.Rejected
    }

    // ---- 正常路径 ----

    @Test
    fun `single column when senses fit in one column`() {
        val allocated = asAllocated(allocate(senseCount = 3))
        assertEquals(1, allocated.columnCount)
        assertEquals(3, allocated.slots.single().senseCount)
        assertEquals(120, allocated.slots.single().height)
        assertEquals(120, allocated.totalHeight)
        assertEquals(80, allocated.lastColumnRemainder)
    }

    @Test
    fun `multi column balanced counts equal division`() {
        val allocated = asAllocated(allocate(senseCount = 12, maxColumns = 4))
        assertEquals(3, allocated.columnCount)
        assertEquals(listOf(4, 4, 4), allocated.slots.map { it.senseCount })
        assertEquals(12, allocated.senseCount)
    }

    @Test
    fun `multi column remainder counts differ by at most one`() {
        val allocated = asAllocated(allocate(senseCount = 13, maxColumns = 4))
        assertEquals(3, allocated.columnCount)
        assertEquals(listOf(5, 4, 4), allocated.slots.map { it.senseCount })
        assertEquals(13, allocated.slots.sumOf { it.senseCount })
    }

    @Test
    fun `slot height equals count times per item height`() {
        val allocated = asAllocated(allocate(senseCount = 13, maxColumns = 4))
        assertTrue(allocated.slots.all { it.height == it.senseCount * 40 })
        assertEquals(listOf(200, 160, 160), allocated.slots.map { it.height })
    }

    @Test
    fun `last column remainder equals available minus last column height`() {
        val allocated = asAllocated(allocate(senseCount = 12, maxColumns = 4))
        val lastHeight = allocated.slots.last().height
        assertEquals(200 - lastHeight, allocated.lastColumnRemainder)
        assertEquals(40, allocated.lastColumnRemainder)
    }

    @Test
    fun `column count never exceeds max columns`() {
        val allocated = asAllocated(allocate(senseCount = 20, maxColumns = 4))
        assertEquals(4, allocated.columnCount)
        assertTrue(allocated.columnCount <= 4)
    }

    @Test
    fun `total height equals sum of slot heights`() {
        val allocated = asAllocated(allocate(senseCount = 13, maxColumns = 4))
        assertEquals(allocated.slots.sumOf { it.height }, allocated.totalHeight)
        assertEquals(520, allocated.totalHeight)
    }

    @Test
    fun `repeated allocation is idempotent`() {
        val first = asAllocated(allocate(senseCount = 13, maxColumns = 4))
        val second = asAllocated(allocate(senseCount = 13, maxColumns = 4))
        assertEquals(first.columnCount, second.columnCount)
        assertEquals(first.slots.map { it.senseCount }, second.slots.map { it.senseCount })
        assertEquals(first.slots.map { it.height }, second.slots.map { it.height })
        assertEquals(first.lastColumnRemainder, second.lastColumnRemainder)
    }

    // ---- 六类拒绝 ----

    @Test
    fun `reject empty sense count`() {
        val rejected = asRejected(allocate(senseCount = 0))
        assertEquals(SenseColumnRejectKind.EMPTY_SENSES, rejected.offenses.single().kind)
        assertEquals(0, rejected.offenses.single().supplied)
    }

    @Test
    fun `reject negative sense count as empty`() {
        val rejected = asRejected(allocate(senseCount = -1))
        assertEquals(SenseColumnRejectKind.EMPTY_SENSES, rejected.offenses.single().kind)
    }

    @Test
    fun `reject available height zero`() {
        val rejected = asRejected(allocate(senseCount = 5, availableHeight = 0))
        assertEquals(SenseColumnRejectKind.AVAILABLE_HEIGHT_NON_POSITIVE, rejected.offenses.single().kind)
        assertEquals(0, rejected.offenses.single().supplied)
    }

    @Test
    fun `reject available height negative`() {
        val rejected = asRejected(allocate(senseCount = 5, availableHeight = -5))
        assertEquals(SenseColumnRejectKind.AVAILABLE_HEIGHT_NON_POSITIVE, rejected.offenses.single().kind)
    }

    @Test
    fun `reject item height zero`() {
        val rejected = asRejected(allocate(senseCount = 5, perItemHeight = 0))
        assertEquals(SenseColumnRejectKind.ITEM_HEIGHT_NON_POSITIVE, rejected.offenses.single().kind)
        assertEquals(0, rejected.offenses.single().supplied)
    }

    @Test
    fun `reject item height negative`() {
        val rejected = asRejected(allocate(senseCount = 5, perItemHeight = -8))
        assertEquals(SenseColumnRejectKind.ITEM_HEIGHT_NON_POSITIVE, rejected.offenses.single().kind)
    }

    @Test
    fun `reject max columns zero`() {
        val rejected = asRejected(allocate(senseCount = 5, maxColumns = 0))
        assertEquals(SenseColumnRejectKind.COLUMN_LIMIT_INVALID, rejected.offenses.single().kind)
    }

    @Test
    fun `reject max columns exceeding anchor limit`() {
        val rejected = asRejected(allocate(senseCount = 5, maxColumns = 61))
        assertEquals(SenseColumnRejectKind.COLUMN_LIMIT_INVALID, rejected.offenses.single().kind)
        assertEquals(61, rejected.offenses.single().supplied)
    }

    @Test
    fun `reject min column height exceeding available`() {
        val rejected = asRejected(allocate(senseCount = 5, minColumnHeight = 201))
        assertEquals(SenseColumnRejectKind.MIN_HEIGHT_EXCEEDS_AVAILABLE, rejected.offenses.single().kind)
        assertEquals(201, rejected.offenses.single().supplied)
    }

    @Test
    fun `reject single item taller than available height`() {
        val rejected = asRejected(
            allocate(senseCount = 3, availableHeight = 30, perItemHeight = 40, minColumnHeight = 30),
        )
        assertEquals(SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE, rejected.offenses.single().kind)
    }

    @Test
    fun `reject required columns exceeding max columns`() {
        // 单栏容量 5，20 条需 4 栏；最大栏数压到 3，收缩后末栏超高。
        val rejected = asRejected(allocate(senseCount = 20, maxColumns = 3))
        assertEquals(SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE, rejected.offenses.single().kind)
        assertEquals(4, rejected.offenses.single().supplied)
    }

    @Test
    fun `reject when min column height unmet after shrink`() {
        // H=400 容量 10；11 条需 2 栏，每栏 5 条仅 200 高，低于最小栏高 240；
        // 合并到单栏 440 高超可用高度 400，收缩后栏高越界。
        val rejected = asRejected(
            allocate(
                senseCount = 11,
                availableHeight = 400,
                perItemHeight = 40,
                maxColumns = 4,
                minColumnHeight = 240,
            ),
        )
        assertEquals(SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE, rejected.offenses.single().kind)
    }

    // ---- 常量口径 ----

    @Test
    fun `max column count constant anchors to sixty`() {
        assertEquals(60, SenseColumnLimits.MAX_COLUMN_COUNT)
        assertTrue(SenseColumnLimits.MAX_COLUMN_COUNT <= 60)
    }
}
