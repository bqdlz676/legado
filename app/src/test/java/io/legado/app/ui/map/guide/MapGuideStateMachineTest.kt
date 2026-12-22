package io.legado.app.ui.map.guide

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-GUIDE-01 状态机单测：首展、跳过不再出现、主动可重看、重装复位、持久化桩。纯 JVM。
 */
class MapGuideStateMachineTest {

    private class MemoryStore : GuideStore {
        val finished = mutableSetOf<String>()
        override fun isFinished(key: String) = key in finished
        override fun markFinished(key: String) { finished += key }
        override fun reset(key: String) { finished -= key }
        override fun resetAll() { finished.clear() }
    }

    @Test
    fun `首次进入展示引导`() {
        val m = MapGuideStateMachine(MemoryStore())
        assertTrue(m.shouldShow("map", openedManually = false))
        m.begin("map")
        assertTrue(m.state() == GuideState.SHOWING)
    }

    @Test
    fun `完成后不再自动出现`() {
        val store = MemoryStore()
        val m = MapGuideStateMachine(store)
        m.complete("map")
        assertFalse(m.shouldShow("map", openedManually = false))
        assertTrue(m.state() == GuideState.FINISHED)
    }

    @Test
    fun `跳过与完成同口径不再出现`() {
        val m = MapGuideStateMachine(MemoryStore())
        m.skip("sky")
        assertFalse(m.shouldShow("sky", openedManually = false))
    }

    @Test
    fun `主动打开即使完成也可重看`() {
        val m = MapGuideStateMachine(MemoryStore())
        m.complete("map")
        assertTrue(m.shouldShow("map", openedManually = true))
    }

    @Test
    fun `重装复位后重新出现`() {
        val store = MemoryStore()
        val m = MapGuideStateMachine(store)
        m.complete("map")
        m.reinstallReset("map")
        assertFalse(store.isFinished("map"))
        assertTrue(m.shouldShow("map", openedManually = false))
    }

    @Test
    fun `全量复位清空全部引导标志`() {
        val store = MemoryStore()
        val m = MapGuideStateMachine(store)
        m.complete("map")
        m.complete("sky")
        m.reinstallReset()
        assertTrue(store.finished.isEmpty())
    }
}
