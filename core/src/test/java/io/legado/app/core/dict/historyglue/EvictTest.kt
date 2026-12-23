package io.legado.app.core.dict.historyglue

import io.legado.app.core.dict.historyglue.evict.EvictOutcome
import io.legado.app.core.dict.historyglue.evict.EvictStatsRecorder
import io.legado.app.core.dict.historyglue.evict.Evictor
import io.legado.app.core.dict.historyglue.evict.HistorySlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Evictor] 淘汰与召回单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：LRU 留新汰旧、同刻词频低者先汰、同刻同频字典序靠后者先汰、
 * 被汰种子带召回触发词、容量 0 全汰不崩、负容量全汰留痕、空表空态、空白槽位剔除、
 * 保留次序确定性、容量充足全留、重复调用确定性、全空白空态、画像累计；
 * 每条用例标注改坏哪条规则会红。
 */
class EvictTest {

    /** 取 Kept 分支；非该态直接红，避免空断言。 */
    private fun kept(result: EvictOutcome): EvictOutcome.Kept {
        assertTrue(result is EvictOutcome.Kept)
        return result as EvictOutcome.Kept
    }

    /** 取 Cleared 分支；非该态直接红。 */
    private fun cleared(result: EvictOutcome): EvictOutcome.Cleared {
        assertTrue(result is EvictOutcome.Cleared)
        return result as EvictOutcome.Cleared
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: EvictOutcome): EvictOutcome.Empty {
        assertTrue(result is EvictOutcome.Empty)
        return result as EvictOutcome.Empty
    }

    // ---- LRU ----

    /** LRU 留新汰旧：最近时刻最新两条保留，最旧一条汰出；改坏 freshness 排序会红。 */
    @Test
    fun lruKeepsMostRecent() {
        val result = kept(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 10, 1),
                    HistorySlot("乙", 20, 1),
                    HistorySlot("丙", 30, 1),
                ),
                capacity = 2,
            ),
        )
        assertEquals(2, result.kept.size)
        assertEquals("甲", result.evicted.first().word)
    }

    /** 同刻汰除：词频低者先汰，高频保留；改坏同刻次级口径会红。 */
    @Test
    fun sameTimestampTieBreakLowerFrequencyEvicted() {
        val result = kept(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 100, 1),
                    HistorySlot("乙", 100, 9),
                ),
                capacity = 1,
            ),
        )
        assertEquals("乙", result.kept.first().word)
        assertEquals("甲", result.evicted.first().word)
    }

    /** 同刻同频：字典序靠后者先汰，靠前保留；改坏字典序兜底会红。 */
    @Test
    fun sameTimeSameFrequencyLexicographicEvicted() {
        val result = kept(
            Evictor.evict(
                listOf(
                    HistorySlot("乙", 100, 5),
                    HistorySlot("甲", 100, 5),
                ),
                capacity = 1,
            ),
        )
        assertEquals("甲", result.kept.first().word)
        assertEquals("乙", result.evicted.first().word)
    }

    /** 被汰种子保留触发词，供下次召回；改坏种子触发词会红。 */
    @Test
    fun evictedSeedCarriesTrigger() {
        val result = kept(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 10, 1),
                    HistorySlot("乙", 20, 1),
                ),
                capacity = 1,
            ),
        )
        val seed = result.evicted.first()
        assertEquals("甲", seed.trigger)
        assertEquals("甲", seed.word)
    }

    // ---- 容量边界 ----

    /** 容量 0 全汰不崩：三条全转种子，不落保留表；改坏零容量兜底会红。 */
    @Test
    fun capacityZeroClearsAll() {
        val result = cleared(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 10, 1),
                    HistorySlot("乙", 20, 1),
                    HistorySlot("丙", 30, 1),
                ),
                capacity = 0,
            ),
        )
        assertEquals(3, result.evicted.size)
        assertEquals(0, result.requestedCapacity)
    }

    /** 负容量同样全汰，原始非正容量留痕；改坏负容量兜底会红。 */
    @Test
    fun negativeCapacityClearsAll() {
        val result = cleared(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 10, 1),
                    HistorySlot("乙", 20, 1),
                ),
                capacity = -3,
            ),
        )
        assertEquals(-3, result.requestedCapacity)
        assertEquals(2, result.evicted.size)
    }

    // ---- 空态与空白 ----

    /** 空槽位列表落空历史态，空白留痕为空；改坏空表兜底会红。 */
    @Test
    fun emptySlotListEmptyState() {
        val e = empty(Evictor.evict(emptyList(), capacity = 5))
        assertEquals(0, e.droppedBlanks.size)
    }

    /** 空白槽位剔入留痕、不参与排序；改坏空白判定会红。 */
    @Test
    fun blankSlotDroppedTrace() {
        val result = kept(
            Evictor.evict(
                listOf(
                    HistorySlot("", 10, 1),
                    HistorySlot("　", 20, 1),
                    HistorySlot("有效", 30, 1),
                ),
                capacity = 5,
            ),
        )
        assertEquals(2, result.trace.droppedBlanks.size)
        assertEquals(1, result.kept.size)
    }

    /** 全空白槽位落空历史态，空白留痕完整；改坏全空兜底会红。 */
    @Test
    fun allBlankEndsEmptyState() {
        val e = empty(
            Evictor.evict(
                listOf(
                    HistorySlot(" ", 10, 1),
                    HistorySlot("　", 20, 1),
                ),
                capacity = 5,
            ),
        )
        assertEquals(2, e.droppedBlanks.size)
    }

    // ---- 次序与确定性 ----

    /** 保留次序按最近时刻降序；改坏输出次序会红。 */
    @Test
    fun keptOrderDeterministic() {
        val result = kept(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 10, 1),
                    HistorySlot("乙", 30, 1),
                    HistorySlot("丙", 20, 1),
                ),
                capacity = 3,
            ),
        )
        assertEquals(listOf("乙", "丙", "甲"), result.kept.map { it.word })
    }

    /** 容量充足时全部保留，被汰清单为空；改坏充足容量口径会红。 */
    @Test
    fun capacityAtLeastSizeKeepsAll() {
        val result = kept(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 10, 1),
                    HistorySlot("乙", 20, 1),
                    HistorySlot("丙", 30, 1),
                ),
                capacity = 5,
            ),
        )
        assertEquals(0, result.evicted.size)
        assertEquals(3, result.kept.size)
    }

    /** 同输入两次调用结论逐字段一致；引入随机 / 可变状态会红。 */
    @Test
    fun repeatedCallDeterministic() {
        val slots = listOf(
            HistorySlot("甲", 10, 1),
            HistorySlot("乙", 20, 3),
            HistorySlot("丙", 10, 2),
        )
        val first = Evictor.evict(slots, capacity = 2)
        val second = Evictor.evict(slots, capacity = 2)
        assertEquals(first, second)
    }

    // ---- 画像累计 ----

    /** 累计器逐轮入账：轮次与全汰轮次与手动核算一致；改坏累计口径会红。 */
    @Test
    fun statsRecorderSnapshot() {
        val recorder = EvictStatsRecorder()
        recorder.record(
            Evictor.evict(
                listOf(
                    HistorySlot("甲", 10, 1),
                    HistorySlot("乙", 20, 1),
                ),
                capacity = 1,
            ),
        )
        recorder.record(Evictor.evict(listOf(HistorySlot("丙", 30, 1)), capacity = 0))
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(1, stats.clearedRounds)
    }
}
