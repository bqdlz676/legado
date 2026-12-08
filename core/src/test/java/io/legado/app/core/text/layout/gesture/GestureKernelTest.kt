package io.legado.app.core.text.layout.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势判定内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：轻点、位移超阈值非点击、双击间隔内 / 超时、长按、横竖主轴、三栏边界归属、
 * 边缘横滑调光、注入覆盖、未命中 NONE 不抛、歧义计数、统计与输入一致。
 * 夹具视口宽 300、高 600；侧栏切分 100 / 200，上下热区切分 72 / 528，几何单位与生产件同系。
 */
class GestureKernelTest {

    private companion object {
        const val WIDTH: Float = 300f
        const val HEIGHT: Float = 600f
    }

    private fun track(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        startMs: Long,
        endMs: Long,
        pointerId: Int = 0,
    ): TouchTrack {
        val start = TouchPoint(x0, y0, startMs, pointerId)
        val end = TouchPoint(x1, y1, endMs, pointerId)
        return assertNotNull(TouchTrack.from(listOf(start, end)))
    }

    @Test
    fun `①轻点在时长与位移阈值内判 TAP`() {
        val classifier = GestureClassifier()
        val result = classifier.classify(track(100f, 300f, 102f, 301f, 0L, 120L), WIDTH, HEIGHT)

        assertEquals(Gesture.TAP, result.gesture)
        assertFalse(result.edgeTouch)
        assertFalse(result.ambiguous)
        assertEquals(Action.MENU, GesturePolicy().apply(result))
    }

    @Test
    fun `②位移超阈值不算点击`() {
        val classifier = GestureClassifier()
        val result = classifier.classify(track(100f, 300f, 180f, 300f, 0L, 120L), WIDTH, HEIGHT)

        assertNotEquals(Gesture.TAP, result.gesture)
        assertEquals(Gesture.SWIPE_HORIZONTAL, result.gesture)
    }

    @Test
    fun `③双击间隔内成立 超时不算`() {
        // 间隔 180ms、落点邻近，配成双击。
        val paired = GestureClassifier()
        paired.classify(track(100f, 300f, 101f, 300f, 0L, 100L), WIDTH, HEIGHT)
        val second = paired.classify(track(105f, 302f, 106f, 302f, 180L, 280L), WIDTH, HEIGHT)
        assertEquals(Gesture.DOUBLE_TAP, second.gesture)

        // 间隔 350ms 超出双击窗口，第二击仍记单击。
        val timedOut = GestureClassifier()
        timedOut.classify(track(100f, 300f, 101f, 300f, 0L, 100L), WIDTH, HEIGHT)
        val late = timedOut.classify(track(105f, 302f, 106f, 302f, 500L, 600L), WIDTH, HEIGHT)
        assertEquals(Gesture.TAP, late.gesture)
    }

    @Test
    fun `④长按时长达阈值且位移小判 LONG_PRESS`() {
        val classifier = GestureClassifier()
        val result = classifier.classify(track(100f, 300f, 103f, 302f, 0L, 450L), WIDTH, HEIGHT)

        assertEquals(Gesture.LONG_PRESS, result.gesture)
        assertFalse(result.ambiguous)
        assertEquals(Action.LONG_PRESS_SELECT, GesturePolicy().apply(result))
    }

    @Test
    fun `⑤横滑竖滑按主轴区分`() {
        val classifier = GestureClassifier()

        val horizontal = classifier.classify(track(60f, 300f, 180f, 310f, 0L, 150L), WIDTH, HEIGHT)
        assertEquals(Gesture.SWIPE_HORIZONTAL, horizontal.gesture)

        val vertical = classifier.classify(track(150f, 100f, 160f, 240f, 0L, 150L), WIDTH, HEIGHT)
        assertEquals(Gesture.SWIPE_VERTICAL, vertical.gesture)
    }

    @Test
    fun `⑥三栏与热区边界归属正确`() {
        val zone = GestureZoneGrid()

        assertEquals(GestureZone.LEFT, zone.zoneOf(99.9f, 300f, WIDTH, HEIGHT))
        assertEquals(GestureZone.MIDDLE, zone.zoneOf(100.0f, 300f, WIDTH, HEIGHT))
        assertEquals(GestureZone.MIDDLE, zone.zoneOf(199.9f, 300f, WIDTH, HEIGHT))
        assertEquals(GestureZone.RIGHT, zone.zoneOf(200.0f, 300f, WIDTH, HEIGHT))

        assertEquals(GestureZone.TOP_EDGE, zone.zoneOf(150f, 71.9f, WIDTH, HEIGHT))
        assertEquals(GestureZone.MIDDLE, zone.zoneOf(150f, 72.0f, WIDTH, HEIGHT))
        assertEquals(GestureZone.BOTTOM_EDGE, zone.zoneOf(150f, 528.0f, WIDTH, HEIGHT))
    }

    @Test
    fun `⑦边缘横滑判调光而非翻页`() {
        val classifier = GestureClassifier()
        val result = classifier.classify(track(150f, 30f, 270f, 36f, 0L, 150L), WIDTH, HEIGHT)

        assertTrue(result.edgeTouch)
        assertEquals(Gesture.SWIPE_HORIZONTAL, result.gesture)

        val action = GesturePolicy().apply(result)
        assertEquals(Action.BRIGHTNESS, action)
        assertNotEquals(Action.PREV_PAGE, action)
        assertNotEquals(Action.NEXT_PAGE, action)
        assertNotEquals(Action.MENU, action)
    }

    @Test
    fun `⑧注入覆盖策略生效`() {
        val classifier = GestureClassifier()
        val tap = classifier.classify(track(50f, 300f, 51f, 300f, 0L, 100L), WIDTH, HEIGHT)
        assertEquals(GestureZone.LEFT, tap.zone)

        val defaultAction = GesturePolicy().apply(tap)
        assertEquals(Action.PREV_PAGE, defaultAction)

        val overridden = GesturePolicy(
            overrides = mapOf(Gesture.TAP to GestureZone.LEFT to Action.MENU),
        )
        assertEquals(Action.MENU, overridden.apply(tap))
    }

    @Test
    fun `⑨未命中返回 NONE 不抛`() {
        val classifier = GestureClassifier()

        val nullTrack = classifier.classify(null, WIDTH, HEIGHT)
        assertEquals(Gesture.NONE, nullTrack.gesture)

        // 时长过长、漂移又不足滑动距离：未命中，不主张手势。
        val trapped = classifier.classify(track(100f, 300f, 120f, 320f, 0L, 600L), WIDTH, HEIGHT)
        assertEquals(Gesture.NONE, trapped.gesture)

        val policy = GesturePolicy()
        assertEquals(Action.NONE, policy.apply(nullTrack))
        assertEquals(Action.NONE, policy.apply(trapped))
    }

    @Test
    fun `⑩歧义计数记录双阈值同时满足`() {
        val classifier = GestureClassifier()
        // |dx|=70、|dy|=68，差 2px 落在主轴容差内，两轴都可主张。
        val tie = classifier.classify(track(150f, 300f, 220f, 368f, 0L, 150L), WIDTH, HEIGHT)
        assertEquals(Gesture.SWIPE_HORIZONTAL, tie.gesture)
        assertTrue(tie.ambiguous)

        val stats = GestureStats()
        stats.record(GesturePolicy().apply(tie), tie)
        assertEquals(1, stats.ambiguousCount)
    }

    @Test
    fun `⑪统计与输入逐项一致`() {
        val classifier = GestureClassifier()
        val stats = GestureStats()
        val policy = GesturePolicy()

        val taps = listOf(
            track(50f, 300f, 51f, 300f, 0L, 100L),
            // 起手时刻拉开 600ms，避免两击被配成双击。
            track(150f, 300f, 151f, 300f, 600L, 700L),
        )
        val longPress = track(100f, 300f, 103f, 302f, 0L, 450L)
        val horizontal = track(60f, 300f, 180f, 310f, 0L, 150L)
        val vertical = track(150f, 100f, 160f, 240f, 0L, 150L)

        for (t in taps) {
            val r = classifier.classify(t, WIDTH, HEIGHT)
            stats.record(policy.apply(r), r)
        }
        for (t in listOf(longPress, horizontal, vertical)) {
            val r = classifier.classify(t, WIDTH, HEIGHT)
            stats.record(policy.apply(r), r)
        }

        assertEquals(5, stats.total)
        assertEquals(2, stats.countOf(Gesture.TAP))
        assertEquals(1, stats.countOf(Gesture.LONG_PRESS))
        assertEquals(1, stats.countOf(Gesture.SWIPE_HORIZONTAL))
        assertEquals(1, stats.countOf(Gesture.SWIPE_VERTICAL))
        assertEquals(1, stats.countOf(Action.PREV_PAGE))
        assertEquals(1, stats.countOf(Action.MENU))
        assertEquals(1, stats.countOf(Action.LONG_PRESS_SELECT))
        assertEquals(2, stats.countOf(Action.NONE))
    }
}
