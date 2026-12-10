package io.legado.app.core.dict.entry

import io.legado.app.core.dict.entry.sense.SenseItem
import io.legado.app.core.dict.entry.sense.SenseOrderOutcome
import io.legado.app.core.dict.entry.sense.SenseOrderer
import io.legado.app.core.dict.entry.sense.SensePos
import io.legado.app.core.dict.entry.sense.SenseStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SenseOrderer] 义项三段排序单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：词性档序、同词性常用度降序、同常用度来源优先级升序、同分按下标兜底、
 * 归一去重保首条、空白剔除留痕、全空白落空态、空输入落空态、负频率钳 0、负来源码垫底、
 * 未知词性归末档、确定性、画像累计、混合链路；每条用例标注改坏哪条规则会红。
 */
class SenseTest {

    /** 取 Ordered 分支；非该态直接红，避免空断言。 */
    private fun ordered(result: SenseOrderOutcome): SenseOrderOutcome.Ordered {
        assertEquals(true, result is SenseOrderOutcome.Ordered)
        return result as SenseOrderOutcome.Ordered
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: SenseOrderOutcome): SenseOrderOutcome.Empty {
        assertEquals(true, result is SenseOrderOutcome.Empty)
        return result as SenseOrderOutcome.Empty
    }

    private fun item(index: Int, text: String?, tag: String?, freq: Int = 5, rank: Int = 1) =
        SenseItem(originalIndex = index, text = text, posTag = tag, frequency = freq, sourceRank = rank)

    // ---- 三段排序 ----

    /** 词性按名 → 动 → 形 → 副 → 其他档序排前；改坏档序会红。 */
    @Test
    fun posTierOrderedNounVerbAdjAdvOther() {
        val result = ordered(
            SenseOrderer.order(
                listOf(
                    item(0, "他义", "x"),
                    item(1, "副义", "d"),
                    item(2, "形义", "a"),
                    item(3, "动义", "v"),
                    item(4, "名义", "n"),
                ),
            ),
        )
        assertEquals(
            listOf(SensePos.NOUN, SensePos.VERB, SensePos.ADJECTIVE, SensePos.ADVERB, SensePos.OTHER),
            result.senses.map { it.pos },
        )
    }

    /** 同词性内常用度降序；改坏第二段排序会红。 */
    @Test
    fun samePosFrequencyDescending() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(0, "低频", "n", freq = 1), item(1, "高频", "n", freq = 9)),
            ),
        )
        assertEquals(listOf("高频", "低频"), result.senses.map { it.text })
        assertEquals(listOf(9, 1), result.senses.map { it.frequency })
    }

    /** 同词性同频率按来源优先级升序；改坏第三段排序会红。 */
    @Test
    fun sameFrequencySourceRankAscending() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(0, "后源", "n", freq = 5, rank = 9), item(1, "先源", "n", freq = 5, rank = 2)),
            ),
        )
        assertEquals(listOf("先源", "后源"), result.senses.map { it.text })
    }

    /** 三段键全同按原始下标升序兜底；改坏同分确定性会红。 */
    @Test
    fun fullTieBreaksByOriginalIndex() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(2, "丙", "n"), item(0, "甲", "n"), item(1, "乙", "n")),
            ),
        )
        assertEquals(listOf(0, 1, 2), result.senses.map { it.originalIndex })
    }

    /** 负频率钳 0，同钳后按下标兜底；改坏负值钳制会红。 */
    @Test
    fun negativeFrequencyClampedToZero() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(0, "甲", "n", freq = -3), item(1, "乙", "n", freq = -9)),
            ),
        )
        assertEquals(listOf(0, 1), result.senses.map { it.originalIndex })
        assertEquals(listOf(0, 0), result.senses.map { it.frequency })
    }

    /** 负来源码钳为最低优先级，排在正常来源之后；改坏来源负值垫底会红。 */
    @Test
    fun negativeSourceRankSortedLast() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(0, "负源", "n", rank = -1), item(1, "正源", "n", rank = 2)),
            ),
        )
        assertEquals(listOf("正源", "负源"), result.senses.map { it.text })
    }

    /** 未识别 / null 词性归 OTHER 末档；改坏词性归并不会红。 */
    @Test
    fun unknownTagFallsToOtherTier() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(0, "未知", null), item(1, "名义", "n")),
            ),
        )
        assertEquals(listOf(SensePos.NOUN, SensePos.OTHER), result.senses.map { it.pos })
    }

    // ---- 去重与空白 ----

    /** 归一重复保首条，被去重条目留痕回源保留下标；改坏去重保首会红。 */
    @Test
    fun duplicateKeepsFirstWithTrace() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(0, "释义甲", "n", freq = 9), item(1, "释义甲", "n", freq = 1)),
            ),
        )
        assertEquals(1, result.senses.size)
        assertEquals(0, result.senses.first().originalIndex)
        assertEquals(1, result.trace.deduplicated.size)
        assertEquals(0, result.trace.deduplicated.first().keptIndex)
    }

    /** 空白 / null 文本剔入留痕、不占位；改坏空白剔除会红。 */
    @Test
    fun blankItemsDroppedWithTrace() {
        val result = ordered(
            SenseOrderer.order(
                listOf(item(0, null, "n"), item(1, "　 ", "n"), item(2, "存活", "n")),
            ),
        )
        assertEquals(1, result.senses.size)
        assertEquals(2, result.trace.droppedBlanks.size)
    }

    /** 全空白落空态并带回完整留痕；改坏全空白兜底会红。 */
    @Test
    fun allBlankGoesEmpty() {
        val result = empty(
            SenseOrderer.order(listOf(item(0, "   ", "n"), item(1, null, "v"))),
        )
        assertEquals(2, result.droppedBlanks.size)
    }

    /** 空输入落空态；改坏空态口径会红。 */
    @Test
    fun emptyInputGoesEmpty() {
        val result = empty(SenseOrderer.order(emptyList()))
        assertTrue(result.reason.isNotEmpty())
        assertEquals(0, result.droppedBlanks.size)
    }

    // ---- 确定性与画像 ----

    /** 同输入两次调用结论逐字段一致；改坏确定性排序会红。 */
    @Test
    fun repeatedOrderDeterministic() {
        val items = listOf(item(0, "甲", "n", freq = 3), item(1, "乙", "v", freq = 8))
        val first = SenseOrderer.order(items)
        val second = SenseOrderer.order(items)
        assertEquals(
            (first as SenseOrderOutcome.Ordered).senses.map { it.originalIndex },
            (second as SenseOrderOutcome.Ordered).senses.map { it.originalIndex },
        )
    }

    /** 画像累计：成功 / 空态两轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = SenseStatsRecorder()
        recorder.record(SenseOrderer.order(listOf(item(0, "甲", "n"))))
        recorder.record(SenseOrderer.order(emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.orderedCount)
        // 两轮均无空白条目：第二轮空表 droppedBlanks 为空，blankCount=0（SenseStats:51/58）。
        assertEquals(0, snap.blankCount)
    }

    /** 混合链路：空白 + 重复 + 正常排序一次走完；改坏链路集成会红。 */
    @Test
    fun mixedChainBlanksDedupAndOrder() {
        val result = ordered(
            SenseOrderer.order(
                listOf(
                    item(0, null, "n"),
                    item(1, "同名", "n", freq = 2),
                    item(2, "同名", "n", freq = 2),
                    item(3, "先动", "v", freq = 9),
                ),
            ),
        )
        assertEquals(2, result.senses.size)
        assertEquals(1, result.trace.droppedBlanks.size)
        assertEquals(1, result.trace.deduplicated.size)
    }
}
