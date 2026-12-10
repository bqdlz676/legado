package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictSharder] 词库分片切分单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 覆盖：总量未超上限单片、恰好等于上限单片、超一点分两片、多片切分、单条目超上限自身成片、
 * 分片数超上限拒绝、条目字节 0 / 负数拒绝、目标上限 0 / 负数拒绝、条目为空拒绝、条目数
 * 超上限拒绝、末片不满、字节与条目数守恒、幂等、稳定序、大批量抽样、确定序、分片数与
 * 上限恰好相等接受、最大分片字节回报；每条用例标注「改坏哪条规则会红」。
 */
class DictSharderTest {

    /** 取 Split 分支；非该态直接红，避免空断言。 */
    private fun split(result: DictShardResult): DictShardResult.Split {
        assertTrue(result is DictShardResult.Split)
        return result as DictShardResult.Split
    }

    /** 取 SingleShard 分支；非该态直接红。 */
    private fun single(result: DictShardResult): DictShardResult.SingleShard {
        assertTrue(result is DictShardResult.SingleShard)
        return result as DictShardResult.SingleShard
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(result: DictShardResult): DictShardResult.Rejected {
        assertTrue(result is DictShardResult.Rejected)
        return result as DictShardResult.Rejected
    }

    /** 构造一条待分片条目；字节数由用例显式给定。 */
    private fun entry(key: String, bytes: Int): DictShardEntry = DictShardEntry(key, bytes)

    // ---- 主路径：单片与起片 ----

    /** 总量未超上限：整批落单片；改坏单片判定（把未超上限也拆多片）会红。 */
    @Test
    fun singleShardUnderLimit() {
        val result = single(
            DictSharder.shard(
                entries = listOf(entry("甲", 10), entry("乙", 10), entry("丙", 10)),
                targetBytes = 100,
            ),
        )
        assertEquals(3, result.totalEntries)
        assertEquals(30, result.totalBytes)
        assertEquals(1, result.shard.index)
        assertEquals(3, result.shard.entryCount)
        assertEquals(30, result.shard.byteTotal)
    }

    /** 总量恰好等于上限：仍落单片；改坏等号口径（等于即起新片）会红。 */
    @Test
    fun singleShardExactlyEqualLimit() {
        val result = single(
            DictSharder.shard(
                entries = listOf(entry("甲", 6), entry("乙", 4)),
                targetBytes = 10,
            ),
        )
        assertEquals(10, result.totalBytes)
        assertEquals(10, result.shard.byteTotal)
    }

    /** 超一点分两片：首片装满，末条目另起一片；改坏累计口径会红。 */
    @Test
    fun splitTwoSlightlyOver() {
        val result = split(
            DictSharder.shard(
                entries = listOf(entry("甲", 6), entry("乙", 4), entry("丙", 6)),
                targetBytes = 10,
            ),
        )
        assertEquals(2, result.shardCount)
        assertEquals(listOf(10, 6), result.shards.map { it.byteTotal })
        assertEquals(listOf("甲", "乙"), result.shards[0].entries.map { it.key })
        assertEquals(listOf("丙"), result.shards[1].entries.map { it.key })
    }

    /** 多片切分：每片装两条，共五片；改坏起片边界会红（片数或片内条目错位）。 */
    @Test
    fun multiShardSplit() {
        val entries = (1..10).map { entry("k$it", 4) }
        val result = split(DictSharder.shard(entries, targetBytes = 10))
        assertEquals(5, result.shardCount)
        assertEquals(8, result.maxShardBytes)
        assertEquals(10, result.totalEntries)
        assertEquals(40, result.totalBytes)
        assertTrue(result.shards.all { it.entryCount == 2 })
    }

    /** 单条目超上限：自身单独成片并记溢出事件；改坏溢出留痕（静默并入他片）会红。 */
    @Test
    fun singleEntryOverflowOwnShard() {
        val result = split(
            DictSharder.shard(
                entries = listOf(entry("甲", 4), entry("超大", 20), entry("丙", 4)),
                targetBytes = 10,
            ),
        )
        assertEquals(3, result.shardCount)
        assertEquals(listOf(4, 20, 4), result.shards.map { it.byteTotal })
        val overflow = result.events.filterIsInstance<DictShardEvent.EntryOverflow>()
        assertEquals(1, overflow.size)
        assertEquals("超大", overflow.single().key)
        assertEquals(20, overflow.single().byteCount)
        assertEquals(10, overflow.single().targetBytes)
        assertEquals(20, result.shards[1].byteTotal)
    }

    /** 末片不满：末片字节合计低于目标上限；改坏末片口径（强补齐或并入前片）会红。 */
    @Test
    fun lastShardUnderfilled() {
        val result = split(
            DictSharder.shard(
                entries = listOf(entry("甲", 6), entry("乙", 4), entry("丙", 3)),
                targetBytes = 10,
            ),
        )
        val last = result.shards.last()
        assertEquals(3, last.byteTotal)
        assertTrue(last.byteTotal < 10)
        assertEquals(2, result.shardCount)
    }

    /** 最大分片字节回报：取各片字节合计最大值；改坏汇总字段会红。 */
    @Test
    fun maxShardBytesReported() {
        val result = split(
            DictSharder.shard(
                entries = listOf(entry("甲", 6), entry("乙", 4), entry("丙", 6), entry("丁", 6)),
                targetBytes = 10,
            ),
        )
        assertEquals(10, result.maxShardBytes)
        assertEquals(listOf(10, 6, 6), result.shards.map { it.byteTotal })
    }

    // ---- 守恒 / 次序 / 确定性 ----

    /** 字节与条目数守恒：各片合计等于输入总量；改坏累计（漏条目 / 重条目）会红。 */
    @Test
    fun byteConservation() {
        val entries = listOf(entry("甲", 3), entry("乙", 7), entry("丙", 5), entry("丁", 2), entry("戊", 8))
        val result = split(DictSharder.shard(entries, targetBytes = 10))
        assertEquals(entries.sumOf { it.byteCount }, result.totalBytes)
        assertEquals(entries.size, result.totalEntries)
        assertEquals(result.totalBytes, result.shards.sumOf { it.byteTotal })
        assertEquals(result.totalEntries, result.shards.sumOf { it.entryCount })
    }

    /** 幂等：同一输入两次调用逐字段一致；改坏（依赖可变状态 / 时钟）会红。 */
    @Test
    fun idempotent() {
        val entries = listOf(entry("甲", 6), entry("乙", 4), entry("丙", 6), entry("丁", 3))
        val first = DictSharder.shard(entries, targetBytes = 10)
        val second = DictSharder.shard(entries, targetBytes = 10)
        assertEquals(first, second)
    }

    /** 稳定序：扁平化条目键顺序与输入一致；改坏（按键重排 / 依赖 hash 序）会红。 */
    @Test
    fun stableOrder() {
        val entries = (1..5).map { entry("k$it", 3) }
        val result = split(DictSharder.shard(entries, targetBytes = 8))
        val flattened = result.shards.flatMap { it.entries.map { item -> item.key } }
        assertEquals(entries.map { it.key }, flattened)
        assertEquals(listOf(1, 2, 3), result.shards.map { it.index })
    }

    /** 确定序：两次调用分片键序列与字节合计完全一致；改坏（遍历顺序不确定）会红。 */
    @Test
    fun deterministicOrder() {
        val entries = (1..12).map { entry("w$it", if (it % 3 == 0) 5 else 3) }
        val first = split(DictSharder.shard(entries, targetBytes = 10))
        val second = split(DictSharder.shard(entries, targetBytes = 10))
        assertEquals(first.shards.map { it.entries.map { item -> item.key } },
            second.shards.map { it.entries.map { item -> item.key } })
        assertEquals(first.shards.map { it.byteTotal }, second.shards.map { it.byteTotal })
    }

    /** 大批量抽样：500 条每片 10 条，片序升序、非溢出口分片不超上限、总量守恒。 */
    @Test
    fun largeBatchSampling() {
        val entries = (1..500).map { entry("n$it", 100) }
        val result = split(
            DictSharder.shard(entries, targetBytes = 1_024, maxShards = 1_000),
        )
        assertEquals(50, result.shardCount)
        assertEquals(50_000, result.totalBytes)
        assertEquals(entries.size, result.totalEntries)
        assertEquals((1..50).toList(), result.shards.map { it.index })
        assertTrue(result.shards.all { it.byteTotal <= 1_024 })
        assertEquals(entries.sumOf { it.byteCount }, result.shards.sumOf { it.byteTotal })
        assertEquals("n1", result.shards.first().entries.first().key)
        assertEquals("n500", result.shards.last().entries.last().key)
    }

    /** 分片数与上限恰好相等：接受为 Split，不拒绝；改坏边界（等于即拒）会红。 */
    @Test
    fun shardCountEqualsLimitAccepted() {
        val entries = (1..5).map { entry("k$it", 6) }
        val result = split(DictSharder.shard(entries, targetBytes = 10, maxShards = 5))
        assertEquals(5, result.shardCount)
        assertEquals(5, result.shards.size)
    }

    // ---- 拒绝态：边界逐条 ----

    /** 分片数超上限：整批拒绝并回报所需片数；改坏（静默合并尾片）会红。 */
    @Test
    fun rejectShardCountExceeded() {
        val entries = (1..5).map { entry("k$it", 6) }
        val result = rejected(DictSharder.shard(entries, targetBytes = 10, maxShards = 3))
        assertEquals(ShardOffense.Kind.SHARD_COUNT_EXCEEDED, result.offenses.single().kind)
        assertEquals(5, result.offenses.single().requiredShards)
    }

    /** 条目字节为 0：拒绝并定位序号与键；改坏（按 0 字节并入分片）会红。 */
    @Test
    fun rejectEntryBytesZero() {
        val result = rejected(
            DictSharder.shard(listOf(entry("甲", 1), entry("乙", 0)), targetBytes = 10),
        )
        val offense = result.offenses.single()
        assertEquals(ShardOffense.Kind.ENTRY_BYTES_NON_POSITIVE, offense.kind)
        assertEquals(2, offense.index)
        assertEquals("乙", offense.key)
    }

    /** 条目字节为负：拒绝；改坏（猜默认字节数）会红。 */
    @Test
    fun rejectEntryBytesNegative() {
        val result = rejected(
            DictSharder.shard(listOf(entry("甲", -1)), targetBytes = 10),
        )
        assertEquals(ShardOffense.Kind.ENTRY_BYTES_NON_POSITIVE, result.offenses.single().kind)
    }

    /** 目标上限为 0：拒绝；改坏（兜底成默认上限）会红。 */
    @Test
    fun rejectTargetZero() {
        val result = rejected(
            DictSharder.shard(listOf(entry("甲", 4)), targetBytes = 0),
        )
        assertEquals(ShardOffense.Kind.TARGET_LIMIT_NON_POSITIVE, result.offenses.single().kind)
    }

    /** 目标上限为负：拒绝；改坏（取绝对值兜底）会红。 */
    @Test
    fun rejectTargetNegative() {
        val result = rejected(
            DictSharder.shard(listOf(entry("甲", 4)), targetBytes = -5),
        )
        assertEquals(ShardOffense.Kind.TARGET_LIMIT_NON_POSITIVE, result.offenses.single().kind)
    }

    /** 条目清单为空：拒绝；改坏（落空单片）会红。 */
    @Test
    fun rejectEmptyEntries() {
        val result = rejected(DictSharder.shard(emptyList(), targetBytes = 10))
        assertEquals(ShardOffense.Kind.EMPTY_ENTRIES, result.offenses.single().kind)
    }

    /** 单次条目数超上限：拒绝；改坏（截断尾部继续切）会红。 */
    @Test
    fun rejectEntryCountExceeded() {
        val entries = List(DictShardLimits.MAX_ENTRY_COUNT + 1) { entry("k$it", 1) }
        val result = rejected(DictSharder.shard(entries, targetBytes = 10_000))
        assertEquals(ShardOffense.Kind.ENTRY_COUNT_EXCEEDED, result.offenses.single().kind)
    }

    /** 多条目字节非正：逐条留痕，不只报第一条；改坏（遇首条即停、漏报其余）会红。 */
    @Test
    fun rejectMultipleNonPositiveEntries() {
        val result = rejected(
            DictSharder.shard(
                listOf(entry("甲", 0), entry("乙", 5), entry("丙", -3)),
                targetBytes = 10,
            ),
        )
        assertEquals(2, result.offenses.size)
        assertEquals(listOf(1, 3), result.offenses.map { it.index })
        assertEquals(listOf("甲", "丙"), result.offenses.map { it.key })
    }
}
