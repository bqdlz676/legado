package io.legado.app.core.dictgroup.grouping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictGrouper] 分组单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：首字母 / 部首 / 来源三策略分桶、混合策略优先级链、未归类兜底桶、
 * 空白剔除留痕、空组剔除、桶次序确定性、桶内首见次序、画像累计；每条用例标注改坏哪条规则会红。
 */
class GroupingTest {

    /** 取 Grouped 分支；非该态直接红，避免空断言。 */
    private fun grouped(result: GroupOutcome): GroupOutcome.Grouped {
        assertTrue(result is GroupOutcome.Grouped)
        return result as GroupOutcome.Grouped
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: GroupOutcome): GroupOutcome.Empty {
        assertTrue(result is GroupOutcome.Empty)
        return result as GroupOutcome.Empty
    }

    private fun rec(
        index: Int,
        word: String?,
        radical: String? = null,
        source: String = "dictA",
        rank: Int = 1,
    ) = GroupRecord(originalIndex = index, word = word, radical = radical, sourceId = source, sourceRank = rank)

    // ---- 三策略分桶 ----

    /** BY_FIRST_CHAR 按词面首字符分桶，小写拉丁字母归一大写；改坏首字母口径会红。 */
    @Test
    fun groupByFirstChar() {
        val result = grouped(
            DictGrouper.group(
                listOf(
                    rec(0, "春秋"),
                    rec(1, "秋水"),
                    rec(2, "apple"),
                ),
                GroupStrategy.BY_FIRST_CHAR,
            ),
        )
        val keys = result.buckets.map { it.key }
        assertTrue(keys.contains("春"))
        assertTrue(keys.contains("A"))
        // 春桶仅「春秋」一条；「秋水」首字为秋另成一桶，故春桶计数 1。
        assertEquals(1, result.buckets.first { it.key == "春" }.entries.size)
        assertEquals("A", result.buckets.first { it.key == "A" }.label)
    }

    /** BY_RADICAL 按部首分桶；改坏部首归类会红。 */
    @Test
    fun groupByRadical() {
        val result = grouped(
            DictGrouper.group(
                listOf(
                    rec(0, "咏", radical = "口"),
                    rec(1, "柏", radical = "木"),
                    rec(2, "叶", radical = "口"),
                ),
                GroupStrategy.BY_RADICAL,
            ),
        )
        val mouth = result.buckets.first { it.key == "口" }
        val wood = result.buckets.first { it.key == "木" }
        assertEquals(2, mouth.entries.size)
        assertEquals(1, wood.entries.size)
        assertEquals(GroupStrategy.BY_RADICAL, mouth.strategy)
    }

    /** BY_SOURCE 按来源标识分桶；改坏来源归类会红。 */
    @Test
    fun groupBySource() {
        val result = grouped(
            DictGrouper.group(
                listOf(
                    rec(0, "春秋", source = "dictA"),
                    rec(1, "左传", source = "dictB"),
                    rec(2, "公羊", source = "dictA"),
                ),
                GroupStrategy.BY_SOURCE,
            ),
        )
        assertEquals(2, result.buckets.size)
        assertEquals(2, result.buckets.first { it.key == "dictA" }.entries.size)
        assertEquals(1, result.buckets.first { it.key == "dictB" }.entries.size)
    }

    // ---- 混合策略优先级 ----

    /** 混合链先判部首，部首缺失再回落来源；改坏优先级顺序会红。 */
    @Test
    fun mixedPriorityFallsToNextStrategy() {
        val result = grouped(
            DictGrouper.groupMixed(
                listOf(
                    rec(0, "咏", radical = "口", source = "dictB"),
                    rec(1, "柏", radical = "木", source = "dictA"),
                    rec(2, "无部", radical = "  ", source = "dictB"),
                ),
                MixedStrategy(listOf(GroupStrategy.BY_RADICAL, GroupStrategy.BY_SOURCE)),
            ),
        )
        val keys = result.buckets.map { it.key }
        assertTrue(keys.any { it.startsWith("BY_RADICAL::") })
        assertTrue(keys.any { it.startsWith("BY_SOURCE::") })
        val sourceBucket = result.buckets.first { it.key.startsWith("BY_SOURCE::") }
        assertEquals("dictB", sourceBucket.label)
        assertEquals(1, sourceBucket.entries.size)
    }

    /** 全链不可归类的条目进兜底桶且恒在末位；改坏兜底口径会红。 */
    @Test
    fun unclassifiedGoesFallbackLast() {
        val result = grouped(
            DictGrouper.groupMixed(
                listOf(
                    rec(0, "咏", radical = "口", source = "dictA"),
                    rec(1, "悬空", radical = null, source = "  "),
                ),
                MixedStrategy(listOf(GroupStrategy.BY_RADICAL, GroupStrategy.BY_SOURCE)),
            ),
        )
        assertEquals(DictGrouper.FALLBACK_KEY, result.buckets.last().key)
        assertEquals(DictGrouper.FALLBACK_LABEL, result.buckets.last().label)
        assertTrue(result.buckets.last().strategy == null)
        assertEquals(1, result.trace.unclassifiedCount)
    }

    /** 混合链为空时全部条目落兜底桶；改坏空链兜底会红。 */
    @Test
    fun mixedEmptyChainAllFallback() {
        val result = grouped(
            DictGrouper.groupMixed(
                listOf(rec(0, "春秋", radical = "口", source = "dictA")),
                MixedStrategy(emptyList()),
            ),
        )
        assertEquals(1, result.buckets.size)
        assertEquals(DictGrouper.FALLBACK_KEY, result.buckets.first().key)
        assertEquals(1, result.trace.unclassifiedCount)
    }

    // ---- 空态与留痕 ----

    /** 空白 / null 词面剔入留痕、不占位；改坏语料空白剔除会红。 */
    @Test
    fun blankRecordsDroppedWithTrace() {
        val result = grouped(
            DictGrouper.group(
                listOf(rec(0, null), rec(1, "　 "), rec(2, "春秋")),
                GroupStrategy.BY_FIRST_CHAR,
            ),
        )
        assertEquals(2, result.trace.droppedBlanks.size)
        assertEquals(0, result.trace.droppedBlanks.first().originalIndex)
        assertEquals(1, result.buckets.sumOf { it.entries.size })
    }

    /** 语料全空白落空态并带回完整留痕；改坏全空白兜底会红。 */
    @Test
    fun allBlankRecordsGoEmpty() {
        val result = empty(
            DictGrouper.group(listOf(rec(0, ""), rec(1, null)), GroupStrategy.BY_FIRST_CHAR),
        )
        assertTrue(result.reason.isNotEmpty())
        assertEquals(2, result.droppedBlanks.size)
    }

    /** 空输入落空态，空白留痕为 0；改坏空输入口径会红。 */
    @Test
    fun emptyInputGoesEmptyWithNoBlanks() {
        val result = empty(DictGrouper.group(emptyList(), GroupStrategy.BY_SOURCE))
        assertEquals(0, result.droppedBlanks.size)
        assertTrue(result.reason.isNotEmpty())
    }

    // ---- 空组剔除与次序 ----

    /** 候选键清单中无成员的空桶被剔除并计数；改坏空组剔除会红。 */
    @Test
    fun emptyGroupsDroppedViaCandidateKeys() {
        val result = grouped(
            DictGrouper.group(
                listOf(rec(0, "春秋", source = "dictA")),
                GroupStrategy.BY_SOURCE,
                candidateKeys = listOf("dictA", "dictB", "dictC"),
            ),
        )
        // 候选键 dictA/B/C 中仅 dictA 有成员，dictB、dictC 两个空桶被剔除，故 droppedEmptyGroups=2。
        assertEquals(2, result.trace.droppedEmptyGroups)
        assertEquals(1, result.buckets.size)
    }

    /** 普通桶按键字典序升序，兜底桶恒末位；改坏桶次序会红。 */
    @Test
    fun bucketOrderLexicographicFallbackLast() {
        val result = grouped(
            DictGrouper.groupMixed(
                listOf(
                    rec(0, "乙", radical = "木", source = "dictB"),
                    rec(1, "甲", radical = "口", source = "dictA"),
                    rec(2, "悬空", radical = null, source = "  "),
                ),
                MixedStrategy(listOf(GroupStrategy.BY_RADICAL, GroupStrategy.BY_SOURCE)),
            ),
        )
        assertEquals(DictGrouper.FALLBACK_KEY, result.buckets.last().key)
        val normalKeys = result.buckets.dropLast(1).map { it.key }
        assertEquals(normalKeys.sorted(), normalKeys)
    }

    /** 桶内条目保输入首见次序；改坏桶内稳定性会红。 */
    @Test
    fun entriesPreserveInputOrder() {
        val result = grouped(
            DictGrouper.group(
                listOf(rec(2, "秋水"), rec(0, "春秋"), rec(1, "春耕")),
                GroupStrategy.BY_FIRST_CHAR,
            ),
        )
        val autumn = result.buckets.first { it.key == "秋" }
        val spring = result.buckets.first { it.key == "春" }
        assertEquals(listOf(2), autumn.entries.map { it.originalIndex })
        assertEquals(listOf(0, 1), spring.entries.map { it.originalIndex })
    }

    // ---- 确定性与画像 ----

    /** 同输入两次调用结论逐字段一致；改坏确定性分组会红。 */
    @Test
    fun repeatedGroupingDeterministic() {
        val records = listOf(rec(0, "春秋", radical = "口"), rec(1, "秋水", radical = "水"))
        val first = DictGrouper.group(records, GroupStrategy.BY_RADICAL)
        val second = DictGrouper.group(records, GroupStrategy.BY_RADICAL)
        assertEquals(
            (first as GroupOutcome.Grouped).buckets.map { it.key },
            (second as GroupOutcome.Grouped).buckets.map { it.key },
        )
    }

    /** 画像累计：分组 / 空态两轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = GroupStatsRecorder()
        recorder.record(
            DictGrouper.group(listOf(rec(0, "春秋", source = "dictA")), GroupStrategy.BY_SOURCE),
        )
        recorder.record(
            DictGrouper.group(emptyList(), GroupStrategy.BY_SOURCE),
        )
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.groupCount)
        assertEquals(1, snap.entryCount)
        assertEquals(0, snap.blankCount)
    }
}
