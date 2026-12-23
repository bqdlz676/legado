package io.legado.app.core.battleformation

import io.legado.app.core.battleformation.stance.Stance
import io.legado.app.core.battleformation.stance.StanceJudge
import io.legado.app.core.battleformation.stance.StanceTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * stance 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：相克环三向、平手回中性、加成上下限、对称互斥判定、姿态解析、快照字段回读。
 * 浮点比较容差 ε=1e-9，与 [StanceJudge.EPSILON] 同口径。
 */
class StanceJudgeTest {

    private val eps = 1e-9

    @Test
    fun `守克攻守方反克`() {
        val relation = StanceJudge.match(Stance.ATTACK, Stance.DEFEND)
        assertTrue(relation.advantage < 0.0)
        assertTrue(relation.countered)
        assertEquals(Stance.DEFEND, relation.resolved)
    }

    @Test
    fun `攻克中性攻方占优`() {
        val relation = StanceJudge.match(Stance.ATTACK, Stance.NEUTRAL)
        assertTrue(relation.advantage > 0.0)
        assertEquals(Stance.ATTACK, relation.resolved)
    }

    @Test
    fun `中性克守攻方占优`() {
        val relation = StanceJudge.match(Stance.NEUTRAL, Stance.DEFEND)
        assertTrue(relation.advantage > 0.0)
        // 非平手归占优一方方位：攻方占优落 ATTACK，守方占优落 DEFEND（与 #1/#2/#4 同口径）。
        assertEquals(Stance.ATTACK, relation.resolved)
    }

    @Test
    fun `同姿相遇为平手`() {
        val relation = StanceJudge.match(Stance.ATTACK, Stance.ATTACK)
        assertEquals(0.0, relation.advantage, eps)
        assertFalse(relation.countered)
        assertEquals(Stance.NEUTRAL, relation.resolved)
    }

    @Test
    fun `平手回中性`() {
        val relation = StanceJudge.match(Stance.NEUTRAL, Stance.NEUTRAL)
        assertEquals(Stance.NEUTRAL, relation.resolved)
        assertFalse(relation.countered)
    }

    @Test
    fun `克制加成封顶为上限`() {
        val relation = StanceJudge.match(Stance.ATTACK, Stance.NEUTRAL)
        assertEquals(StanceTable.MAX_BONUS, relation.advantage, eps)
    }

    @Test
    fun `反克加成封底下限`() {
        val relation = StanceJudge.match(Stance.ATTACK, Stance.DEFEND)
        assertEquals(-StanceTable.MAX_BONUS, relation.advantage, eps)
    }

    @Test
    fun `相克判定双向对称不互克`() {
        assertTrue(StanceTable.counters(Stance.DEFEND, Stance.ATTACK))
        assertFalse(StanceTable.counters(Stance.ATTACK, Stance.DEFEND))
    }

    @Test
    fun `相克环三向闭合`() {
        assertTrue(StanceTable.counters(Stance.ATTACK, Stance.NEUTRAL))
        assertTrue(StanceTable.counters(Stance.NEUTRAL, Stance.DEFEND))
        assertTrue(StanceTable.counters(Stance.DEFEND, Stance.ATTACK))
    }

    @Test
    fun `研判快照保留双方姿态`() {
        val relation = StanceJudge.match(Stance.NEUTRAL, Stance.DEFEND)
        assertEquals(Stance.NEUTRAL, relation.attacker)
        assertEquals(Stance.DEFEND, relation.defender)
    }

    @Test
    fun `姿态解析中文与代号`() {
        assertEquals(Stance.DEFEND, Stance.parse("守"))
        assertEquals(Stance.ATTACK, Stance.parse("attack"))
        assertNull(Stance.parse("") )
    }

    @Test
    fun `未知姿态解析为空`() {
        assertNull(Stance.parse("游击"))
    }

    @Test
    fun `表内 edge 与研判加成一致`() {
        val pair = Stance.ATTACK to Stance.NEUTRAL
        assertEquals(StanceTable.edge(pair.first, pair.second), StanceJudge.match(pair.first, pair.second).advantage, eps)
    }

    @Test
    fun `守优时归向守方姿态`() {
        val relation = StanceJudge.match(Stance.NEUTRAL, Stance.ATTACK)
        assertEquals(-StanceTable.MAX_BONUS, relation.advantage, eps)
        assertEquals(Stance.DEFEND, relation.resolved)
    }
}
