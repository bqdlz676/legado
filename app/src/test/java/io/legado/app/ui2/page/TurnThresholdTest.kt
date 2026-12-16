package io.legado.app.ui2.page

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.page.curl.TurnThreshold
import io.legado.app.ui2.page.curl.decided
import io.legado.app.ui2.page.gesture.turnAnimFor
import io.legado.app.ui2.skin.model.SkinMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页阈值裁决与翻页动画单测：距离/速度任一达标、负速度取绝对值、边界相等、
 * 零阈值维度不参与裁决；reduced 动效时长归 0。
 */
class TurnThresholdTest {

    private val threshold = TurnThreshold(distance = 100f, velocity = 50f)

    private fun motion(reduced: Boolean) = SkinMotion(
        springStiffness = 360f,
        springDamping = 0.7f,
        durationShort = 140,
        durationMedium = 260,
        durationLong = 380,
        particleBudget = 64,
        particleBudgetLowEnd = 24,
        blurBudgetLowEnd = false,
        reduced = reduced,
    )

    @Test
    fun `distance alone decides turn`() {
        assertTrue(decided(distance = 120f, velocity = 0f, threshold))
    }

    @Test
    fun `velocity alone decides turn`() {
        assertTrue(decided(distance = 0f, velocity = 60f, threshold))
    }

    @Test
    fun `neither threshold met does not turn`() {
        assertFalse(decided(distance = 10f, velocity = 5f, threshold))
    }

    @Test
    fun `negative velocity uses absolute value`() {
        assertTrue(decided(distance = 0f, velocity = -60f, threshold))
    }

    @Test
    fun `distance at boundary counts as met`() {
        assertTrue(decided(distance = 100f, velocity = 0f, threshold))
    }

    @Test
    fun `velocity at boundary counts as met`() {
        assertTrue(decided(distance = 0f, velocity = 50f, threshold))
    }

    @Test
    fun `zero distance threshold ignores distance dimension`() {
        val t = TurnThreshold(distance = 0f, velocity = 50f)
        assertFalse(decided(distance = 999f, velocity = 0f, t))
    }

    @Test
    fun `zero velocity threshold ignores velocity dimension`() {
        val t = TurnThreshold(distance = 100f, velocity = 0f)
        assertFalse(decided(distance = 0f, velocity = 999f, t))
    }

    @Test
    fun `both negative inputs still compare by absolute velocity`() {
        assertTrue(decided(distance = -10f, velocity = -51f, threshold))
    }

    @Test
    fun `reduced motion animates with zero duration`() {
        val geo = CurlGeometry(Corner.TopLeft, 0f, 0f, 40f, 0.2f)
        val anim = turnAnimFor(geo, motion(reduced = true))
        assertEquals(0, anim.durationMs)
    }

    @Test
    fun `normal motion animates with turn duration 400ms`() {
        val geo = CurlGeometry(Corner.TopLeft, 0f, 0f, 40f, 0.2f)
        val anim = turnAnimFor(geo, motion(reduced = false))
        assertEquals(ComponentPalette.DURATION_TURN, anim.durationMs)
        assertEquals(ComponentPalette.PAGE_TURN_EASING, anim.easing)
        // 同一引用守卫：动画快照回指单源曲线数组本身，不另拷贝 / 重建一份控制点。
        assertSame(ComponentPalette.PAGE_TURN_EASING, anim.easing)
    }

    @Test
    fun `animation starts from geometry angle and settles flat`() {
        val geo = CurlGeometry(Corner.TopLeft, 0f, 0f, 40f, 0.2f)
        val anim = turnAnimFor(geo, motion(reduced = false))
        assertEquals(geo.angle, anim.from, 1e-6f)
        assertEquals(0f, anim.to, 1e-6f)
    }
}
