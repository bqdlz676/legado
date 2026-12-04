package io.legado.app.core.text.layout.tapzone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 触点落区与意图判定内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：未知意图兜底、退化区剔除、比例越界回落、三区铺满不重叠、
 * 窄带丢弃、区内命中、缝隙就近、越界钳回、重叠先声明优先、点击/拖动分界、统计对账。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class TapZoneTest {

    private fun layout(pageW: Float = 300f, pageH: Float = 200f, ratio: Float = 0.3f) =
        Layout.layout(pageW, pageH, ratio)

    @Test
    fun `①未知意图判 invalid 归 NONE 标 assumed`() {
        val zone = Zone.fromLabel(0f, 0f, 30f, 30f, "banana")

        assertEquals(TapIntent.NONE, zone.intent)
        assertTrue(zone.invalid)
        assertTrue(zone.assumed)
    }

    @Test
    fun `②right 小于等于 left 或 bottom 小于等于 top 判 invalid 不参与命中`() {
        val noWidth = Zone(30f, 0f, 10f, 30f, TapIntent.NEXT)
        val noHeight = Zone(0f, 30f, 30f, 10f, TapIntent.NEXT)
        val zeroWidth = Zone(0f, 0f, 0f, 20f, TapIntent.NONE)

        assertTrue(noWidth.invalid)
        assertTrue(noHeight.invalid)
        assertTrue(zeroWidth.invalid)

        val result = Hit.hit(listOf(noWidth, noHeight, zeroWidth), 15f, 15f, 100f, 100f)
        assertEquals(Hit.HitStatus.NONE, result.status)
        assertEquals(TapIntent.NONE, result.intent)
    }

    @Test
    fun `③splitRatio 小于等于 0 或大于等于 0 点 5 回落 0 点 3 标 assumed`() {
        val zero = layout(ratio = 0f)
        val negative = layout(ratio = -0.2f)
        val half = layout(ratio = 0.5f)
        val over = layout(ratio = 0.8f)

        assertTrue(zero.assumed)
        assertTrue(negative.assumed)
        assertTrue(half.assumed)
        assertTrue(over.assumed)
        assertEquals(Layout.DEFAULT_SPLIT_RATIO, zero.splitRatio, 1e-6f)
        assertEquals(Layout.DEFAULT_SPLIT_RATIO, negative.splitRatio, 1e-6f)
        assertEquals(Layout.DEFAULT_SPLIT_RATIO, half.splitRatio, 1e-6f)
        assertEquals(Layout.DEFAULT_SPLIT_RATIO, over.splitRatio, 1e-6f)
    }

    @Test
    fun `④三区并集等于页面且不重叠`() {
        val result = layout()
        val sorted = result.zones.sortedBy { it.left }

        assertEquals(3, sorted.size)
        assertEquals(0f, sorted.first().left, 1e-6f)
        assertEquals(300f, sorted.last().right, 1e-6f)

        var cursor = 0f
        for (zone in sorted) {
            assertTrue(zone.left >= cursor - 1e-6f) { "区之间重叠：${zone.intent}" }
            assertEquals(cursor, zone.left, 1e-6f)
            cursor = zone.right
        }
        assertEquals(300f, cursor, 1e-6f)
    }

    @Test
    fun `⑤区宽小于等于 0 标 tooNarrow 并丢弃`() {
        // 页宽 2px、比例 0.3：两条侧边带取整为 0，仅中区保留并铺满整页。
        val result = layout(pageW = 2f, pageH = 100f, ratio = 0.3f)

        assertEquals(listOf(TapIntent.PREV, TapIntent.NEXT), result.tooNarrow)
        assertEquals(1, result.zones.size)
        assertEquals(TapIntent.MENU, result.zones.first().intent)
        assertEquals(0f, result.zones.first().left, 1e-6f)
        assertEquals(2f, result.zones.first().right, 1e-6f)
    }

    @Test
    fun `⑥区内命中返对应 intent`() {
        val zones = layout().zones

        val prev = Hit.hit(zones, 20f, 100f, 300f, 200f)
        assertEquals(TapIntent.PREV, prev.intent)
        assertEquals(Hit.HitStatus.HIT, prev.status)

        val next = Hit.hit(zones, 280f, 100f, 300f, 200f)
        assertEquals(TapIntent.NEXT, next.intent)
        assertEquals(Hit.HitStatus.HIT, next.status)

        val menu = Hit.hit(zones, 150f, 100f, 300f, 200f)
        assertEquals(TapIntent.MENU, menu.intent)
        assertEquals(Hit.HitStatus.HIT, menu.status)
    }

    @Test
    fun `⑦落缝返最近区标 snapped 同距取先声明者`() {
        val prev = Zone(0f, 0f, 40f, 100f, TapIntent.PREV)
        val next = Zone(60f, 0f, 100f, 100f, TapIntent.NEXT)

        val middle = Hit.hit(listOf(prev, next), 50f, 50f, 100f, 100f)
        assertEquals(Hit.HitStatus.SNAPPED, middle.status)
        assertEquals(TapIntent.PREV, middle.intent)

        val leanRight = Hit.hit(listOf(prev, next), 55f, 50f, 100f, 100f)
        assertEquals(Hit.HitStatus.SNAPPED, leanRight.status)
        assertEquals(TapIntent.NEXT, leanRight.intent)
    }

    @Test
    fun `⑧越界钳回最近边标 clamped`() {
        val zones = layout().zones

        val left = Hit.hit(zones, -40f, 100f, 300f, 200f)
        assertEquals(Hit.HitStatus.CLAMPED, left.status)
        assertEquals(TapIntent.PREV, left.intent)
        assertEquals(0f, left.x, 1e-6f)

        val right = Hit.hit(zones, 340f, 100f, 300f, 200f)
        assertEquals(Hit.HitStatus.CLAMPED, right.status)
        assertEquals(TapIntent.NEXT, right.intent)
        assertEquals(300f, right.x, 1e-6f)

        val top = Hit.hit(zones, 150f, -20f, 300f, 200f)
        assertEquals(Hit.HitStatus.CLAMPED, top.status)
        assertEquals(TapIntent.MENU, top.intent)
    }

    @Test
    fun `⑨重叠按先声明者优先标 overlap`() {
        val first = Zone(0f, 0f, 60f, 100f, TapIntent.PREV)
        val second = Zone(40f, 0f, 100f, 100f, TapIntent.NEXT)

        val result = Hit.hit(listOf(first, second), 50f, 50f, 100f, 100f)
        assertEquals(Hit.HitStatus.OVERLAP, result.status)
        assertEquals(TapIntent.PREV, result.intent)

        val reversed = Hit.hit(listOf(second, first), 50f, 50f, 100f, 100f)
        assertEquals(Hit.HitStatus.OVERLAP, reversed.status)
        assertEquals(TapIntent.NEXT, reversed.intent)
    }

    @Test
    fun `⑩位移超阈标 dragged 忽略 intent 未超阈标 tapped 阈值非法回落 8 标 assumed`() {
        val tap = Gesture.gesture(TapIntent.MENU, 3f, 2f, 8f)
        assertFalse(tap.dragged)
        assertEquals(TapIntent.MENU, tap.intent)
        assertFalse(tap.assumed)

        val drag = Gesture.gesture(TapIntent.NEXT, 10f, 0f, 8f)
        assertTrue(drag.dragged)
        assertEquals(TapIntent.NONE, drag.intent)
        assertFalse(drag.assumed)

        val zeroThreshold = Gesture.gesture(TapIntent.PREV, 0f, 0f, 0f)
        assertTrue(zeroThreshold.assumed)
        assertFalse(zeroThreshold.dragged)

        val negativeThreshold = Gesture.gesture(TapIntent.PREV, 9f, 0f, -1f)
        assertTrue(negativeThreshold.assumed)
        assertTrue(negativeThreshold.dragged)
    }

    @Test
    fun `⑪统计与输入一致`() {
        val stats = TapZoneStats()
        val page = layout()
        stats.recordLayout(page)

        val invalid = Zone(0f, 0f, 0f, 20f, TapIntent.NONE)
        val assumed = Zone.fromLabel(0f, 0f, 20f, 20f, "??")
        stats.recordZone(invalid)
        stats.recordZone(assumed)

        val prev = Hit.hit(page.zones, 20f, 100f, 300f, 200f)
        val next = Hit.hit(page.zones, 280f, 100f, 300f, 200f)
        val menu = Hit.hit(page.zones, 150f, 100f, 300f, 200f)
        val seam = Hit.hit(
            listOf(Zone(0f, 0f, 40f, 100f, TapIntent.PREV), Zone(60f, 0f, 100f, 100f, TapIntent.NEXT)),
            50f, 50f, 100f, 100f,
        )
        val clamped = Hit.hit(page.zones, -10f, 100f, 300f, 200f)
        val overlap = Hit.hit(
            listOf(Zone(0f, 0f, 60f, 100f, TapIntent.PREV), Zone(40f, 0f, 100f, 100f, TapIntent.NEXT)),
            50f, 50f, 100f, 100f,
        )
        listOf(prev, next, menu, seam, clamped, overlap).forEach { stats.recordHit(it) }

        stats.recordGesture(Gesture.gesture(TapIntent.NEXT, 10f, 0f, 8f))
        stats.recordGesture(Gesture.gesture(TapIntent.MENU, 1f, 1f, 8f))

        val snap = stats.snapshot()
        assertEquals(5, snap.zoneCount)
        assertEquals(4, snap.prevHits)
        assertEquals(1, snap.nextHits)
        assertEquals(1, snap.menuHits)
        assertEquals(0, snap.noneHits)
        assertEquals(2, snap.invalidCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.tooNarrowCount)
        assertEquals(1, snap.snappedCount)
        assertEquals(1, snap.gapHitCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.overlapCount)
        assertEquals(1, snap.draggedCount)
        assertEquals(1, snap.tappedCount)
        assertTrue(snap.averageWidth > 0f)
    }
}
