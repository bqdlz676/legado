package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB68 书架搜索历史与建议状态机单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：首次记录、重复归并累加、去空白比对、超上限淘汰与淘汰回报、空白 / 负时刻 / 上限
 * 非法三类拒绝、倒序稳定与同时刻字典序、空历史与单条、满额再加、幂等重放、大列表抽样、
 * 命中次数影响淘汰优先级、清空幂等、拒绝态快照回读。
 */
class ShelfSearchHistoryMachineTest {

    private val machine = ShelfSearchHistoryMachine

    /** 记录一条的便捷入口：默认命中 1 次、默认容量上限。 */
    private fun record(
        state: ShelfSearchHistoryState,
        keyword: String,
        timestamp: Long,
        hitCount: Int = 1,
        maxEntries: Int = ShelfSearchHistoryLimits.MAX_ENTRIES,
    ): ShelfSearchHistoryState = machine.reduce(
        state,
        ShelfSearchHistoryEvent.Record(keyword, timestamp, hitCount),
        maxEntries,
    )

    private fun recorded(state: ShelfSearchHistoryState): ShelfSearchHistoryState.Recorded {
        assertTrue("应落已记录态：$state", state is ShelfSearchHistoryState.Recorded)
        return state as ShelfSearchHistoryState.Recorded
    }

    private fun truncated(state: ShelfSearchHistoryState): ShelfSearchHistoryState.Truncated {
        assertTrue("应落已截断态：$state", state is ShelfSearchHistoryState.Truncated)
        return state as ShelfSearchHistoryState.Truncated
    }

    private fun rejected(
        state: ShelfSearchHistoryState,
        reason: ShelfSearchHistoryRejectReason,
    ): ShelfSearchHistoryState.Rejected {
        assertTrue("应落拒绝态：$state", state is ShelfSearchHistoryState.Rejected)
        val rejected = state as ShelfSearchHistoryState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ─────────────────────────── 初始态与单条 ───────────────────────────

    @Test
    fun `initial state is empty history`() {
        val state = ShelfSearchHistoryState.Empty
        assertTrue(state is ShelfSearchHistoryState.Empty)
        assertTrue(state.entries.isEmpty())
        assertEquals(ShelfSearchHistoryReasonCode.EMPTY, state.reasonCode)
    }

    @Test
    fun `first record lands recorded with preserved fields`() {
        val state = recorded(record(ShelfSearchHistoryState.Empty, "左传", 1_000L))

        assertEquals(1, state.entries.size)
        val entry = state.entries.first()
        assertEquals("左传", entry.keyword)
        assertEquals(1_000L, entry.timestamp)
        assertEquals(1, entry.hitCount)
    }

    @Test
    fun `single entry is recorded not truncated`() {
        val state = record(ShelfSearchHistoryState.Empty, "史记", 500L)
        assertTrue(state is ShelfSearchHistoryState.Recorded)
        assertFalse(state is ShelfSearchHistoryState.Truncated)
    }

    // ─────────────────────────── 重复归并累加 ───────────────────────────

    @Test
    fun `repeated keyword merges into one slot and accumulates hits`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "左传", 1_000L)
        state = record(state, "左传", 2_000L, hitCount = 2)

        val recorded = recorded(state)
        assertEquals(1, recorded.entries.size)
        val entry = recorded.entries.first()
        assertEquals("左传", entry.keyword)
        assertEquals(3, entry.hitCount)
        assertEquals(2_000L, entry.timestamp)
    }

    @Test
    fun `merge takes newer timestamp and does not downgrade older incoming`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "史记", 1_000L)
        state = record(state, "史记", 500L)

        val entry = recorded(state).entries.first()
        assertEquals(1_000L, entry.timestamp)
        assertEquals(2, entry.hitCount)
    }

    @Test
    fun `keywords compare after whitespace normalization`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "  左传 ", 1_000L)
        state = record(state, "左传", 2_000L)

        val recorded = recorded(state)
        assertEquals(1, recorded.entries.size)
        assertEquals("左传", recorded.entries.first().keyword)
    }

    @Test
    fun `internal repeated whitespace collapses before comparison`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "左  传", 1_000L)
        state = record(state, "左　传".replace("　", " "), 2_000L)

        val recorded = recorded(state)
        assertEquals(1, recorded.entries.size)
        assertEquals("左 传", recorded.entries.first().keyword)
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `blank keyword is rejected with blank reason`() {
        val state = record(ShelfSearchHistoryState.Empty, "   ", 1_000L)
        val rejected = rejected(state, ShelfSearchHistoryRejectReason.BLANK_KEYWORD)
        assertTrue(rejected.previous is ShelfSearchHistoryState.Empty)
        assertTrue(rejected.entries.isEmpty())
    }

    @Test
    fun `whitespace only keyword variants all rejected`() {
        for (raw in listOf("", "  ", "\t", "\n ", " \t\n ")) {
            val state = record(ShelfSearchHistoryState.Empty, raw, 1_000L)
            assertTrue("[$raw] 应拒绝", state is ShelfSearchHistoryState.Rejected)
            assertEquals(
                ShelfSearchHistoryRejectReason.BLANK_KEYWORD,
                (state as ShelfSearchHistoryState.Rejected).reason,
            )
        }
    }

    @Test
    fun `negative timestamp is rejected`() {
        val state = record(ShelfSearchHistoryState.Empty, "左传", -1L)
        val rejected = rejected(state, ShelfSearchHistoryRejectReason.NEGATIVE_TIMESTAMP)
        assertTrue(rejected.entries.isEmpty())
    }

    @Test
    fun `illegal limit zero or negative is rejected before keyword check`() {
        for (limit in listOf(0, -1, -5)) {
            val state = record(ShelfSearchHistoryState.Empty, "左传", 1_000L, maxEntries = limit)
            assertTrue("limit=$limit 应拒绝", state is ShelfSearchHistoryState.Rejected)
            assertEquals(
                ShelfSearchHistoryRejectReason.ILLEGAL_LIMIT,
                (state as ShelfSearchHistoryState.Rejected).reason,
            )
        }
    }

    @Test
    fun `rejected state reads back previous snapshot without stacking reject`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "史记", 1_000L)
        state = record(state, "   ", 2_000L)
        state = record(state, "春秋", -1L)

        val rejected = rejected(state, ShelfSearchHistoryRejectReason.NEGATIVE_TIMESTAMP)
        assertEquals(1, rejected.entries.size)
        assertEquals("史记", rejected.entries.first().keyword)
        assertTrue(rejected.previous is ShelfSearchHistoryState.Recorded)
    }

    // ─────────────────────────── 排序与稳定序 ───────────────────────────

    @Test
    fun `output is sorted by timestamp descending`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "丙", 100L)
        state = record(state, "甲", 300L)
        state = record(state, "乙", 200L)

        val keys = recorded(state).entries.map { it.keyword }
        assertEquals(listOf("甲", "乙", "丙"), keys)
    }

    @Test
    fun `same timestamp orders by keyword lexicographic ascending`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "b", 1_000L)
        state = record(state, "a", 1_000L)
        state = record(state, "c", 1_000L)

        val keys = recorded(state).entries.map { it.keyword }
        assertEquals(listOf("a", "b", "c"), keys)
    }

    @Test
    fun `output order does not depend on insertion hash order`() {
        var firstState: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        for (k in listOf("z", "m", "a", "q")) {
            firstState = record(firstState, k, k.length.toLong() + k[0].code.toLong())
        }
        val first = recorded(firstState)

        var secondState: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        for (k in listOf("a", "q", "z", "m")) {
            secondState = record(secondState, k, k.length.toLong() + k[0].code.toLong())
        }
        val second = recorded(secondState)
        assertEquals(first.entries, second.entries)
    }

    // ─────────────────────────── 上限淘汰 ───────────────────────────

    @Test
    fun `full then add one evicts one oldest entry`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "甲", 100L, maxEntries = 3)
        state = record(state, "乙", 200L, maxEntries = 3)
        state = record(state, "丙", 300L, maxEntries = 3)
        state = record(state, "丁", 400L, maxEntries = 3)

        val truncated = truncated(state)
        assertEquals(3, truncated.entries.size)
        assertEquals(listOf("甲"), truncated.evictedKeys)
    }

    @Test
    fun `evicted keys are reported and contain no survivor`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "旧甲", 100L, maxEntries = 2)
        state = record(state, "旧乙", 110L, maxEntries = 2)
        state = record(state, "新丙", 300L, maxEntries = 2)
        state = record(state, "新丁", 400L, maxEntries = 2)

        val truncated = truncated(state)
        assertEquals(2, truncated.entries.size)
        assertEquals(2, truncated.evictedKeys.size)
        val survivorKeys = truncated.entries.map { it.keyword }.toSet()
        assertTrue(truncated.evictedKeys.none { it in survivorKeys })
    }

    @Test
    fun `hit count breaks tie and protects high frequency entry from eviction`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "高频旧词", 100L, hitCount = 5, maxEntries = 3)
        state = record(state, "低频旧词", 100L, hitCount = 1, maxEntries = 3)
        state = record(state, "次新词", 200L, maxEntries = 3)
        state = record(state, "最新词", 300L, maxEntries = 3)

        val truncated = truncated(state)
        val survivorKeys = truncated.entries.map { it.keyword }.toSet()
        assertTrue("高频旧词应凭命中次数留存", "高频旧词" in survivorKeys)
        assertEquals(listOf("低频旧词"), truncated.evictedKeys)
    }

    @Test
    fun `eviction drops old and low hit rather than middle segment`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "最旧", 10L, hitCount = 1, maxEntries = 2)
        state = record(state, "中间", 100L, hitCount = 3, maxEntries = 2)
        state = record(state, "最新", 200L, hitCount = 1, maxEntries = 2)

        val truncated = truncated(state)
        assertEquals(listOf("最旧"), truncated.evictedKeys)
        assertTrue("中间段应留存", "中间" in truncated.entries.map { it.keyword })
    }

    // ─────────────────────────── 幂等与大列表 ───────────────────────────

    @Test
    fun `same replay sequence produces identical end state`() {
        val sequence = listOf(
            Triple("春秋", 100L, 1),
            Triple("左传", 200L, 1),
            Triple("春秋", 300L, 2),
            Triple("史记", 150L, 1),
        )

        fun replay(): ShelfSearchHistoryState {
            var acc: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
            for ((k, t, h) in sequence) {
                acc = record(acc, k, t, h)
            }
            return acc
        }

        val first = replay()
        val second = replay()
        assertEquals(first.entries, second.entries)
        assertEquals(first.reasonCode, second.reasonCode)
    }

    @Test
    fun `large list caps at limit and stays uniquely ordered`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        for (i in 0 until 60) {
            state = record(state, "词$i", i.toLong())
        }

        // 超上限收口为 Truncated、未超为 Recorded；两者都带同口径 entries，容量裁剪后均应满足唯一序与时序倒序。
        val entries = when (state) {
            is ShelfSearchHistoryState.Recorded -> state.entries
            is ShelfSearchHistoryState.Truncated -> state.entries
            else -> error("应落已记录 / 截断态：$state")
        }
        assertEquals(ShelfSearchHistoryLimits.MAX_ENTRIES, entries.size)
        val keys = entries.map { it.keyword }
        assertEquals(keys.toSet().size, keys.size)
        val timestamps = entries.map { it.timestamp }
        assertEquals(timestamps.sortedDescending(), timestamps)
    }

    // ─────────────────────────── 清空 ───────────────────────────

    @Test
    fun `clear returns to empty history and repeated clear is idempotent`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "左传", 100L)
        state = record(state, "史记", 200L)
        state = machine.reduce(state, ShelfSearchHistoryEvent.Clear)
        assertTrue(state is ShelfSearchHistoryState.Empty)

        state = machine.reduce(state, ShelfSearchHistoryEvent.Clear)
        assertTrue(state is ShelfSearchHistoryState.Empty)
        assertTrue(state.entries.isEmpty())
    }

    @Test
    fun `record after clear starts fresh without inherited slots`() {
        var state: ShelfSearchHistoryState = ShelfSearchHistoryState.Empty
        state = record(state, "旧词", 100L)
        state = machine.reduce(state, ShelfSearchHistoryEvent.Clear)
        state = record(state, "新词", 200L)

        val recorded = recorded(state)
        assertEquals(1, recorded.entries.size)
        assertEquals("新词", recorded.entries.first().keyword)
    }
}
