package io.legado.app.core.a2.wuxing2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * wuxing2 三包件（Element / Cycle / WuxingStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：未知五行标 unknown；生克方向非法判 invalid；
 * 轮转满轮取模标 wrapped；统计快照与操作逐项对账。
 */
class Wuxing2Test {

    /** 正常：传统名查表命中对应五行。 */
    @Test
    fun byLabelKnownElement() {
        assertEquals(Element.MU, ElementOps.byLabel("木"))
        assertEquals(Element.SHUI, ElementOps.byLabel("水"))
    }

    /** 非法线：未收录名返 UNKNOWN，不抛异常。 */
    @Test
    fun byLabelUnknownFallback() {
        assertEquals(Element.UNKNOWN, ElementOps.byLabel("风"))
        assertEquals(Element.UNKNOWN, ElementOps.byLabel(""))
    }

    /** 正常：已知五行取基准色，unknown=false。 */
    @Test
    fun colorOfKnownElement() {
        val result = ElementOps.colorOf(Element.JIN)
        assertFalse(result.unknown)
        assertEquals(0xFFE8E8E4.toInt(), result.argb)
    }

    /** 非法线：UNKNOWN 走中性灰支路。 */
    @Test
    fun colorOfUnknownIsNeutral() {
        val result = ElementOps.colorOf(Element.UNKNOWN)
        assertTrue(result.unknown)
        assertEquals(0xFF808080.toInt(), result.argb)
    }

    /** 正常：同类判 SAME，不判生克。 */
    @Test
    fun relationSameElement() {
        val result = ElementOps.relation(Element.HUO, Element.HUO)
        assertFalse(result.invalid)
        assertEquals(RelationKind.SAME, result.kind)
    }

    /** 正常：木生火，判 GENERATES。 */
    @Test
    fun relationGenerates() {
        val result = ElementOps.relation(Element.MU, Element.HUO)
        assertFalse(result.invalid)
        assertEquals(RelationKind.GENERATES, result.kind)
    }

    /** 正常：木克土，判 OVERCOMES。 */
    @Test
    fun relationOvercomes() {
        val result = ElementOps.relation(Element.MU, Element.TU)
        assertFalse(result.invalid)
        assertEquals(RelationKind.OVERCOMES, result.kind)
    }

    /** 边界：既非同体也不相邻生克，判 NONE。 */
    @Test
    fun relationNoneForDistantPair() {
        val result = ElementOps.relation(Element.MU, Element.JIN)
        assertFalse(result.invalid)
        assertEquals(RelationKind.NONE, result.kind)
    }

    /** 非法线：任一方 UNKNOWN，方向判 invalid，kind 回落 NONE。 */
    @Test
    fun relationUnknownSideIsInvalid() {
        val result = ElementOps.relation(Element.UNKNOWN, Element.MU)
        assertTrue(result.invalid)
        assertEquals(RelationKind.NONE, result.kind)
    }

    /** 正常：相生序推进一步，木→火。 */
    @Test
    fun advancePositiveStepGenerating() {
        val step = Cycle.advance(Element.MU, 1)
        assertFalse(step.invalid)
        assertFalse(step.wrapped)
        assertEquals(Element.HUO, step.element)
    }

    /** 边界：满一轮（5 步）取模回本位，标 wrapped。 */
    @Test
    fun advanceFullCycleWrapped() {
        val step = Cycle.advance(Element.TU, 5)
        assertTrue(step.wrapped)
        assertEquals(Element.TU, step.element)
    }

    /** 正常：负一步沿相克序逆推，木←金（金克木），落金位。 */
    @Test
    fun advanceNegativeStepReverseOvercoming() {
        val step = Cycle.advance(Element.MU, -1)
        assertFalse(step.invalid)
        assertEquals(Element.JIN, step.element)
    }

    /** 非法线：起始 UNKNOWN 判 invalid，不落位、不标 wrapped。 */
    @Test
    fun advanceUnknownStartInvalid() {
        val step = Cycle.advance(Element.UNKNOWN, 3)
        assertTrue(step.invalid)
        assertFalse(step.wrapped)
        assertEquals(Element.UNKNOWN, step.element)
    }

    /** 对账：unknown/wrapped/invalid 计数逐项进画像，命中分布按五行累计。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = WuxingStatsRecorder()
        recorder.recordQuery(unknown = true, wrapped = false, invalid = false)
        recorder.recordQuery(unknown = false, wrapped = true, invalid = false)
        recorder.recordQuery(unknown = false, wrapped = false, invalid = true)
        recorder.recordHit(Element.MU)
        recorder.recordHit(Element.MU)
        recorder.recordHit(Element.SHUI)
        val stats = recorder.snapshot()
        assertEquals(3L, stats.queryCalls)
        assertEquals(1L, stats.unknown)
        assertEquals(1L, stats.wrapped)
        assertEquals(1L, stats.invalid)
        assertEquals(2L, stats.hits[Element.MU])
        assertEquals(1L, stats.hits[Element.SHUI])
    }

    /** 边界：空快照各项归零、命中表为空。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, WuxingStats.Empty.queryCalls)
        assertEquals(0L, WuxingStats.Empty.unknown)
        assertTrue(WuxingStats.Empty.hits.isEmpty())
    }
}
