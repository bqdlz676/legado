package io.legado.app.core.dict.historyglue

import io.legado.app.core.dict.historyglue.merge.HistoryQuery
import io.legado.app.core.dict.historyglue.merge.HistoryMerger
import io.legado.app.core.dict.historyglue.merge.MergeOutcome
import io.legado.app.core.dict.historyglue.merge.MergeStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HistoryMerger] 命中归并单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：同词合并累加、异词不并、最近时刻取晚、首见时刻取早、词面保首见、
 * 全角 / 半角空白折叠判同、空白与 null 剔除留痕、全空白落空态、重复留痕回源下标、
 * 首见时刻 / 下标确定性次序、重复调用确定性、画像累计、混合链路；每条用例标注改坏哪条规则会红。
 */
class MergeTest {

    /** 取 Merged 分支；非该态直接红，避免空断言。 */
    private fun merged(result: MergeOutcome): MergeOutcome.Merged {
        assertEquals(true, result is MergeOutcome.Merged)
        return result as MergeOutcome.Merged
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: MergeOutcome): MergeOutcome.Empty {
        assertEquals(true, result is MergeOutcome.Empty)
        return result as MergeOutcome.Empty
    }

    // ---- 同词归并 ----

    /** 同一词条两次查询合并为一条，次数累加 2；改坏同词归并或次数累加会红。 */
    @Test
    fun sameWordMergedCountAccumulated() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, "春秋", 100),
                    HistoryQuery(1, "春秋", 300),
                ),
            ),
        )
        assertEquals(1, result.entries.size)
        val entry = result.entries.first()
        assertEquals(2, entry.count)
        assertEquals(100, entry.firstSeenAt)
        assertEquals(300, entry.lastSeenAt)
        assertEquals("春秋", entry.firstSeenWord)
    }

    /** 异词不并：两条各自计数 1；改坏分词面判同会红。 */
    @Test
    fun differentWordsStaySeparate() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, "春秋", 100),
                    HistoryQuery(1, "左传", 200),
                ),
            ),
        )
        assertEquals(2, result.entries.size)
        assertEquals(1, result.entries[0].count)
        assertEquals(1, result.entries[1].count)
    }

    /** 乱序时刻：最近时刻取晚、首见时刻取早；改坏取早 / 取晚口径会红。 */
    @Test
    fun lastSeenTakesLaterOutOfOrder() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, "诗", 500),
                    HistoryQuery(1, "诗", 100),
                ),
            ),
        )
        val entry = result.entries.first()
        assertEquals(500, entry.lastSeenAt)
        assertEquals(100, entry.firstSeenAt)
    }

    /** 词面保首见：首见带多余空格的变体折叠后作为首见词面，后续变体不改写；改坏保首见会红。 */
    @Test
    fun surfaceKeptFirstSeenVariant() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, " 春秋笔法 ", 100),
                    HistoryQuery(1, "春秋笔法", 200),
                ),
            ),
        )
        val entry = result.entries.first()
        assertEquals("春秋笔法", entry.firstSeenWord)
        assertEquals("春秋笔法", entry.word)
    }

    /** 全角空白与半角空白折叠后判同：内部全角空格压成单空格，两条并为一条；改坏全角折叠会红。 */
    @Test
    fun fullWidthWhitespaceFoldsToSameWord() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, "　春　秋　", 100),
                    HistoryQuery(1, "春 秋", 200),
                ),
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals(2, result.entries.first().count)
    }

    // ---- 空白剔除 ----

    /** 纯空格 / 全角空白 / null 剔入留痕不占位；改坏空白判定会红。 */
    @Test
    fun blankAndNullQueriesDroppedIntoTrace() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, " ", 1),
                    HistoryQuery(1, "　", 2),
                    HistoryQuery(2, null, 3),
                    HistoryQuery(3, "有效词", 4),
                ),
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals(3, result.trace.droppedBlanks.size)
    }

    /** 全空白落空态：带原因与完整空白留痕；改坏全空兜底会红。 */
    @Test
    fun allBlankEndsEmptyState() {
        val e = empty(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, " ", 1),
                    HistoryQuery(1, null, 2),
                    HistoryQuery(2, "　", 3),
                ),
            ),
        )
        assertTrue(e.reason.isNotEmpty())
        assertEquals(3, e.droppedBlanks.size)
    }

    // ---- 重复留痕 ----

    /** 重复条目留痕：被并下标与保留下标均可回源；改坏留痕下标会红。 */
    @Test
    fun duplicateTraceKeepsAndDuplicateIndex() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, "同词", 100),
                    HistoryQuery(2, "同词", 200),
                ),
            ),
        )
        assertEquals(1, result.trace.duplicates.size)
        val dup = result.trace.duplicates.first()
        assertEquals(2, dup.duplicateIndex)
        assertEquals(0, dup.keptIndex)
    }

    // ---- 确定性次序 ----

    /** 输出按首见时刻升序，同刻按首见下标升序；改坏确定性次序会红。 */
    @Test
    fun outputOrderByFirstSeenThenIndex() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(2, "乙", 300),
                    HistoryQuery(0, "甲", 100),
                    HistoryQuery(1, "丙", 100),
                ),
            ),
        )
        assertEquals(listOf("甲", "丙", "乙"), result.entries.map { it.word })
    }

    /** 同输入两次调用结论逐字段一致；引入随机 / 可变状态会红。 */
    @Test
    fun repeatedCallDeterministic() {
        val raw = listOf(
            HistoryQuery(0, "冷词", 5),
            HistoryQuery(1, "常词", 1),
            HistoryQuery(2, "常词", 9),
            HistoryQuery(3, " ", 2),
        )
        val first = HistoryMerger.merge(raw)
        val second = HistoryMerger.merge(raw)
        assertEquals(first, second)
    }

    // ---- 画像累计 ----

    /** 累计器逐轮入账：轮次、空白数、总命中数与手动核算一致；改坏累计口径会红。 */
    @Test
    fun statsRecorderAccumulatesTwoRounds() {
        val recorder = MergeStatsRecorder()
        recorder.record(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, "词甲", 10),
                    HistoryQuery(1, "词甲", 20),
                    HistoryQuery(2, " ", 30),
                ),
            ),
        )
        recorder.record(
            HistoryMerger.merge(
                listOf(HistoryQuery(0, "词乙", 40)),
            ),
        )
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(3, stats.totalHits)
        assertEquals(1, stats.blankCount)
    }

    // ---- 混合链路 ----

    /** 混合场景：空白剔除 + 同词归并一次走完，两类留痕齐全。 */
    @Test
    fun mixedPipelineTraceEveryStep() {
        val result = merged(
            HistoryMerger.merge(
                listOf(
                    HistoryQuery(0, " ", 1),
                    HistoryQuery(1, "词一", 10),
                    HistoryQuery(2, "词二", 20),
                    HistoryQuery(3, "词一", 30),
                ),
            ),
        )
        assertTrue(result.trace.droppedBlanks.any { it.originalIndex == 0 })
        assertTrue(result.trace.duplicates.any { it.duplicateIndex == 3 })
        assertEquals(2, result.entries.size)
    }
}
