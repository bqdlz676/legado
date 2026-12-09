package io.legado.app.ui.config.preview

import io.legado.app.core.a11y.deepen.touch.TouchTarget
import io.legado.app.core.a11y.deepen.touch.TouchVerdict
import io.legado.app.core.a11y.preference.A11yPreferenceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.checkNotNull

/**
 * 无障碍适配检查桥单测：经 [A11yCheckPreviewBridge] 对 core `a11y`
 * 规则件（ReadabilityGuard / TouchTargetValidator）做断言。断言对象为裁决分支、
 * 比值 / 阈值、建议色与触达判定；改坏行为即变红，不做子串放宽。
 */
class A11yCheckPreviewBridgeTest {

    private companion object {
        const val NOW_MS: Long = 1_700_000_000_000L
        const val BLACK: Long = 0xFF000000L
        const val WHITE: Long = 0xFFFFFFFFL
        const val GRAY_FG: Long = 0xFF9E9E9EL
        const val GRAY_BG: Long = 0xFFBDBDBDL
    }

    private fun bridge() = A11yCheckPreviewBridge()

    @Test
    fun `initial snapshot is empty with default preferences`() {
        val view = bridge().snapshot()
        assertEquals(A11yPreferenceSnapshot.DEFAULT, view.prefs)
        assertNull(view.readability)
        assertNull(view.touch)
    }

    @Test
    fun `preferences derive keeps explicit booleans and falls back nulls to default`() {
        val view = bridge().applyPreferences(
            readAloud = true,
            largeText = true,
            highContrast = null,
            reduceMotion = false,
        )
        assertTrue(view.prefs.readAloud)
        assertTrue(view.prefs.largeText)
        assertFalse(view.prefs.highContrast)
        assertFalse(view.prefs.reduceMotion)
    }

    @Test
    fun `high contrast large text passes with no suggestion`() {
        val view = bridge().evaluateReadability(
            textSizeSp = 18.0,
            lineSpacing = 1.5,
            foreground = BLACK,
            background = WHITE,
        )
        val readability = checkNotNull(view.readability)
        assertTrue(readability.ready)
        assertTrue(readability.passed)
        assertTrue(readability.large)
        assertTrue(readability.fontSizeOk)
        assertTrue(readability.lineSpacingOk)
        assertEquals(3.0, readability.threshold, 1e-9)
        assertEquals(21.0, readability.ratio, 1e-9)
        assertNull(readability.suggestionFg)
        assertNull(readability.suggestionRatio)
    }

    @Test
    fun `low contrast tiny over-spaced text fails and yields suggestion color`() {
        val view = bridge().evaluateReadability(
            textSizeSp = 7.0,
            lineSpacing = 2.4,
            foreground = GRAY_FG,
            background = GRAY_BG,
        )
        val readability = checkNotNull(view.readability)
        assertTrue(readability.ready)
        assertFalse(readability.passed)
        assertFalse(readability.fontSizeOk)
        assertFalse(readability.lineSpacingOk)
        assertTrue(readability.suggestionFg != null)
        assertTrue(readability.suggestionRatio != null)
        assertTrue(readability.ratio < 4.5)
    }

    @Test
    fun `invalid size lands invalid branch with reason`() {
        val view = bridge().evaluateReadability(
            textSizeSp = 0.0,
            lineSpacing = 1.5,
            foreground = BLACK,
            background = WHITE,
        )
        val readability = checkNotNull(view.readability)
        assertFalse(readability.ready)
        assertFalse(readability.passed)
        val invalidReason = requireNotNull(readability.invalidReason)
        assertTrue(invalidReason.isNotBlank())
        assertNull(readability.suggestionFg)
    }

    @Test
    fun `touch targets classified pass too small and invalid`() {
        val targets = listOf(
            TouchTarget("btn-main", "主操作按钮", 96f, 96f),
            TouchTarget("icon-share", "分享图标", 36f, 36f),
            TouchTarget("nav-back", "返回导航", -4f, 48f),
        )
        val view = bridge().checkTargets(targets, density = 2f, nowMs = NOW_MS)
        val touch = checkNotNull(view.touch)
        assertTrue(touch.validated)
        assertEquals(3, touch.items.size)
        assertEquals(2.0f, touch.densityUsed, 1e-6f)
        assertFalse(touch.densityFallback)

        val first = touch.items[0].verdict
        assertTrue(first is TouchVerdict.Pass)
        val second = touch.items[1].verdict
        assertTrue(second is TouchVerdict.TooSmall)
        val third = touch.items[2].verdict
        assertTrue(third is TouchVerdict.Invalid)
    }

    @Test
    fun `empty target list lands no targets state`() {
        val view = bridge().checkTargets(emptyList(), density = 2f, nowMs = NOW_MS)
        val touch = checkNotNull(view.touch)
        assertFalse(touch.validated)
        assertTrue(touch.items.isEmpty())
        val noTargetsReason = requireNotNull(touch.noTargetsReason)
        assertTrue(noTargetsReason.isNotBlank())
    }

    @Test
    fun `illegal density falls back to default and flagged`() {
        val targets = listOf(TouchTarget("btn", "按钮", 96f, 96f))
        val view = bridge().checkTargets(targets, density = -1f, nowMs = NOW_MS)
        val touch = checkNotNull(view.touch)
        assertTrue(touch.validated)
        assertTrue(touch.densityFallback)
        assertEquals(2f, touch.densityUsed, 1e-6f)
    }

    @Test
    fun `reset returns to empty state`() {
        val bridge = bridge()
        bridge.evaluateReadability(18.0, 1.5, BLACK, WHITE)
        bridge.checkTargets(listOf(TouchTarget("btn", "按钮", 96f, 96f)), 2f, NOW_MS)
        val view = bridge.reset()
        assertEquals(A11yPreferenceSnapshot.DEFAULT, view.prefs)
        assertNull(view.readability)
        assertNull(view.touch)
    }
}
