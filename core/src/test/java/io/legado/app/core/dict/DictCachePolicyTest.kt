package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictCachePolicy] 词典查询缓存 LRU 单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 覆盖建仓空态、写入入缓存、命中提位与命中计数、超容逐最久、同键覆盖不增条数、键归一合并
 * （大小写 / 空白 / 全半角）、容量下限 / 上限 / 0 / 负容量拒绝、恰长不拒、幂等、逐出顺序稳定、
 * 连续命中改变逐出对象、批量写满、查询未命中；每条用例标注「改坏哪条规则会红」。
 */
class DictCachePolicyTest {

    /** 取 Empty 分支；非该态直接红，避免空断言。 */
    private fun empty(state: DictCacheState): DictCacheState.Empty {
        assertTrue(state is DictCacheState.Empty)
        return state as DictCacheState.Empty
    }

    /** 取 Populated 分支；非该态直接红。 */
    private fun populated(state: DictCacheState): DictCacheState.Populated {
        assertTrue(state is DictCacheState.Populated)
        return state as DictCacheState.Populated
    }

    /** 取 Promoted 分支；非该态直接红。 */
    private fun promoted(state: DictCacheState): DictCacheState.Promoted {
        assertTrue(state is DictCacheState.Promoted)
        return state as DictCacheState.Promoted
    }

    /** 取 Evicted 分支；非该态直接红。 */
    private fun evicted(state: DictCacheState): DictCacheState.Evicted {
        assertTrue(state is DictCacheState.Evicted)
        return state as DictCacheState.Evicted
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(state: DictCacheState): DictCacheState.Rejected {
        assertTrue(state is DictCacheState.Rejected)
        return state as DictCacheState.Rejected
    }

    /** 建合法容量的初始快照；初始态非 Empty 直接红。 */
    private fun seed(capacity: Int): DictCacheSnapshot {
        val state = DictCachePolicy.initial(capacity)
        assertTrue(state is DictCacheState.Empty)
        return (state as DictCacheState.Empty).snapshot
    }

    // ---- 常量口径 ----

    /** 上下限与键长口径与任务书 / 对齐值一致；改坏常量会红。 */
    @Test
    fun constantsMatchSpec() {
        assertEquals(1, DictCacheLimits.MIN_CAPACITY)
        assertEquals(200, DictCacheLimits.MAX_CAPACITY)
        assertEquals(60, DictCacheLimits.MAX_KEY_LENGTH)
    }

    // ---- 建仓空态 ----

    /** 合法容量建仓落空态，快照 0 条目带容量；改坏初始空态会红。 */
    @Test
    fun initialValidCapacityIsEmptyState() {
        val state = empty(DictCachePolicy.initial(3))
        assertEquals(3, state.snapshot.capacity)
        assertTrue(state.snapshot.entries.isEmpty())
        assertTrue(state.reason.isNotEmpty())
    }

    // ---- 写入入缓存 ----

    /** 新键写入落有缓存态，条数 1，归一键与摘要可回源；改坏写入分支会红。 */
    @Test
    fun putNewEntryPopulated() {
        val snap = seed(3)
        val result = populated(DictCachePolicy.put(snap, "春秋", "编年体史书"))
        assertEquals(1, result.entryCount)
        assertEquals("春秋", result.entries.first().key)
        assertEquals("编年体史书", result.entries.first().summary)
        assertEquals(0, result.entries.first().hitCount)
    }

    // ---- 命中提位 ----

    /** 命中既有词条：提到序位 0，命中次数 +1；改坏提位 / 计数累加会红。 */
    @Test
    fun hitPromotesToFront() {
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "甲", "释义甲")).snapshot
        snap = populated(DictCachePolicy.put(snap, "乙", "释义乙")).snapshot

        val result = promoted(DictCachePolicy.query(snap, "甲"))
        assertEquals("甲", result.key)
        assertEquals(0, result.newRank)
        assertEquals("甲", result.entries.first().key)
        assertEquals(1, result.entries.first().hitCount)
    }

    /** 连续两次命中：命中次数累加到 2，仍居最近位；改坏累加口径会红。 */
    @Test
    fun hitCountAccumulatesOnRepeatedHit() {
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "甲", "释义甲")).snapshot
        snap = promoted(DictCachePolicy.query(snap, "甲")).snapshot
        val result = promoted(DictCachePolicy.query(snap, "甲"))
        assertEquals(2, result.entries.first { it.key == "甲" }.hitCount)
    }

    // ---- 超容逐出 ----

    /** 容量 2 写入第三条：逐出最久未用的首入键 a；改坏 LRU 逐出对象会红。 */
    @Test
    fun evictLeastRecentWhenFull() {
        var snap = seed(2)
        snap = populated(DictCachePolicy.put(snap, "a", "释义a")).snapshot
        snap = populated(DictCachePolicy.put(snap, "b", "释义b")).snapshot

        val result = evicted(DictCachePolicy.put(snap, "c", "释义c"))
        assertEquals("a", result.evictedKey)
        assertEquals(2, result.entryCount)
        assertEquals(listOf("c", "b"), result.entries.map { it.key })
        assertTrue(result.reason.isNotEmpty())
    }

    /** 逐条溢出：连续写入 d 条，被逐键按首入先后 a → b，逐出顺序稳定不依赖 hash 序。 */
    @Test
    fun evictionOrderStableByInsertion() {
        var snap = seed(2)
        val evictedKeys = mutableListOf<String>()
        for (term in listOf("a", "b", "c", "d")) {
            val state = DictCachePolicy.put(snap, term, "释义$term")
            when (state) {
                is DictCacheState.Evicted -> {
                    evictedKeys += state.evictedKey
                    snap = state.snapshot
                }
                is DictCacheState.Populated -> snap = state.snapshot
                else -> error("写入应落 Populated/Evicted")
            }
        }
        assertEquals(listOf("a", "b"), evictedKeys)
    }

    /** 命中旧键后再溢出：被逐的是没被命中的 b，而不是刚被提升的 a；改坏「连续命中改变逐出对象」会红。 */
    @Test
    fun repeatedHitChangesEvictionTarget() {
        var snap = seed(2)
        snap = populated(DictCachePolicy.put(snap, "a", "释义a")).snapshot
        snap = populated(DictCachePolicy.put(snap, "b", "释义b")).snapshot
        snap = promoted(DictCachePolicy.query(snap, "a")).snapshot

        val result = evicted(DictCachePolicy.put(snap, "c", "释义c"))
        assertEquals("b", result.evictedKey)
        assertEquals(listOf("c", "a"), result.entries.map { it.key })
    }

    // ---- 同键覆盖 ----

    /** 同键重写：条数不增，旧摘要被新摘要覆盖，条目提到最近位；改坏覆盖口径会红。 */
    @Test
    fun sameKeyOverwriteNoCountGrowth() {
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "甲", "旧释义")).snapshot
        snap = populated(DictCachePolicy.put(snap, "乙", "释义乙")).snapshot

        val result = populated(DictCachePolicy.put(snap, "甲", "新释义"))
        assertEquals(2, result.entryCount)
        val kept = result.entries.first { it.key == "甲" }
        assertEquals("新释义", kept.summary)
        assertEquals(0, kept.hitCount)
        assertEquals("甲", result.entries.first().key)
    }

    // ---- 键归一 ----

    /** 大小写 / 首尾空白差异归一后视为同键：第二次写入命中既有条目，条数不增。 */
    @Test
    fun normalizationMergesCaseAndWhitespace() {
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "Apple", "释义苹果")).snapshot

        val result = populated(DictCachePolicy.put(snap, "  apple ", "新释义苹果"))
        assertEquals(1, result.entryCount)
        assertEquals("apple", result.entries.first().key)
        assertEquals("新释义苹果", result.entries.first().summary)
    }

    /** 全角字母归一到半角键，查询半角写法命中；改坏全角转半角会红。 */
    @Test
    fun fullwidthHalfwidthNormalized() {
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "Ａｐｐｌｅ", "释义苹果")).snapshot

        val result = promoted(DictCachePolicy.query(snap, "apple"))
        assertEquals("apple", result.key)
        assertEquals(1, result.entryCount)
    }

    // ---- 容量拒绝 ----

    /** 容量为 0 整案拒绝，原因分类 CapacityZero，不带快照；改坏 0 容量闸会红。 */
    @Test
    fun capacityZeroRejected() {
        val bad = rejected(DictCachePolicy.initial(0))
        assertEquals(DictCacheRejectionReason.CapacityZero, bad.offense?.reason)
        assertTrue(bad.snapshot == null)
    }

    /** 负容量越界拒绝，原因分类 CapacityOutOfRange；改坏负容量防御会红。 */
    @Test
    fun capacityNegativeRejected() {
        val bad = rejected(DictCachePolicy.initial(-1))
        assertEquals(DictCacheRejectionReason.CapacityOutOfRange, bad.offense?.reason)
    }

    /** 容量 201 超上限拒绝，不静默缩到 200；改坏上限闸会红。 */
    @Test
    fun capacityOverMaxRejected() {
        val bad = rejected(DictCachePolicy.initial(DictCacheLimits.MAX_CAPACITY + 1))
        assertEquals(DictCacheRejectionReason.CapacityOutOfRange, bad.offense?.reason)
    }

    /** 恰好上限 200 合法建仓；边界放宽 / 收紧会红。 */
    @Test
    fun capacityExactlyMaxAccepted() {
        val state = empty(DictCachePolicy.initial(DictCacheLimits.MAX_CAPACITY))
        assertEquals(DictCacheLimits.MAX_CAPACITY, state.snapshot.capacity)
    }

    // ---- 键拒绝 ----

    /** 纯空白键归一后为空，整案拒绝；改坏空键闸会红。 */
    @Test
    fun blankKeyRejected() {
        val snap = seed(3)
        val bad = rejected(DictCachePolicy.put(snap, "   ", "释义"))
        assertEquals(DictCacheRejectionReason.KeyBlank, bad.offense?.reason)
        assertEquals(0, bad.snapshot?.entries?.size)
    }

    /** 归一后 61 字符超长拒绝，记录实际长度；改坏长度闸会红。 */
    @Test
    fun overlongKeyRejected() {
        val snap = seed(3)
        val long = "字".repeat(DictCacheLimits.MAX_KEY_LENGTH + 1)
        val bad = rejected(DictCachePolicy.put(snap, long, "释义"))
        assertEquals(DictCacheRejectionReason.KeyTooLong, bad.offense?.reason)
        assertTrue(bad.offense?.detail?.contains("61") == true)
    }

    /** 恰好 60 字符不拒绝；边界放宽 / 收紧会红。 */
    @Test
    fun exactLengthKeyAccepted() {
        val snap = seed(3)
        val exact = "字".repeat(DictCacheLimits.MAX_KEY_LENGTH)
        val result = populated(DictCachePolicy.put(snap, exact, "释义"))
        assertEquals(1, result.entryCount)
    }

    // ---- 未命中 ----

    /** 查询不存在的键：落有缓存态，带 Miss 事件，条数与次序不变；改坏未命中分支会红。 */
    @Test
    fun queryMissingKeyMiss() {
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "甲", "释义甲")).snapshot

        val result = populated(DictCachePolicy.query(snap, "乙"))
        assertEquals(1, result.entryCount)
        assertEquals("甲", result.entries.first().key)
        assertTrue(result.events.any { it is DictCacheEvent.Miss && it.key == "乙" })
    }

    // ---- 批量写入 ----

    /** 批量写满容量：三条全存活落有缓存态，第四条溢出逐出首入键；改坏批量口径会红。 */
    @Test
    fun batchFillCapacity() {
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "a", "释义a")).snapshot
        snap = populated(DictCachePolicy.put(snap, "b", "释义b")).snapshot
        val third = populated(DictCachePolicy.put(snap, "c", "释义c"))
        snap = third.snapshot
        assertEquals(3, third.entryCount)

        val overflow = evicted(DictCachePolicy.put(snap, "d", "释义d"))
        assertEquals("a", overflow.evictedKey)
        assertEquals(3, overflow.entryCount)
    }

    // ---- 幂等 / 确定性 ----

    /** 同输入两次独立跑完整写查序列，最终快照逐字段一致；引入随机 / 可变状态会红。 */
    @Test
    fun repeatedRunIsIdempotent() {
        fun run(): DictCacheSnapshot {
            var snap = seed(3)
            snap = populated(DictCachePolicy.put(snap, "晋", "诸侯国名")).snapshot
            snap = populated(DictCachePolicy.put(snap, "左传", "编年体史书")).snapshot
            snap = promoted(DictCachePolicy.query(snap, "晋")).snapshot
            snap = populated(DictCachePolicy.put(snap, "抽", "拔出")).snapshot
            return snap
        }
        assertEquals(run(), run())
    }
}
