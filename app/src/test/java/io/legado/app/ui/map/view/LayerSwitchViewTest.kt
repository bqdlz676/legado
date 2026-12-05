package io.legado.app.ui.map.view

import io.legado.app.ui.map.host.Layer
import io.legado.app.ui.map.host.LayerSwitchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-235 [LayerSwitchVisualPlan] 单测：五档默认全关、缺数据置灰 + 文案、置灰点击拒绝。
 */
class LayerSwitchViewTest {

    private fun allOff() = LayerSwitchState(
        enabled = Layer.entries.associateWith { false },
        unavailable = emptySet(),
        message = null,
    )

    @Test
    fun `rows 顺序即枚举排布顺序`() {
        val rows = LayerSwitchVisualPlan.rows(allOff())
        assertEquals(
            listOf(Layer.WATER, Layer.CAMPAIGN, Layer.TERRAIN, Layer.STAR, Layer.BOUNDARY),
            rows.map { it.layer },
        )
    }

    @Test
    fun `默认全关快照各行 enabled 均为 false`() {
        assertTrue(LayerSwitchVisualPlan.rows(allOff()).all { !it.enabled })
    }

    @Test
    fun `未置灰行全部可点`() {
        assertTrue(LayerSwitchVisualPlan.rows(allOff()).all { it.clickable })
    }

    @Test
    fun `置灰行不可点`() {
        val state = allOff().copy(unavailable = setOf(Layer.STAR))
        val star = LayerSwitchVisualPlan.rows(state).first { it.layer == Layer.STAR }
        assertFalse(star.clickable)
    }

    @Test
    fun `置灰行文案前缀为数据未就绪`() {
        val state = allOff().copy(unavailable = setOf(Layer.STAR))
        val star = LayerSwitchVisualPlan.rows(state).first { it.layer == Layer.STAR }
        assertTrue(star.reason!!.startsWith("数据未就绪"))
    }

    @Test
    fun `置灰行强制关闭 enabled 为 false`() {
        val state = allOff().copy(unavailable = setOf(Layer.CAMPAIGN))
        val row = LayerSwitchVisualPlan.rows(state).first { it.layer == Layer.CAMPAIGN }
        assertFalse(row.enabled)
    }

    @Test
    fun `五档中文标签映射正确`() {
        val labels = LayerSwitchVisualPlan.rows(allOff()).associate { it.layer to it.label }
        assertEquals("水系", labels[Layer.WATER])
        assertEquals("战役", labels[Layer.CAMPAIGN])
        assertEquals("地形", labels[Layer.TERRAIN])
        assertEquals("星野", labels[Layer.STAR])
        assertEquals("疆界", labels[Layer.BOUNDARY])
    }

    @Test
    fun `未就绪图层计数取 unavailable 条数`() {
        val state = allOff().copy(unavailable = setOf(Layer.WATER, Layer.BOUNDARY))
        assertEquals(2, LayerSwitchVisualPlan.unavailableCount(state))
    }

    @Test
    fun `提示文案透传快照 message`() {
        val state = allOff().copy(message = "数据未就绪：star")
        assertEquals("数据未就绪：star", LayerSwitchVisualPlan.messageLabel(state))
    }

    @Test
    fun `初始快照全关判定为 true`() {
        assertTrue(LayerSwitchVisualPlan.allOff(allOff()))
    }

    @Test
    fun `开启一层后全关判定为 false`() {
        val state = allOff().copy(enabled = mapOf(Layer.WATER to true))
        assertFalse(LayerSwitchVisualPlan.allOff(state))
    }

    @Test
    fun `置灰层 toggleAllowed 为 false`() {
        val state = allOff().copy(unavailable = setOf(Layer.TERRAIN))
        assertFalse(LayerSwitchVisualPlan.toggleAllowed(state, Layer.TERRAIN))
    }

    @Test
    fun `就绪层 toggleAllowed 为 true`() {
        assertTrue(LayerSwitchVisualPlan.toggleAllowed(allOff(), Layer.WATER))
    }

    @Test
    fun `rows 数量恒为五档`() {
        assertEquals(5, LayerSwitchVisualPlan.rows(allOff()).size)
    }

    @Test
    fun `可点击图层集合不含置灰层`() {
        val state = allOff().copy(unavailable = setOf(Layer.STAR))
        val clickable = LayerSwitchVisualPlan.clickableLayers(state)
        assertFalse(clickable.contains(Layer.STAR))
        assertTrue(clickable.contains(Layer.WATER))
        assertEquals(4, clickable.size)
    }
}
