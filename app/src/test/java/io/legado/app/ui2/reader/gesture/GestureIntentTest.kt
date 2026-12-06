package io.legado.app.ui2.reader.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势 → 意图裁决单测：三点击区、菜单 / 目录、滑动分类、关闭手势一律 None、全组合不抛。
 */
class GestureIntentTest {

    // —— 点按（无滑动）——

    @Test
    fun `left tap goes prev page`() {
        assertEquals(
            GestureIntent.PrevPage,
            GestureIntent.from(TapZone.Left, SwipeAxis.None, tapZoneEnabled = true),
        )
    }

    @Test
    fun `right tap goes next page`() {
        assertEquals(
            GestureIntent.NextPage,
            GestureIntent.from(TapZone.Right, SwipeAxis.None, tapZoneEnabled = true),
        )
    }

    @Test
    fun `center tap opens menu`() {
        assertEquals(
            GestureIntent.OpenMenu,
            GestureIntent.from(TapZone.Center, SwipeAxis.None, tapZoneEnabled = true),
        )
    }

    @Test
    fun `none zone tap yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.None, SwipeAxis.None, tapZoneEnabled = true),
        )
    }

    // —— 横向滑动 ——

    @Test
    fun `horizontal left stays prev page`() {
        assertEquals(
            GestureIntent.PrevPage,
            GestureIntent.from(TapZone.Left, SwipeAxis.Horizontal, tapZoneEnabled = true),
        )
    }

    @Test
    fun `horizontal right stays next page`() {
        assertEquals(
            GestureIntent.NextPage,
            GestureIntent.from(TapZone.Right, SwipeAxis.Horizontal, tapZoneEnabled = true),
        )
    }

    @Test
    fun `horizontal center opens toc`() {
        assertEquals(
            GestureIntent.OpenToc,
            GestureIntent.from(TapZone.Center, SwipeAxis.Horizontal, tapZoneEnabled = true),
        )
    }

    @Test
    fun `horizontal none zone yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.None, SwipeAxis.Horizontal, tapZoneEnabled = true),
        )
    }

    // —— 纵向滑动 ——

    @Test
    fun `vertical left scrolls up`() {
        assertEquals(
            GestureIntent.ScrollUp,
            GestureIntent.from(TapZone.Left, SwipeAxis.Vertical, tapZoneEnabled = true),
        )
    }

    @Test
    fun `vertical right scrolls down`() {
        assertEquals(
            GestureIntent.ScrollDown,
            GestureIntent.from(TapZone.Right, SwipeAxis.Vertical, tapZoneEnabled = true),
        )
    }

    @Test
    fun `vertical center opens menu`() {
        assertEquals(
            GestureIntent.OpenMenu,
            GestureIntent.from(TapZone.Center, SwipeAxis.Vertical, tapZoneEnabled = true),
        )
    }

    @Test
    fun `vertical none zone yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.None, SwipeAxis.Vertical, tapZoneEnabled = true),
        )
    }

    // —— 关闭点按区：一律 None ——

    @Test
    fun `disabled left tap yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.Left, SwipeAxis.None, tapZoneEnabled = false),
        )
    }

    @Test
    fun `disabled right tap yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.Right, SwipeAxis.None, tapZoneEnabled = false),
        )
    }

    @Test
    fun `disabled center tap yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.Center, SwipeAxis.None, tapZoneEnabled = false),
        )
    }

    @Test
    fun `disabled horizontal swipe yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.Right, SwipeAxis.Horizontal, tapZoneEnabled = false),
        )
    }

    @Test
    fun `disabled vertical swipe yields none`() {
        assertEquals(
            GestureIntent.None,
            GestureIntent.from(TapZone.Left, SwipeAxis.Vertical, tapZoneEnabled = false),
        )
    }

    // —— 全组合不抛 ——

    @Test
    fun `every zone axis enabled combination resolves without throwing`() {
        var count = 0
        for (zone in TapZone.entries) {
            for (axis in SwipeAxis.entries) {
                val intent = GestureIntent.from(zone, axis, tapZoneEnabled = true)
                assertTrue(intent is GestureIntent)
                count++
            }
        }
        assertEquals(12, count)
    }

    @Test
    fun `disabled combination also resolves without throwing`() {
        var count = 0
        for (zone in TapZone.entries) {
            for (axis in SwipeAxis.entries) {
                assertEquals(
                    GestureIntent.None,
                    GestureIntent.from(zone, axis, tapZoneEnabled = false),
                )
                count++
            }
        }
        assertEquals(12, count)
    }

    // —— 分区与轴分类纯函数 ——

    @Test
    fun `zone splits thirds`() {
        assertEquals(TapZone.Left, TapZone.zoneOf(10f, 100f))
        assertEquals(TapZone.Center, TapZone.zoneOf(50f, 100f))
        assertEquals(TapZone.Right, TapZone.zoneOf(90f, 100f))
    }

    @Test
    fun `non positive width returns none zone`() {
        assertEquals(TapZone.None, TapZone.zoneOf(50f, 0f))
        assertEquals(TapZone.None, TapZone.zoneOf(50f, -10f))
    }

    @Test
    fun `classify below threshold is none`() {
        assertEquals(SwipeAxis.None, SwipeAxis.classify(4f, 3f, threshold = 10f))
    }

    @Test
    fun `classify horizontal dominant`() {
        assertEquals(SwipeAxis.Horizontal, SwipeAxis.classify(30f, 8f, threshold = 10f))
    }

    @Test
    fun `classify vertical dominant`() {
        assertEquals(SwipeAxis.Vertical, SwipeAxis.classify(6f, 28f, threshold = 10f))
    }

    @Test
    fun `settings clamps edge ratio`() {
        val loose = GestureSettings(tapZoneEnabled = true, swipeEnabled = true, edgeRatio = 0.9f)
        val clamped = loose.clamped()
        assertTrue(clamped.edgeRatio in GestureSettings.MIN_EDGE_RATIO..GestureSettings.MAX_EDGE_RATIO)
    }
}
