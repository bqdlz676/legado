package io.legado.app.core.a2.ruleidx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ruleidx2 三件（RuleIndex2 / RuleField2 / RuleIdx2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：字段取值归一后等值匹配；跨字段取交集；优先级降序、
 * 次序升序稳定破平；胜者为最高优先级组；越界优先级夹回 [0,100] 标 CLAMPED；
 * 空条件 INVALID；同优先级同次序平局 ASSUMED。
 */
class RuleIdx2Test {

    private fun entry(id: Int, field: String, value: String, priority: Int, order: Int) =
        RuleEntry2(id, field, value, priority, order)

    /** 正例：单字段等值命中，胜者即命中条目。 */
    @Test
    fun buildAndLookup() {
        val index = RuleIndex2(listOf(entry(1, "lang", "zh", 50, 0)))
        val verdict = index.query(mapOf("lang" to "zh"))
        assertEquals(listOf(1), verdict.winners)
        assertEquals(1, verdict.matches.size)
        assertEquals(RuleMark2.PLAIN, verdict.mark)
    }

    /** 正例：同一条目分挂两个字段，双条件交集仍命中该条目。 */
    @Test
    fun multiFieldAnd() {
        val index = RuleIndex2(
            listOf(
                entry(1, "lang", "zh", 50, 0),
                entry(1, "genre", "history", 50, 1),
            ),
        )
        val verdict = index.query(mapOf("lang" to "zh", "genre" to "history"))
        assertEquals(listOf(1), verdict.winners)
        val single = index.query(mapOf("genre" to "history"))
        assertEquals(listOf(1), single.winners)
    }

    /** 正例：高优先级条目仲裁居首并入选胜者。 */
    @Test
    fun priorityRanking() {
        val index = RuleIndex2(
            listOf(
                entry(2, "tag", "x", 30, 0),
                entry(1, "tag", "x", 80, 1),
            ),
        )
        val verdict = index.query(mapOf("tag" to "x"))
        assertEquals(listOf(1), verdict.winners)
        assertEquals(1, verdict.matches.first().id)
        assertEquals(2, verdict.matches[1].id)
    }

    /** 正例：同优先级按入表次序升序稳定破平，order 0 居前。 */
    @Test
    fun stableTieBreak() {
        val index = RuleIndex2(
            listOf(
                entry(3, "tag", "x", 50, 1),
                entry(4, "tag", "x", 50, 0),
            ),
        )
        val verdict = index.query(mapOf("tag" to "x"))
        assertEquals(listOf(4, 3), verdict.matches.map { it.id })
    }

    /** 正例：最高优先级组两条并列入选胜者，低优先级条目落选。 */
    @Test
    fun winnersTopGroup() {
        val index = RuleIndex2(
            listOf(
                entry(1, "tag", "x", 80, 0),
                entry(2, "tag", "x", 80, 1),
                entry(3, "tag", "x", 30, 2),
            ),
        )
        val verdict = index.query(mapOf("tag" to "x"))
        assertEquals(listOf(1, 2), verdict.winners)
        assertEquals(3, verdict.matches.size)
    }

    /** 正例：同字段不同取值不交叉命中。 */
    @Test
    fun distinctValuesNoCross() {
        val index = RuleIndex2(
            listOf(
                entry(1, "lang", "zh", 50, 0),
                entry(2, "lang", "en", 50, 1),
            ),
        )
        assertEquals(listOf(2), index.query(mapOf("lang" to "en")).winners)
        assertTrue(index.query(mapOf("lang" to "ja")).matches.isEmpty())
    }

    /** 边界：条件字段在倒排表中不存在，命中为空，回执 PLAIN 基线。 */
    @Test
    fun missingFieldEmpty() {
        val index = RuleIndex2(listOf(entry(1, "lang", "zh", 50, 0)))
        val verdict = index.query(mapOf("author" to "x"))
        assertTrue(verdict.matches.isEmpty())
        assertTrue(verdict.winners.isEmpty())
        assertEquals(RuleMark2.PLAIN, verdict.mark)
    }

    /** 边界：同一编号重复挂表，命中条目去重只留一条。 */
    @Test
    fun duplicateIdDedup() {
        val index = RuleIndex2(
            listOf(
                entry(1, "tag", "x", 50, 0),
                entry(1, "tag", "x", 50, 1),
            ),
        )
        val verdict = index.query(mapOf("tag" to "x"))
        assertEquals(1, verdict.matches.size)
        assertEquals(listOf(1), verdict.winners)
    }

    /** 边界：优先级 150 夹回 100，命中回执标 CLAMPED。 */
    @Test
    fun priorityClampedHigh() {
        val index = RuleIndex2(listOf(entry(1, "tag", "x", 150, 0)))
        val match = index.query(mapOf("tag" to "x")).matches.first()
        assertEquals(100, match.priority)
        assertEquals(RuleMark2.CLAMPED, match.mark)
    }

    /** 边界：优先级 -5 夹回 0，命中回执标 CLAMPED。 */
    @Test
    fun priorityClampedLow() {
        val index = RuleIndex2(listOf(entry(1, "tag", "x", -5, 0)))
        val match = index.query(mapOf("tag" to "x")).matches.first()
        assertEquals(0, match.priority)
        assertEquals(RuleMark2.CLAMPED, match.mark)
    }

    /** 边界：胜者组同优先级同次序不可破平，记 1 个平局组，回执 ASSUMED。 */
    @Test
    fun tieGroupCount() {
        val index = RuleIndex2(
            listOf(
                entry(1, "tag", "x", 50, 3),
                entry(2, "tag", "x", 50, 3),
            ),
        )
        val verdict = index.query(mapOf("tag" to "x"))
        assertEquals(1, verdict.tieGroups)
        assertEquals(RuleMark2.ASSUMED, verdict.mark)
    }

    /** 非法：条件表为空，回执 INVALID，命中胜者皆空。 */
    @Test
    fun emptyConditionsInvalid() {
        val index = RuleIndex2(listOf(entry(1, "tag", "x", 50, 0)))
        val verdict = index.query(emptyMap())
        assertEquals(RuleMark2.INVALID, verdict.mark)
        assertTrue(verdict.matches.isEmpty())
        assertTrue(verdict.winners.isEmpty())
    }

    /** 非法：编号 <0 不入表，建表回执记 1 条剔除。 */
    @Test
    fun invalidNegativeIdExcluded() {
        val index = RuleIndex2(listOf(entry(-1, "tag", "x", 50, 0), entry(2, "tag", "x", 50, 1)))
        val summary = index.buildSummary()
        assertEquals(2, summary.total)
        assertEquals(1, summary.valid)
        assertEquals(1, summary.invalid)
        assertEquals(listOf(2), index.query(mapOf("tag" to "x")).winners)
    }

    /** 非法：空白字段与空取值条目剔除，建表回执记 2 条非法。 */
    @Test
    fun blankFieldAndValueExcluded() {
        val index = RuleIndex2(
            listOf(
                entry(1, "   ", "x", 50, 0),
                entry(2, "tag", "", 50, 1),
                entry(3, "tag", "y", 50, 2),
            ),
        )
        val summary = index.buildSummary()
        assertEquals(3, summary.total)
        assertEquals(1, summary.valid)
        assertEquals(2, summary.invalid)
        assertEquals(listOf(3), index.query(mapOf("tag" to "y")).winners)
    }

    /** 统计快照三态分桶对账：建表剔除数 / 钳制数与查询命中胜者照计。 */
    @Test
    fun statsSnapshotBuckets() {
        val index = RuleIndex2(
            listOf(
                entry(1, "tag", "x", 150, 0),
                entry(2, "tag", "x", 50, 1),
                entry(-3, "tag", "x", 50, 2),
                entry(4, "tag", "y", 50, 3),
            ),
        )
        val recorder = RuleIdx2Stats2Recorder()
        recorder.recordBuild(index.buildSummary())
        recorder.recordVerdict(index.query(mapOf("tag" to "x")))
        recorder.recordVerdict(index.query(emptyMap()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(3, snap.entryCount)
        assertEquals(2, snap.queryCount)
        assertEquals(2, snap.matchCount)
        assertEquals(1, snap.winnerCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(2, snap.clampedCount)
        assertEquals(2, snap.invalidCount)
    }
}
