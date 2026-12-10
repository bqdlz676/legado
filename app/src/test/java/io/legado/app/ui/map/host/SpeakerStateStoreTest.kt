package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-704 [SpeakerStateStore] 单测：三态持久化、显式选择不被系统音量覆盖、重启保持、依赖缺失壳。
 */
class SpeakerStateStoreTest {

    private class MemorySettings : SpeakerSettingsPort {
        var persisted: String? = null
        override fun readMode(): String? = persisted
        override fun writeMode(mode: SpeakerMode) { persisted = mode.name }
    }

    @Test
    fun `默认模式为跟随系统`() {
        assertEquals(SpeakerMode.FOLLOW_SYSTEM, SpeakerStateStore().mode())
    }

    @Test
    fun `初始未显式选择`() {
        assertFalse(SpeakerStateStore().isExplicit())
    }

    @Test
    fun `select 开 登记显式标记`() {
        val store = SpeakerStateStore()
        store.select(SpeakerMode.ON)
        assertEquals(SpeakerMode.ON, store.mode())
        assertTrue(store.isExplicit())
    }

    @Test
    fun `select 写入持久化端口`() {
        val settings = MemorySettings()
        val store = SpeakerStateStore(settings)
        store.select(SpeakerMode.MUTED)
        assertEquals("MUTED", settings.persisted)
    }

    @Test
    fun `显式选开后系统音量变化不覆盖`() {
        val store = SpeakerStateStore()
        store.select(SpeakerMode.ON)
        store.onSystemVolumeChanged(0.2f)
        assertEquals(SpeakerMode.ON, store.mode())
        assertTrue(store.isExplicit())
    }

    @Test
    fun `显式选静音后系统音量变化不覆盖`() {
        val store = SpeakerStateStore()
        store.select(SpeakerMode.MUTED)
        store.onSystemVolumeChanged(0.9f)
        assertEquals(SpeakerMode.MUTED, store.mode())
    }

    @Test
    fun `系统音量快照被记录`() {
        val store = SpeakerStateStore()
        store.onSystemVolumeChanged(0.66f)
        assertEquals(0.66f, store.current().systemVolume!!, 1e-6f)
    }

    @Test
    fun `未显式跟随系统时系统音量变化不改模式`() {
        val store = SpeakerStateStore()
        store.onSystemVolumeChanged(0.3f)
        assertEquals(SpeakerMode.FOLLOW_SYSTEM, store.mode())
        assertFalse(store.isExplicit())
    }

    @Test
    fun `重启后按持久化保持原模式`() {
        val settings = MemorySettings()
        SpeakerStateStore(settings).select(SpeakerMode.MUTED)
        val restored = SpeakerStateStore(settings)
        assertEquals(SpeakerMode.MUTED, restored.mode())
    }

    @Test
    fun `持久化非法键回退跟随系统 不抛穿透`() {
        val settings = object : SpeakerSettingsPort {
            override fun readMode(): String? = "UNKNOWN_MODE"
            override fun writeMode(mode: SpeakerMode) = Unit
        }
        val store = SpeakerStateStore(settings)
        assertEquals(SpeakerMode.FOLLOW_SYSTEM, store.mode())
    }

    @Test
    fun `显式选跟随系统也算显式选择`() {
        val store = SpeakerStateStore()
        store.select(SpeakerMode.FOLLOW_SYSTEM)
        assertTrue(store.isExplicit())
        assertEquals(SpeakerMode.FOLLOW_SYSTEM, store.mode())
    }

    @Test
    fun `显式后多次系统音量变化模式恒定`() {
        val store = SpeakerStateStore()
        store.select(SpeakerMode.ON)
        store.onSystemVolumeChanged(0.1f)
        store.onSystemVolumeChanged(0.5f)
        store.onSystemVolumeChanged(0.99f)
        assertEquals(SpeakerMode.ON, store.mode())
    }

    @Test
    fun `FU-703 播放端口默认缺失不可用`() {
        assertFalse(SpeakerStateStore().playbackAvailable())
    }

    @Test
    fun `未显式且未读音量落无数据态`() {
        assertTrue(SpeakerStateStore().isEmpty())
    }

    @Test
    fun `应用音量期间进入加载态 完成后退出`() {
        val store = SpeakerStateStore()
        store.markApplying()
        assertTrue(store.isLoading())
        store.markApplied()
        assertFalse(store.isLoading())
    }

    @Test
    fun `应用失败落失败态并登记原因`() {
        val store = SpeakerStateStore()
        store.markApplyFailed("播放端口不可用")
        assertTrue(store.isFailed())
        assertTrue(store.currentError()!!.contains("播放端口不可用"))
    }

    @Test
    fun `系统音量钳制在 0 到 1 之间`() {
        val store = SpeakerStateStore()
        store.onSystemVolumeChanged(1.5f)
        assertEquals(1f, store.current().systemVolume!!, 1e-6f)
        store.onSystemVolumeChanged(-0.5f)
        assertEquals(0f, store.current().systemVolume!!, 1e-6f)
    }

    @Test
    fun `重复 select 更新持久化模式`() {
        val settings = MemorySettings()
        val store = SpeakerStateStore(settings)
        store.select(SpeakerMode.ON)
        store.select(SpeakerMode.FOLLOW_SYSTEM)
        assertEquals("FOLLOW_SYSTEM", settings.persisted)
        assertEquals(SpeakerMode.FOLLOW_SYSTEM, store.mode())
    }
}
