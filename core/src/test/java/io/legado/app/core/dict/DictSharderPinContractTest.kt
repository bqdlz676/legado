package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictSharder] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [DictSharder] / [DictShardState] 既有公开入口的
 * 未被既有 [DictSharderTest] 钉死的决策分支逐条钉住：每条断言注释标注被 pin 的源码文件与行号。
 * 阈值沿用 [DictShardLimits] 当前取值，源码常量无注释处注明「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕拒绝闸序前置（空清单 / 非正上限 / 条目数超限 / 字节非正四条闸的先后）、
 * 在片为空时单条目溢出单独成片、Submitted 事件计数回源、溢出分片序号升序与字节守恒。
 */
class DictSharderPinContractTest {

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

    // ---- 拒绝闸序前置：四条闸按源码先后短路，先命中者落 offense ----

    /** 空清单压过非正上限：闸一先于闸二，落 EMPTY_ENTRIES，不先报上限非正。 */
    @Test
    fun pin_emptyEntriesTakesPrecedenceOverNonPositiveTarget() {
        // DictSharder.kt:48 闸一 entries.isEmpty() → Rejected(EMPTY_ENTRIES)，先于 DictSharder.kt:64 闸二
        val result = rejected(DictSharder.shard(entries = emptyList(), targetBytes = 0))
        assertEquals(ShardOffense.Kind.EMPTY_ENTRIES, result.offenses.single().kind)
        assertEquals(null, result.offenses.single().requiredShards)
    }

    /** 非正上限压过条目数超限：闸二先于闸三，落 TARGET_LIMIT_NON_POSITIVE，不先报条目数超限。 */
    @Test
    fun pin_nonPositiveTargetPrecedesEntryCountGate() {
        // DictSharder.kt:64 闸二 targetBytes <= 0 → Rejected(TARGET_LIMIT_NON_POSITIVE)，先于 DictSharder.kt:80 闸三
        // DictShardState.kt:60 MAX_ENTRY_COUNT = 100_000（沿用既有实现，不新增口径）
        val entries = List(DictShardLimits.MAX_ENTRY_COUNT + 1) { entry("k$it", 1) }
        val result = rejected(DictSharder.shard(entries = entries, targetBytes = -1))
        assertEquals(ShardOffense.Kind.TARGET_LIMIT_NON_POSITIVE, result.offenses.single().kind)
    }

    /** 条目数超限压过字节非正：闸三先于闸四，落 ENTRY_COUNT_EXCEEDED，不逐条报字节脏数据。 */
    @Test
    fun pin_entryCountGatePrecedesNonPositiveBytes() {
        // DictSharder.kt:80 闸三 entries.size > MAX_ENTRY_COUNT → Rejected(ENTRY_COUNT_EXCEEDED)，先于 DictSharder.kt:96 闸四
        // DictShardState.kt:60 MAX_ENTRY_COUNT = 100_000（沿用既有实现，不新增口径）
        val entries = List(DictShardLimits.MAX_ENTRY_COUNT + 1) { index ->
            if (index == 0) entry("bad", 0) else entry("k$index", 1)
        }
        val result = rejected(DictSharder.shard(entries = entries, targetBytes = 10_000))
        assertEquals(ShardOffense.Kind.ENTRY_COUNT_EXCEEDED, result.offenses.single().kind)
    }

    // ---- 溢出分支：在片为空时的首条溢出 ----

    /** 首条即超上限且在片为空：不闭合任何在片，溢出条目直接单独成片并记留痕。 */
    @Test
    fun pin_overflowEntryWhenCurrentEmptyStandsAlone() {
        // DictSharder.kt:126 entry.byteCount > targetBytes 走溢出分支
        // DictSharder.kt:128 !current.isEmpty() 为假：在片为空，不先闭合旧片
        // DictSharder.kt:133-141 溢出条目单独成片，记 EntryOverflow（序号 / 键 / 自身字节 / 上限）
        val result = split(
            DictSharder.shard(entries = listOf(entry("超大", 20)), targetBytes = 10),
        )
        assertEquals(1, result.shardCount)
        assertEquals(20, result.shards.single().byteTotal)
        val overflow = result.events.filterIsInstance<DictShardEvent.EntryOverflow>().single()
        assertEquals(1, overflow.index)
        assertEquals("超大", overflow.key)
        assertEquals(20, overflow.byteCount)
        assertEquals(10, overflow.targetBytes)
    }

    // ---- 事件留痕 / 守恒 ----

    /** 单片态 Submitted 事件回源条目数与字节总量，与结论汇总字段一致。 */
    @Test
    fun pin_singleShardSubmittedEventRecordsCounts() {
        // DictSharder.kt:116 totalBytes = 各条目字节合计；L117-119 Submitted 事件记 entryCount / totalBytes
        val entries = listOf(entry("甲", 3), entry("乙", 7))
        val result = single(DictSharder.shard(entries = entries, targetBytes = 100))
        val submitted = result.events.filterIsInstance<DictShardEvent.Submitted>().single()
        assertEquals(2, submitted.entryCount)
        assertEquals(10, submitted.totalBytes)
        assertEquals(entries.size, result.totalEntries)
        assertEquals(entries.sumOf { it.byteCount }, result.totalBytes)
    }

    /** 含溢出条目的 Split：分片序号按起片次序升序，溢出片字节仍计入总量，守恒不破。 */
    @Test
    fun pin_splitOverflowShardsKeepAscendingIndexAndConservation() {
        // DictSharder.kt:157 分片按起片次序 mapIndexed 编号（从 1 起）
        // DictSharder.kt:116 字节守恒：各分片 byteTotal 之和等于输入总量；条目数同理
        val entries = listOf(entry("甲", 6), entry("超大", 20), entry("乙", 4))
        val result = split(DictSharder.shard(entries = entries, targetBytes = 10))
        assertEquals(listOf(1, 2, 3), result.shards.map { it.index })
        assertEquals(30, result.totalBytes)
        assertEquals(result.totalBytes, result.shards.sumOf { it.byteTotal })
        assertEquals(3, result.totalEntries)
        assertEquals(result.totalEntries, result.shards.sumOf { it.entryCount })
    }
}
