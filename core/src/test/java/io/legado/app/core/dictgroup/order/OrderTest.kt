package io.legado.app.core.dictgroup.order

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BucketOrderer] 组内排序单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：词面字典序、同名按显式来源序、未列入来源垫底、来源优先级兜底、
 * 重复项保留首现、空白剔除、空桶剔除、等值原始下标兜底、确定性、画像累计；每条用例标注改坏哪条规则会红。
 */
class OrderTest {

    /** 取 Ordered 分支；非该态直接红，避免空断言。 */
    private fun ordered(result: OrderOutcome): OrderOutcome.Ordered {
        assertTrue(result is OrderOutcome.Ordered)
        return result as OrderOutcome.Ordered
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: OrderOutcome): OrderOutcome.Empty {
        assertTrue(result is OrderOutcome.Empty)
        return result as OrderOutcome.Empty
    }

    private fun item(index: Int, word: String?, source: String = "dictA", rank: Int = 1) =
        OrderItem(originalIndex = index, word = word, sourceId = source, sourceRank = rank)

    private fun bucket(groupKey: String, vararg items: OrderItem) =
        OrderBucketInput(groupKey = groupKey, items = items.toList())

    // ---- 排序键 ----

    /** 词面按字典序升序；改坏主排序键会红。 */
    @Test
    fun wordsSortedAscending() {
        val result = ordered(
            BucketOrderer.order(
                listOf(bucket("g1", item(0, "banana"), item(1, "apple"), item(2, "cherry"))),
            ),
        )
        assertEquals(listOf("apple", "banana", "cherry"), result.buckets.first().entries.map { it.word })
    }

    /** 同名条目按显式来源序位次排前；改坏来源序口径会红。 */
    @Test
    fun sameWordFollowsExplicitSourceOrder() {
        val result = ordered(
            BucketOrderer.order(
                listOf(bucket("g1", item(0, "春秋", "dictB"), item(1, "春秋", "dictA"))),
                sourceOrder = listOf("dictA", "dictB"),
            ),
        )
        assertEquals(listOf("dictA", "dictB"), result.buckets.first().entries.map { it.sourceId })
    }

    /** 无显式来源序时，同名按来源优先级码升序；改坏兜底键会红。 */
    @Test
    fun sameWordFallsBackToSourceRank() {
        val result = ordered(
            BucketOrderer.order(
                listOf(bucket("g1", item(0, "春秋", "dictA", rank = 5), item(1, "春秋", "dictB", rank = 1))),
            ),
        )
        assertEquals(listOf("dictB", "dictA"), result.buckets.first().entries.map { it.sourceId })
    }

    /** 来源序未列入的来源位次垫底；改坏未知来源兜底会红。 */
    @Test
    fun unknownSourceRanksAfterKnown() {
        val result = ordered(
            BucketOrderer.order(
                listOf(bucket("g1", item(0, "春秋", "dictC"), item(1, "春秋", "dictA"))),
                sourceOrder = listOf("dictA"),
            ),
        )
        assertEquals(listOf("dictA", "dictC"), result.buckets.first().entries.map { it.sourceId })
    }

    // ---- 重复剔除 ----

    /** 同词面 + 同来源判重复，保留首现，后到记重复留痕；改坏重复剔除会红。 */
    @Test
    fun duplicateKeepsFirstOccurrence() {
        val result = ordered(
            BucketOrderer.order(
                listOf(bucket("g1", item(0, "春秋", "dictA"), item(1, "春秋", "dictA"))),
            ),
        )
        assertEquals(1, result.buckets.first().entries.size)
        assertEquals(1, result.trace.duplicates.size)
        assertEquals(1, result.trace.duplicates.first().duplicateIndex)
        assertEquals(0, result.trace.duplicates.first().keptIndex)
    }

    /** 同词面不同来源均保留，不被误判重复；改坏去重键口径会红。 */
    @Test
    fun sameWordDifferentSourceBothKept() {
        val result = ordered(
            BucketOrderer.order(
                listOf(bucket("g1", item(0, "春秋", "dictA"), item(1, "春秋", "dictB"))),
            ),
        )
        assertEquals(2, result.buckets.first().entries.size)
        assertEquals(0, result.trace.duplicates.size)
    }

    // ---- 空态与空桶 ----

    /** 空白 / null 词面剔入留痕、不占位；改坏空白剔除会红。 */
    @Test
    fun blankItemsDroppedWithTrace() {
        val result = ordered(
            BucketOrderer.order(
                listOf(bucket("g1", item(0, null), item(1, "　 "), item(2, "春秋"))),
            ),
        )
        assertEquals(2, result.trace.droppedBlanks.size)
        assertEquals(1, result.buckets.sumOf { it.entries.size })
    }

    /** 全部条目剔空后落空态并带回空白留痕；改坏全空兜底会红。 */
    @Test
    fun allBlankGoesEmpty() {
        val result = empty(
            BucketOrderer.order(listOf(bucket("g1", item(0, ""), item(1, null)))),
        )
        assertTrue(result.reason.isNotEmpty())
        assertEquals(2, result.droppedBlanks.size)
    }

    /** 剔完无存活条目的桶被剔除并计数；改坏空桶剔除会红。 */
    @Test
    fun emptyBucketDroppedAndCounted() {
        val result = ordered(
            BucketOrderer.order(
                listOf(
                    bucket("empty", item(0, null), item(1, "　 ")),
                    bucket("alive", item(2, "春秋", "dictA")),
                ),
            ),
        )
        assertEquals(1, result.trace.droppedEmptyBuckets)
        assertEquals(1, result.buckets.size)
        assertEquals("alive", result.buckets.first().groupKey)
    }

    /** 空输入落空态，空白留痕为 0；改坏空输入口径会红。 */
    @Test
    fun emptyInputGoesEmptyWithNoBlanks() {
        val result = empty(BucketOrderer.order(emptyList()))
        assertEquals(0, result.droppedBlanks.size)
        assertTrue(result.reason.isNotEmpty())
    }

    // ---- 确定性与画像 ----

    /** 同名同优先级时按来源标识字典序兜底；改坏来源标识次序键会红。 */
    @Test
    fun sameWordDifferentSourceIdSortedBySourceId() {
        val result = ordered(
            BucketOrderer.order(
                listOf(
                    bucket("g1", item(2, "春秋", "dictB", rank = 1), item(0, "春秋", "dictA", rank = 1)),
                ),
            ),
        )
        assertEquals(listOf("dictA", "dictB"), result.buckets.first().entries.map { it.sourceId })
    }

    /** 同输入两次调用结论逐字段一致；改坏确定性排序会红。 */
    @Test
    fun repeatedOrderingDeterministic() {
        val input = listOf(bucket("g1", item(0, "banana"), item(1, "apple"), item(2, "cherry")))
        val first = BucketOrderer.order(input)
        val second = BucketOrderer.order(input)
        assertEquals(
            (first as OrderOutcome.Ordered).buckets.first().entries.map { it.word },
            (second as OrderOutcome.Ordered).buckets.first().entries.map { it.word },
        )
    }

    /** 画像累计：排序 / 空态两轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = OrderStatsRecorder()
        recorder.record(
            BucketOrderer.order(listOf(bucket("g1", item(0, "春秋", "dictA")))),
        )
        recorder.record(BucketOrderer.order(emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.entryCount)
        assertEquals(0, snap.blankCount)
        assertEquals(0, snap.emptyBucketCount)
    }
}
