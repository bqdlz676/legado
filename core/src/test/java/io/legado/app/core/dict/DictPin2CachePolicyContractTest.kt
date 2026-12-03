package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictCachePolicy] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [DictCachePolicy] / [DictCacheState] 既有公开入口
 * 未被既有 [DictCachePolicyTest] 钉死的决策分支逐条钉住：每条断言注释标注被 pin 的源码文件与行号。
 * 阈值沿用 [DictCacheLimits] 当前取值，源码常量无注释处注明「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕容量闸先于键闸、拒绝事件留痕、同键覆盖不累加命中次数、全角数字归一、内部空白压一、
 * 同生序逐出按键字典序兜底、查询空键拒绝、逐出后逻辑时序单调不回退。
 */
class DictPin2CachePolicyContractTest {

    /** 取 Populated 分支；非该态直接红，避免空断言。 */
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

    // ---- 拒绝闸序：容量闸先于键闸 ----

    /** 容量非法快照写入空键：容量闸先命中，落 CapacityZero，旧快照原样回传，不先判键。 */
    @Test
    fun pin_badCapacitySnapshotPutRejectedBeforeKeyGate() {
        // DictCachePolicy.kt:63-64 validateCapacity 先于 DictCachePolicy.kt:67-68 validateKey 短路
        // DictCachePolicy.kt:262-270 reject 原样回传旧快照，不改内容与次序
        val badSnapshot = DictCacheSnapshot(capacity = 0, entries = emptyList(), nextSeq = 0L)
        val result = rejected(DictCachePolicy.put(badSnapshot, "   ", "释义"))
        assertEquals(DictCacheRejectionReason.CapacityZero, result.offense?.reason)
        assertTrue(result.snapshot === badSnapshot)
    }

    /** 拒绝事件逐条留痕：Rejected 事件带原因分类与出问题的原始词，可回源核对。 */
    @Test
    fun pin_rejectedEventCarriesReasonAndRawTerm() {
        // DictCachePolicy.kt:269 reject 事件 listOf(DictCacheEvent.Rejected(reason, rawTerm))
        // DictCachePolicy.kt:200-206 归一后为空落 KeyBlank
        val snap = seed(3)
        val result = rejected(DictCachePolicy.put(snap, "   ", "释义"))
        val event = result.events.filterIsInstance<DictCacheEvent.Rejected>().single()
        assertEquals(DictCacheRejectionReason.KeyBlank, event.reason)
        assertEquals("   ", event.rawTerm)
    }

    // ---- 同键重写：覆盖摘要、不累加命中次数、提到最近位 ----

    /** 同键重写带 Overwritten 事件；保留原命中次数不累加，条目提到序位 0。 */
    @Test
    fun pin_overwriteEventKeepsHitCountAndPromotes() {
        // DictCachePolicy.kt:75-85 同键重写分支；L79 Overwritten(norm) 事件
        // DictCachePolicy.kt:77 copy 保留原 hitCount；L78 提到最近使用位
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "甲", "旧释义")).snapshot
        snap = promoted(DictCachePolicy.query(snap, "甲")).snapshot

        val result = populated(DictCachePolicy.put(snap, "甲", "新释义"))
        assertTrue(result.events.any { it is DictCacheEvent.Overwritten && it.key == "甲" })
        val kept = result.entries.first { it.key == "甲" }
        assertEquals(1, kept.hitCount)
        assertEquals("甲", result.entries.first().key)
    }

    // ---- 键归一：全角数字 / 内部空白 ----

    /** 全角数字归一到半角键，半角写法查询命中；全角字母既有件已钉，本件补数字区间。 */
    @Test
    fun pin_fullwidthDigitsNormalizedToHalfwidth() {
        // DictCachePolicy.kt:233 全角数字区 0xFF10..0xFF19 减 0xFEE0 转半角
        // DictCachePolicy.kt:225 归一结果即缓存键
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "１２３", "编号词条")).snapshot

        val result = promoted(DictCachePolicy.query(snap, "123"))
        assertEquals("123", result.key)
        assertEquals(1, result.entryCount)
    }

    /** 内部连续空白压成单空格：多空格与单空格归一后视为同键，条数不增。 */
    @Test
    fun pin_internalWhitespaceCollapsedToSingleSpace() {
        // DictCachePolicy.kt:225 replace(Regex("\\s+"), " ") 内部连续空白压一
        var snap = seed(3)
        snap = populated(DictCachePolicy.put(snap, "春  秋", "释义春秋")).snapshot

        val result = populated(DictCachePolicy.put(snap, "春 秋", "新释义春秋"))
        assertEquals(1, result.entryCount)
        assertEquals("春 秋", result.entries.first().key)
    }

    // ---- 逐出兜底：同生序按键字典序 ----

    /** 同批并列（insertedAt 相同）逐出时按键字典序兜底，不依赖 hash 序。 */
    @Test
    fun pin_tieBreakVictimByLexicographicKey() {
        // DictCachePolicy.kt:243 eldestSeq 取尾条序号；L244 sameSeq 收集同生序条目
        // DictCachePolicy.kt:245 minByOrNull { it.key } 字典序兜底
        val tieSnapshot = DictCacheSnapshot(
            capacity = 2,
            entries = listOf(
                DictCacheEntry(key = "b", rawTerm = "b", summary = "释义b", hitCount = 0, insertedAt = 0L),
                DictCacheEntry(key = "a", rawTerm = "a", summary = "释义a", hitCount = 0, insertedAt = 0L),
            ),
            nextSeq = 1L,
        )

        val result = evicted(DictCachePolicy.put(tieSnapshot, "c", "释义c"))
        assertEquals("a", result.evictedKey)
        assertEquals(2, result.entryCount)
    }

    // ---- 查询拒绝分支 ----

    /** 查询空键整案拒绝，缓存内容与次序不变；既有件只钉了写入空键，本件补查询闸。 */
    @Test
    fun pin_queryBlankKeyRejected() {
        // DictCachePolicy.kt:145-147 查询路径 validateKey；L200-206 归一后为空落 KeyBlank
        val snap = seed(3)
        val result = rejected(DictCachePolicy.query(snap, "   "))
        assertEquals(DictCacheRejectionReason.KeyBlank, result.offense?.reason)
        assertEquals(0, result.snapshot?.entries?.size)
    }

    // ---- 确定性：逐出后逻辑时序单调不回退 ----

    /** 逐出回填后 nextSeq 仍按插入单调 +1，逐出不回退序号；引入可变时钟会红。 */
    @Test
    fun pin_nextSeqMonotonicAfterEviction() {
        // DictCachePolicy.kt:109-112 nextSeq = snapshot.nextSeq + 1；逐出不回退序号
        var snap = seed(2)
        snap = populated(DictCachePolicy.put(snap, "a", "释义a")).snapshot
        snap = populated(DictCachePolicy.put(snap, "b", "释义b")).snapshot

        val result = evicted(DictCachePolicy.put(snap, "c", "释义c"))
        assertEquals(3L, result.snapshot.nextSeq)
    }
}
