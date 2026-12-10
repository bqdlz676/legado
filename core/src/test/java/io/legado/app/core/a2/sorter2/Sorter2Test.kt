package io.legado.app.core.a2.sorter2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sorter2 三件（StableSorter2 / Model / SorterStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：多键前列优先；升降序只作用于两边有值的比较；空值位次
 * 与方向正交；全键并列按原始下标稳定保序；本地化比较钩子由上层注入；NaN / 无穷钳 0。
 */
class Sorter2Test {

    /** 测试记录：价格可空模拟空键；年份做第二键。 */
    private data class Item(val label: String, val price: Double?, val year: Int)

    private fun num(raw: Double) = SortKeyValue2.Num2(raw)
    private fun text(raw: String) = SortKeyValue2.Text2(raw)
    private val missing = SortKeyValue2.Missing2

    private fun priceSpec(direction: SortDirection2, nulls: NullPlacement2) =
        SortKeySpec2<Item>(direction, nulls) { it.price?.let { p -> num(p) } ?: missing }

    private fun labelSpec(direction: SortDirection2) =
        SortKeySpec2<Item>(direction, NullPlacement2.LAST) { text(it.label) }

    private fun yearSpec(direction: SortDirection2) =
        SortKeySpec2<Item>(direction, NullPlacement2.LAST) { num(it.year.toDouble()) }

    /** 正例：数值键升序，1.0、2.0、3.0 依次落位。 */
    @Test
    fun numericAscendingOrdersPrices() {
        val items = listOf(Item("c", 3.0, 2020), Item("a", 1.0, 2020), Item("b", 2.0, 2020))
        val outcome = StableSorter2.single(items, priceSpec(SortDirection2.ASC, NullPlacement2.LAST))
        assertEquals(listOf("a", "b", "c"), outcome.ordered.map { it.label })
        assertEquals(SortMark2.PLAIN, outcome.mark)
    }

    /** 正例：数值键降序，3.0、2.0、1.0 依次落位。 */
    @Test
    fun numericDescendingOrdersPrices() {
        val items = listOf(Item("a", 1.0, 2020), Item("c", 3.0, 2020), Item("b", 2.0, 2020))
        val outcome = StableSorter2.single(items, priceSpec(SortDirection2.DESC, NullPlacement2.LAST))
        assertEquals(listOf("c", "b", "a"), outcome.ordered.map { it.label })
    }

    /** 正例：多级键——年份降序优先，同年份价格升序。 */
    @Test
    fun multiKeyPrimaryDescSecondaryAsc() {
        val items = listOf(
            Item("x", 5.0, 2020),
            Item("y", 2.0, 2020),
            Item("z", 9.0, 2019),
        )
        val outcome = StableSorter2.sort(items, listOf(yearSpec(SortDirection2.DESC), priceSpec(SortDirection2.ASC, NullPlacement2.LAST)))
        assertEquals(listOf("y", "x", "z"), outcome.ordered.map { it.label })
        assertEquals(2, outcome.keyCount)
    }

    /** 正例：文本键升序走缺省码点序。 */
    @Test
    fun textAscendingNaturalOrder() {
        val items = listOf(Item("ban", 1.0, 0), Item("apple", 1.0, 0), Item("cherry", 1.0, 0))
        val outcome = StableSorter2.single(items, labelSpec(SortDirection2.ASC))
        assertEquals(listOf("apple", "ban", "cherry"), outcome.ordered.map { it.label })
    }

    /** 正例：文本键降序翻转比较结果。 */
    @Test
    fun textDescendingOrder() {
        val items = listOf(Item("apple", 1.0, 0), Item("ban", 1.0, 0), Item("cherry", 1.0, 0))
        val outcome = StableSorter2.single(items, labelSpec(SortDirection2.DESC))
        assertEquals(listOf("cherry", "ban", "apple"), outcome.ordered.map { it.label })
    }

    /** 边界：空值位次 FIRST，缺价格记录落首段，不被降序翻到末尾。 */
    @Test
    fun nullsFirstPutsMissingAhead() {
        val items = listOf(Item("paid", 3.0, 0), Item("free", null, 0), Item("mid", 2.0, 0))
        val outcome = StableSorter2.single(items, priceSpec(SortDirection2.ASC, NullPlacement2.FIRST))
        assertEquals(listOf("free", "mid", "paid"), outcome.ordered.map { it.label })
        assertEquals(1, outcome.missingCount)
        assertEquals(SortMark2.ASSUMED, outcome.mark)
    }

    /** 边界：空值位次 LAST，缺价格记录落末段。 */
    @Test
    fun nullsLastPutsMissingBehind() {
        val items = listOf(Item("free", null, 0), Item("paid", 3.0, 0), Item("mid", 2.0, 0))
        val outcome = StableSorter2.single(items, priceSpec(SortDirection2.ASC, NullPlacement2.LAST))
        assertEquals(listOf("mid", "paid", "free"), outcome.ordered.map { it.label })
    }

    /** 正例：全键并列保持入参相对次序，并列对数记 1。 */
    @Test
    fun equalKeysKeepOriginalOrder() {
        val items = listOf(Item("first", 5.0, 2020), Item("second", 5.0, 2020))
        val outcome = StableSorter2.sort(items, listOf(priceSpec(SortDirection2.ASC, NullPlacement2.LAST), yearSpec(SortDirection2.ASC)))
        assertEquals(listOf("first", "second"), outcome.ordered.map { it.label })
        assertEquals(1, outcome.tieCount)
    }

    /** 正例：本地化钩子按字长比较，上层口径注入后内核按钩子结果落位。 */
    @Test
    fun localizedComparatorHookHonored() {
        val items = listOf(Item("aa", 1.0, 0), Item("b", 1.0, 0), Item("ccc", 1.0, 0))
        val byLength: (String, String) -> Int = { a, b -> a.length.compareTo(b.length) }
        val outcome = StableSorter2.single(items, labelSpec(SortDirection2.ASC), byLength)
        assertEquals(listOf("b", "aa", "ccc"), outcome.ordered.map { it.label })
    }

    /** 正例：数值并列时第二文本键裁决。 */
    @Test
    fun numericTiesBrokenBySecondaryText() {
        val items = listOf(Item("beta", 4.0, 0), Item("alpha", 4.0, 0))
        val outcome = StableSorter2.sort(items, listOf(priceSpec(SortDirection2.ASC, NullPlacement2.LAST), labelSpec(SortDirection2.ASC)))
        assertEquals(listOf("alpha", "beta"), outcome.ordered.map { it.label })
    }

    /** 边界：空记录序列合法，返空回执且标记 PLAIN。 */
    @Test
    fun emptyRecordListReturnsEmptyPlain() {
        val outcome = StableSorter2.sort(emptyList(), listOf(priceSpec(SortDirection2.ASC, NullPlacement2.LAST)))
        assertTrue(outcome.ordered.isEmpty())
        assertEquals(0, outcome.missingCount)
        assertEquals(SortMark2.PLAIN, outcome.mark)
    }

    /** 边界：第一键两边都缺，落空相等后下钻第二键裁决；空键记录记推定态。 */
    @Test
    fun bothMissingFallThroughToNextKey() {
        val items = listOf(Item("b", null, 2020), Item("a", null, 2019))
        val outcome = StableSorter2.sort(items, listOf(priceSpec(SortDirection2.ASC, NullPlacement2.FIRST), yearSpec(SortDirection2.ASC)))
        assertEquals(listOf("a", "b"), outcome.ordered.map { it.label })
        assertEquals(2, outcome.missingCount)
        assertEquals(SortMark2.ASSUMED, outcome.mark)
    }

    /** 边界：跨族取值按族序确定性落位，数值族先于文本族。 */
    @Test
    fun mixedFamilyOrderIsDeterministic() {
        val numSpec = SortKeySpec2<Item>(SortDirection2.ASC, NullPlacement2.LAST) {
            if (it.year == 1) num(5.0) else text("5")
        }
        val items = listOf(Item("text-side", 1.0, 2), Item("num-side", 1.0, 1))
        val outcome = StableSorter2.single(items, numSpec)
        assertEquals(listOf("num-side", "text-side"), outcome.ordered.map { it.label })
    }

    /** 非法收口：空规格判 INVALID，原样返回不重排，键数记 0。 */
    @Test
    fun emptySpecsReturnsInvalidOriginalOrder() {
        val items = listOf(Item("b", 2.0, 0), Item("a", 1.0, 0))
        val outcome = StableSorter2.sort(items, emptyList())
        assertEquals(listOf("b", "a"), outcome.ordered.map { it.label })
        assertEquals(0, outcome.keyCount)
        assertEquals(SortMark2.INVALID, outcome.mark)
    }

    /** 非法收口：NaN 数值钳到 0.0 并标 CLAMPED；统计快照三态对账。 */
    @Test
    fun nanNumericClampedToZeroAndStatsRecorded() {
        val items = listOf(Item("nan-side", Double.NaN, 0), Item("zero-side", 0.0, 0))
        val outcome = StableSorter2.single(items, priceSpec(SortDirection2.ASC, NullPlacement2.LAST))
        // NaN 钳 0.0 后与 0.0 并列，稳定保序：nan-side 先出。
        assertEquals(listOf("nan-side", "zero-side"), outcome.ordered.map { it.label })
        assertEquals(SortMark2.CLAMPED, outcome.mark)

        val recorder = SorterStats2Recorder()
        recorder.record(outcome)
        recorder.record(StableSorter2.sort<Item>(emptyList(), emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(SorterStats2.Empty.rounds, 0)
    }
}
