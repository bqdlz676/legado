package io.legado.app.core.text.layout.indexflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 索引多栏分列与跨页平衡单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ①–⑪：空词剔出、无页留痕、高度非法回落、规格非法回落单栏、顺序填栏不截断、
 * 超栏高独占、反算摊齐、重试用尽给差、单栏直排、续页残余衔接、统计对账。
 */
class IndexFlowTest {

    private fun entry(term: String, refs: String? = null, refCount: Int = 0, h: Int = 60): Item =
        Item.of(term, refs, refCount, h)

    @Test
    fun `空词判invalid且剔出索引`() {
        val blank = entry("   ", "12", 1)
        val kept = entry("刘备", "12", 1)
        assertTrue(blank.invalid)

        val result = Columnize.columnize(listOf(blank, kept), 2, 200)
        val terms = result.slots.flatMap { it.items }.map { it.term }
        assertFalse(terms.contains("   "))
        assertEquals(listOf("刘备"), terms)
    }

    @Test
    fun `无页码标noRef且条目保留`() {
        val orphan = entry("孟达", null, 0)
        assertTrue(orphan.noRef)
        assertFalse(orphan.invalid)

        val result = Columnize.columnize(listOf(orphan), 2, 200)
        assertEquals(1, result.placedCount)
        assertEquals("孟达", result.slots.first().items.first().term)
    }

    @Test
    fun `高度非法判invalid回落单行高`() {
        val zero = entry("零高", "1", 1, 0)
        val neg = entry("负高", "1", 1, -5)
        assertTrue(zero.invalid)
        assertTrue(neg.invalid)
        assertEquals(Item.FALLBACK_LINE_PX, zero.heightPx)
        assertEquals(Item.FALLBACK_LINE_PX, neg.heightPx)
    }

    @Test
    fun `栏数或栏高非法回落单栏标assumed`() {
        val items = listOf(entry("甲"), entry("乙"))

        val badColumns = Columnize.columnize(items, 0, 200)
        assertTrue(badColumns.invalid)
        assertTrue(badColumns.assumed)
        assertEquals(1, badColumns.columns)

        val badHeight = Columnize.columnize(items, 2, -1)
        assertTrue(badHeight.invalid)
        assertTrue(badHeight.assumed)
        assertEquals(1, badHeight.columns)
    }

    @Test
    fun `顺序填栏条目不跨栏截断`() {
        val items = (1..5).map { entry("词$it", h = 60) }
        val result = Columnize.columnize(items, 2, 130)

        val flattened = result.slots.flatMap { it.items }.map { it.term }
        assertEquals(items.map { it.term }, flattened)

        val eachOnce = result.slots
            .flatMap { it.items }
            .groupBy { it.term }
            .values
            .all { it.size == 1 }
        assertTrue(eachOnce)
    }

    @Test
    fun `超栏高条目独占整栏仍保留`() {
        val tall = entry("长条目", h = 300)
        val short = entry("短条目", h = 40)
        val result = Columnize.columnize(listOf(tall, short), 2, 200)

        assertEquals(2, result.placedCount)
        assertEquals(1, result.overflowCount)
        val overflowSlot = result.slots.first { it.overflow }
        assertEquals(1, overflowSlot.items.size)
        assertEquals("长条目", overflowSlot.items.first().term)
    }

    @Test
    fun `反算下调后末栏不空标balanced`() {
        val items = listOf(entry("一", h = 100), entry("二", h = 100), entry("三", h = 100))
        val result = Balance.balance(items, 2, 250)

        assertEquals(BalanceStatus.BALANCED, result.status)
        assertEquals(3, result.slots.flatMap { it.items }.size)
        assertTrue(result.slots.last { it.items.isNotEmpty() }.usedPx > 0)
    }

    @Test
    fun `重试用尽标uneven且给出最大栏差`() {
        val items = (1..4).map { entry("词$it", h = 100) } + entry("尾", h = 30)
        // limit=1 确定性走尽重试分支；默认 8 趟反算由上一用例覆盖。
        val result = Balance.balance(items, 2, 200, maxAttempts = 1)

        assertEquals(BalanceStatus.UNEVEN, result.status)
        assertTrue(result.maxColumnDiffPx > 0)
    }

    @Test
    fun `单栏直排标singleColumn`() {
        val items = listOf(entry("甲", h = 60), entry("乙", h = 60))
        val result = Balance.balance(items, 1, 200)

        assertEquals(BalanceStatus.SINGLE_COLUMN, result.status)
    }

    @Test
    fun `续页残余起排钳制与整条下移`() {
        val fresh = Continue.continuePage(0, listOf(entry("甲", h = 60)), 2, 200)
        assertTrue(fresh.freshPage)
        assertFalse(fresh.clamped)
        assertEquals(200, fresh.residuePx)

        val clamped = Continue.continuePage(300, listOf(entry("甲", h = 60)), 2, 200)
        assertTrue(clamped.clamped)
        assertEquals(200, clamped.residuePx)

        val pushed = Continue.continuePage(
            50,
            listOf(entry("甲", h = 60), entry("乙", h = 60)),
            2,
            200,
        )
        assertEquals(1, pushed.pushedCount)
        assertEquals(2, pushed.placedCount)
        assertTrue(pushed.slots.first().items.isNotEmpty())
    }

    @Test
    fun `统计计数与输入一致`() {
        val items = listOf(
            entry("甲", "1", 1, 60),
            entry("乙", null, 0, 60),
            entry("", "2", 1, 60),
        )
        val result = Columnize.columnize(items, 2, 200)
        val stats = IndexFlowStats.of(
            entries = items,
            slots = result.slots,
            colHeightPx = 200,
            pageCount = 1,
        )

        assertEquals(3, stats.entryCount)
        assertEquals(2, stats.placedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.noRefCount)
        assertEquals(result.slots.size, stats.columnCount)
        assertTrue(stats.averageOccupancy in 0f..1f)
        assertEquals(0, stats.maxColumnDiffPx)
    }
}
