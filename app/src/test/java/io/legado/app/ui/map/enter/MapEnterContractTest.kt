package io.legado.app.ui.map.enter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-ENTER-01 单测：回原文恒在、主控件 ≤4、禁自动动画 / 强制引导。纯 JVM。
 */
class MapEnterContractTest {

    private fun controls(vararg labels: String, backIndex: Int = 0) =
        labels.mapIndexed { i, label ->
            MapEnterControl(id = "c$i", label = label, isBackToOriginal = i == backIndex)
        }

    @Test
    fun `四枚以内含回原文即合规`() {
        val c = MapEnterContract(entrySource = "read", controls = controls("回原文", "球面", "图层", "缩放"))
        assertTrue(c.isValid())
        assertEquals(4, c.mainControlCount)
    }

    @Test
    fun `五枚主控件超限`() {
        val c = MapEnterContract(entrySource = "read", controls = controls("回原文", "球面", "平面", "图层", "缩放"))
        assertFalse(c.controlsWithinLimit())
        assertTrue(c.violations().any { it.contains("超过上限") })
    }

    @Test
    fun `缺回原文按钮违例`() {
        val c = MapEnterContract(entrySource = "read", controls = listOf(MapEnterControl("a", "球面")))
        assertFalse(c.hasBackToOriginal())
        assertTrue(c.violations().any { it.contains("回原文") })
    }

    @Test
    fun `自动动画与强制引导违例`() {
        val c = MapEnterContract(
            entrySource = "read",
            controls = controls("回原文"),
            autoPlayAnimation = true,
            forcedGuide = true,
        )
        assertFalse(c.isValid())
        assertTrue(c.violations().any { it.contains("动画") })
        assertTrue(c.violations().any { it.contains("引导") })
    }
}
