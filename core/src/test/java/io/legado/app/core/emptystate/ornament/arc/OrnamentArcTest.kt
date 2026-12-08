package io.legado.app.core.emptystate.ornament.arc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绢纹弧几何纯 JVM 校验（只用 org.junit）：道数上限与间距递增、缺口不超三分之一、
 * 线宽下限。每条用例标注改坏哪条规则会让它红。
 */
class OrnamentArcTest {

    @Test
    fun `道数随半径递增但不超上限`() {
        // 红点：道数倒挂或冲破上限，外圈密纹挤成粗线，本用例红。
        assertTrue(ArcLanes.laneCount(20) < ArcLanes.laneCount(200))
        assertEquals(ArcLanes.MAX_LANES, ArcLanes.laneCount(1000))
        assertEquals(1, ArcLanes.laneCount(0))
    }

    @Test
    fun `相邻弧道间距随半径与道序递增`() {
        // 红点：间距随道序收窄，外道压内道，本用例红。
        assertTrue(ArcLanes.gapAt(1, 100) > ArcLanes.gapAt(0, 100))
        assertTrue(ArcLanes.gapAt(0, 200) > ArcLanes.gapAt(0, 100))
        val lanes = ArcLanes.plan(0, 0, 100, 0, 90)
        for (i in 1 until lanes.size) {
            assertTrue(lanes[i].radius > lanes[i - 1].radius)
        }
    }

    @Test
    fun `排出弧道数与道数推算一致且不超上限`() {
        // 红点：plan 出的道数与 laneCount 推算不符，本用例红。
        val lanes = ArcLanes.plan(10, 20, 120, 0, 180)
        assertEquals(ArcLanes.laneCount(120), lanes.size)
        assertTrue(lanes.size <= ArcLanes.MAX_LANES)
    }

    @Test
    fun `单道缺口不超过弧长三分之一`() {
        // 红点：缺口宽过三分之一，弧被咬掉一大口，本用例红。
        val arc = SilkArc.create(0, 0, 50, 0, 180)
        val gaps = ArcBreak.gaps(arc, 2)
        assertTrue(gaps.isNotEmpty())
        gaps.forEach { g ->
            val width = g.endDeg - g.startDeg
            assertTrue(width <= arc.spanDeg / 3)
        }
    }

    @Test
    fun `缺口与保留段拼回整弧互不重叠`() {
        // 红点：保留段互相重叠，或缺口保留段拼不齐整弧，本用例红。
        val arc = SilkArc.create(0, 0, 50, 0, 180)
        val kept = ArcBreak.keptSegments(arc, 2)
        assertTrue(kept.isNotEmpty())
        for (i in 1 until kept.size) {
            assertTrue(kept[i].startDeg >= kept[i - 1].endDeg)
        }
        val keptTotal = kept.sumOf { it.endDeg - it.startDeg }
        val gapTotal = ArcBreak.gaps(arc, 2).sumOf { it.endDeg - it.startDeg }
        assertEquals(arc.spanDeg.toDouble(), (keptTotal + gapTotal).toDouble(), 1.0)
    }

    @Test
    fun `无缺口时整弧保留为一段`() {
        // 红点：无缺口也被切碎，本用例红。
        val arc = SilkArc.create(0, 0, 40, 30, 120)
        val kept = ArcBreak.keptSegments(arc, 0)
        assertEquals(1, kept.size)
        assertEquals(arc.spanDeg, kept[0].endDeg - kept[0].startDeg)
    }

    @Test
    fun `线宽按档递增最细不小于一`() {
        // 红点：线宽跌破 1 画成发丝残线，或档位粗细倒挂，本用例红。
        assertTrue(ArcWeight.widthFor(3, 180) >= ArcWeight.widthFor(2, 180))
        assertTrue(ArcWeight.widthFor(2, 180) >= ArcWeight.widthFor(1, 180))
        assertTrue(ArcWeight.widthFor(1, 1) >= ArcWeight.MIN_WIDTH)
        assertTrue(ArcWeight.widthFor(0, 1) >= ArcWeight.MIN_WIDTH)
    }

    @Test
    fun `长弧线宽略宽于短弧`() {
        // 红点：弧长线宽反比，本用例红。
        assertTrue(ArcWeight.widthFor(2, 360) >= ArcWeight.widthFor(2, 30))
    }

    @Test
    fun `弧跨角按三百六十归一负半径兜底`() {
        // 红点：跨角算成负角，或零径弧落库，本用例红。
        assertEquals(180, SilkArc.create(0, 0, 10, 0, 180).spanDeg)
        assertEquals(360, SilkArc.create(0, 0, 10, 90, 90).spanDeg)
        assertEquals(SilkArc.MIN_RADIUS, SilkArc.create(0, 0, -3, 0, 10).radius)
    }
}
