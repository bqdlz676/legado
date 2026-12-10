package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-235 [LayerSwitchStore] 单测：默认全关、缺数据置灰、拒绝置灰层开关、持久化端口。
 */
class LayerSwitchHostTest {

    private class MemorySettings : LayerSettingsPort {
        val values: MutableMap<Layer, Boolean> = Layer.entries.associateWith { false }.toMutableMap()
        override fun isEnabled(layer: Layer): Boolean = values[layer] ?: false
        override fun setEnabled(layer: Layer, enabled: Boolean) {
            values[layer] = enabled
        }
    }

    @Test
    fun `默认全部图层关闭`() {
        val store = LayerSwitchStore()
        assertTrue(store.allOff())
        Layer.entries.forEach { assertFalse(store.isEnabled(it)) }
    }

    @Test
    fun `初始快照五类开关均为 false`() {
        val state = LayerSwitchStore().state
        assertEquals(5, state.enabled.size)
        assertTrue(state.enabled.values.all { !it })
    }

    @Test
    fun `Toggle WATER 打开并写入持久化端口`() {
        val settings = MemorySettings()
        val store = LayerSwitchStore(settings)
        store.dispatch(LayerSwitchAction.Toggle(Layer.WATER))
        assertTrue(store.isEnabled(Layer.WATER))
        assertTrue(settings.values[Layer.WATER]!!)
    }

    @Test
    fun `再次 Toggle WATER 关闭并写回端口`() {
        val settings = MemorySettings()
        val store = LayerSwitchStore(settings)
        store.dispatch(LayerSwitchAction.Toggle(Layer.WATER))
        store.dispatch(LayerSwitchAction.Toggle(Layer.WATER))
        assertFalse(store.isEnabled(Layer.WATER))
        assertFalse(settings.values[Layer.WATER]!!)
    }

    @Test
    fun `MarkMissing 置灰并强制关闭该层`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.Toggle(Layer.TERRAIN))
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.TERRAIN, "地形瓦片缺失"))
        assertTrue(store.isUnavailable(Layer.TERRAIN))
        assertFalse(store.isEnabled(Layer.TERRAIN))
    }

    @Test
    fun `置灰层 Toggle 被拒绝 状态不变且给数据未就绪文案`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.STAR, "星表未装载"))
        store.dispatch(LayerSwitchAction.Toggle(Layer.STAR))
        assertFalse(store.isEnabled(Layer.STAR))
        assertNotNull(store.currentMessage())
        assertTrue(store.currentMessage()!!.contains("数据未就绪"))
    }

    @Test
    fun `缺失文案携带具体原因`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.BOUNDARY, "边界数据未下载"))
        assertTrue(store.state.message!!.contains("边界数据未下载"))
    }

    @Test
    fun `MarkReady 解除置灰`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.CAMPAIGN, "战役缺失"))
        store.dispatch(LayerSwitchAction.MarkReady(Layer.CAMPAIGN))
        assertFalse(store.isUnavailable(Layer.CAMPAIGN))
    }

    @Test
    fun `BeginAvailabilityCheck 进入加载态`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.BeginAvailabilityCheck(Layer.WATER))
        assertTrue(store.isLoading())
        assertEquals(setOf(Layer.WATER), store.pendingLayers())
    }

    @Test
    fun `ResetDefaults 复位全关并清空置灰提示`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.Toggle(Layer.WATER))
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.STAR, "星表未装载"))
        store.dispatch(LayerSwitchAction.ResetDefaults)
        assertTrue(store.allOff())
        assertFalse(store.isUnavailable(Layer.STAR))
        assertEquals(null, store.currentMessage())
    }

    @Test
    fun `持久化端口在置灰时写入 false`() {
        val settings = MemorySettings()
        val store = LayerSwitchStore(settings)
        store.dispatch(LayerSwitchAction.Toggle(Layer.TERRAIN))
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.TERRAIN, "地形缺失"))
        assertFalse(settings.values[Layer.TERRAIN]!!)
    }

    @Test
    fun `初始为空数据态 无加载无失败`() {
        val store = LayerSwitchStore()
        assertTrue(store.isEmpty())
        assertFalse(store.isLoading())
        assertFalse(store.isFailed())
    }

    @Test
    fun `置灰带原因时进入失败态`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.STAR, "星表未装载"))
        assertTrue(store.isFailed())
    }

    @Test
    fun `就绪核查完成后退出加载态`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.BeginAvailabilityCheck(Layer.WATER))
        store.dispatch(LayerSwitchAction.MarkReady(Layer.WATER))
        assertFalse(store.isLoading())
        assertTrue(store.pendingLayers().isEmpty())
    }

    @Test
    fun `未就绪层不出现在开启集合中`() {
        val store = LayerSwitchStore()
        store.dispatch(LayerSwitchAction.MarkMissing(Layer.BOUNDARY, "边界未下载"))
        assertFalse(store.state.enabled[Layer.BOUNDARY]!!)
        assertTrue(store.state.unavailable.contains(Layer.BOUNDARY))
    }
}
