package io.legado.app.ui.map.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-GESTURE-01 单测：24dp 四边死区吞选点；长按命中图元开详情、空白不翻名称、死区吞掉。纯 JVM。
 */
class EdgeGestureGuardTest {

    private val w = 360f
    private val h = 640f

    @Test
    fun `左边缘 24dp 内不触发选点`() {
        assertTrue(EdgeGestureGuard.isWithinEdgeDeadZone(10f, 300f, w, h))
        assertFalse(EdgeGestureGuard.tapAllowed(10f, 300f, w, h, hitObject = true))
    }

    @Test
    fun `右边缘 24dp 内不触发选点`() {
        assertTrue(EdgeGestureGuard.isWithinEdgeDeadZone(355f, 300f, w, h))
    }

    @Test
    fun `上下边缘死区`() {
        assertTrue(EdgeGestureGuard.isWithinEdgeDeadZone(180f, 5f, w, h))
        assertTrue(EdgeGestureGuard.isWithinEdgeDeadZone(180f, 638f, w, h))
    }

    @Test
    fun `画布中部点击命中图元放行`() {
        assertTrue(EdgeGestureGuard.tapAllowed(180f, 300f, w, h, hitObject = true))
        assertFalse(EdgeGestureGuard.tapAllowed(180f, 300f, w, h, hitObject = false))
    }

    @Test
    fun `长按命中图元打开详情`() {
        assertEquals(
            EdgeGestureGuard.LongPressIntent.OPEN_DETAIL,
            EdgeGestureGuard.resolveLongPress(180f, 300f, w, h, hitObject = true),
        )
    }

    @Test
    fun `长按空白不翻转名称显隐`() {
        assertEquals(
            EdgeGestureGuard.LongPressIntent.IGNORE_EMPTY,
            EdgeGestureGuard.resolveLongPress(180f, 300f, w, h, hitObject = false),
        )
    }

    @Test
    fun `长按死区吞掉`() {
        assertEquals(
            EdgeGestureGuard.LongPressIntent.IGNORE_EDGE,
            EdgeGestureGuard.resolveLongPress(5f, 5f, w, h, hitObject = true),
        )
    }

    @Test
    fun `非法画布尺寸按无死区处理`() {
        assertFalse(EdgeGestureGuard.isWithinEdgeDeadZone(0f, 0f, 0f, 0f))
    }
}
