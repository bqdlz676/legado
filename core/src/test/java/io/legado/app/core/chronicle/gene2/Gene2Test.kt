package io.legado.app.core.chronicle.gene2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 父系回溯 / 同名消歧 / 谱系统计内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：缺父即止、成环截断标 cycle、四维加权分项分可解释、
 * 全维缺失与并列第一均返 null 不猜、链长均值按回溯次数摊。每条用例标注红点。
 */
class Gene2Test {

    @Test
    fun `正常父系链自下而上回溯`() {
        // 红点：链序倒置或漏节点，序列断言会红。
        val parents = mapOf("A" to "B", "B" to "C")
        val result = Lineage.trace("A", parents)
        assertEquals(listOf("A", "B", "C"), result.chain)
        assertFalse(result.cycle)
    }

    @Test
    fun `无父映射止于本人`() {
        // 红点：缺父被回环到空键或继续上溯，链长断言会红。
        val result = Lineage.trace("X", emptyMap())
        assertEquals(listOf("X"), result.chain)
        assertFalse(result.cycle)
    }

    @Test
    fun `自环节点标 cycle 截断`() {
        // 红点：自环未检出会无限循环；漏标 cycle 断言会红。
        val result = Lineage.trace("A", mapOf("A" to "A"))
        assertEquals(listOf("A"), result.chain)
        assertTrue(result.cycle)
    }

    @Test
    fun `两节点互指成环截断`() {
        // 红点：互指未截断面死循环，或 cycle 漏标。
        val result = Lineage.trace("A", mapOf("A" to "B", "B" to "A"))
        assertEquals(listOf("A", "B"), result.chain)
        assertTrue(result.cycle)
    }

    @Test
    fun `三环回环不无限循环`() {
        // 红点：更长回环漏检会挂死；截断序列与标记断言会红。
        val result = Lineage.trace("A", mapOf("A" to "B", "B" to "C", "C" to "A"))
        assertEquals(listOf("A", "B", "C"), result.chain)
        assertTrue(result.cycle)
    }

    @Test
    fun `生年命中选出对应候选并记分项分`() {
        // 红点：生年权重错位或未参与打分，入选者 / 分项分断言会红。
        val query = GeneProfile("?", birthYear = 108, nativePlace = null, office = null, works = null)
        val c1 = GeneProfile("c1", birthYear = 108, nativePlace = "临川", office = null, works = null)
        val c2 = GeneProfile("c2", birthYear = 109, nativePlace = "临川", office = null, works = null)
        val result = Disambig.resolve(query, listOf(c1, c2))
        assertTrue(result != null)
        assertEquals("c1", result!!.chosen)
        assertEquals(40, result.scores["c1"])
        assertEquals(40, result.breakdown["c1"]!!["birthYear"])
    }

    @Test
    fun `籍贯命中加权二十五分`() {
        // 红点：籍贯维度漏配或权重错误，分项分断言会红。
        val query = GeneProfile("?", birthYear = null, nativePlace = "临川", office = null, works = null)
        val c = GeneProfile("c", birthYear = 108, nativePlace = "临川", office = "知州", works = null)
        val result = Disambig.resolve(query, listOf(c))
        assertEquals("c", result!!.chosen)
        assertEquals(25, result.breakdown["c"]!!["nativePlace"])
    }

    @Test
    fun `官职命中加权二十分`() {
        // 红点：官职维度漏配，分项分断言会红。
        val query = GeneProfile("?", birthYear = null, nativePlace = null, office = "知州", works = null)
        val c = GeneProfile("c", birthYear = null, nativePlace = null, office = "知州", works = null)
        val result = Disambig.resolve(query, listOf(c))
        assertEquals("c", result!!.chosen)
        assertEquals(20, result.breakdown["c"]!!["office"])
    }

    @Test
    fun `著作命中加权十五分`() {
        // 红点：著作维度漏配，分项分断言会红。
        val query = GeneProfile("?", birthYear = null, nativePlace = null, office = null, works = "文集")
        val c = GeneProfile("c", birthYear = null, nativePlace = null, office = null, works = "文集")
        val result = Disambig.resolve(query, listOf(c))
        assertEquals("c", result!!.chosen)
        assertEquals(15, result.breakdown["c"]!!["works"])
    }

    @Test
    fun `四维全缺判 undecidable 返 null`() {
        // 红点：全缺仍硬选一人，null 断言会红。
        val query = GeneProfile("?", birthYear = null, nativePlace = null, office = null, works = null)
        val c = GeneProfile("c", birthYear = 108, nativePlace = "临川", office = "知州", works = "文集")
        assertNull(Disambig.resolve(query, listOf(c)))
    }

    @Test
    fun `总分并列第一返 null 不硬选`() {
        // 红点：并列时取了候选列表前者，null 断言会红。
        val query = GeneProfile("?", birthYear = 108, nativePlace = null, office = null, works = null)
        val c1 = GeneProfile("c1", birthYear = 108, nativePlace = null, office = null, works = null)
        val c2 = GeneProfile("c2", birthYear = 108, nativePlace = null, office = null, works = null)
        assertNull(Disambig.resolve(query, listOf(c1, c2)))
    }

    @Test
    fun `统计快照回溯成环与平均链长`() {
        // 红点：成环漏记、链长按别的分母摊，计数 / 均值断言会红。
        val recorder = GeneStatsRecorder()
        recorder.trace(Lineage.trace("A", mapOf("A" to "B", "B" to "C")))
        recorder.trace(Lineage.trace("A", mapOf("A" to "A")))
        recorder.undecidable()
        val stats = recorder.snapshot()
        assertEquals(2, stats.traceCount)
        assertEquals(1, stats.cycleCount)
        assertEquals(1, stats.undecidableCount)
        assertEquals(2.0, stats.avgChainLen, 1e-9)
    }

    @Test
    fun `谱系统计空基线归零`() {
        // 红点：Empty 任一项非零，下游拆字段会拿到脏基线。
        assertEquals(0, GeneStats.Empty.traceCount)
        assertEquals(0, GeneStats.Empty.cycleCount)
        assertEquals(0, GeneStats.Empty.undecidableCount)
        assertEquals(0.0, GeneStats.Empty.avgChainLen, 1e-9)
    }
}
