package io.legado.app.ui.map.view

import io.legado.app.ui.map.host.SpeakerMode
import io.legado.app.ui.map.host.SpeakerState
import io.legado.app.ui.map.host.SpeakerStateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-704 [SpeakerStateVisualPlan] 单测：三态排布、显式选择不被系统音量覆盖、
 * 持久化与音量快照回读、确定性。断言均给具体期望值。
 */
class SpeakerStateViewTest {

    private fun state(
        mode: SpeakerMode = SpeakerMode.FOLLOW_SYSTEM,
        explicit: Boolean = false,
        systemVolume: Float? = null,
        persisted: Boolean = false,
    ): SpeakerState = SpeakerState(
        mode = mode,
        explicit = explicit,
        systemVolume = systemVolume,
        persisted = persisted,
    )

    @Test
    fun `默认跟随系统激活`() {
        val plan = SpeakerStateVisualPlan.plan(state())
        assertEquals(SpeakerMode.FOLLOW_SYSTEM, plan.activeMode)
        assertEquals("跟随系统", plan.activeLabel)
        assertFalse(plan.explicit)
        assertNull(plan.systemVolume)
    }

    @Test
    fun `三入口固定顺序`() {
        val plan = SpeakerStateVisualPlan.plan(state())
        assertEquals(
            listOf(SpeakerMode.ON, SpeakerMode.MUTED, SpeakerMode.FOLLOW_SYSTEM),
            plan.entries.map { it.mode },
        )
    }

    @Test
    fun `开态激活行命中 ON`() {
        val plan = SpeakerStateVisualPlan.plan(state(mode = SpeakerMode.ON, explicit = true))
        assertTrue(plan.entries.first { it.mode == SpeakerMode.ON }.active)
        assertFalse(plan.entries.first { it.mode == SpeakerMode.MUTED }.active)
    }

    @Test
    fun `静音态激活行命中 MUTED`() {
        val plan = SpeakerStateVisualPlan.plan(state(mode = SpeakerMode.MUTED, explicit = true))
        assertTrue(plan.entries.first { it.mode == SpeakerMode.MUTED }.active)
    }

    @Test
    fun `跟随系统态激活行命中 FOLLOW_SYSTEM`() {
        val plan = SpeakerStateVisualPlan.plan(state())
        assertTrue(plan.entries.first { it.mode == SpeakerMode.FOLLOW_SYSTEM }.active)
    }

    @Test
    fun `显式标记透传`() {
        assertTrue(SpeakerStateVisualPlan.plan(state(explicit = true)).explicit)
        assertFalse(SpeakerStateVisualPlan.plan(state()).explicit)
    }

    @Test
    fun `显式锁定标记回读 不被系统音量覆盖`() {
        assertTrue(SpeakerStateVisualPlan.overrideLocked(state(explicit = true)))
        assertTrue(SpeakerStateVisualPlan.plan(state(explicit = true)).overrideLocked)
    }

    @Test
    fun `系统音量快照透传`() {
        val plan = SpeakerStateVisualPlan.plan(state(systemVolume = 0.66f))
        assertEquals(0.66f, plan.systemVolume!!, 1e-6f)
    }

    @Test
    fun `持久化标记透传`() {
        assertTrue(SpeakerStateVisualPlan.plan(state(persisted = true)).persisted)
        assertFalse(SpeakerStateVisualPlan.plan(state()).persisted)
    }

    @Test
    fun `模式中文标签三态闭合`() {
        assertEquals("开", SpeakerStateVisualPlan.label(SpeakerMode.ON))
        assertEquals("静音", SpeakerStateVisualPlan.label(SpeakerMode.MUTED))
        assertEquals("跟随系统", SpeakerStateVisualPlan.label(SpeakerMode.FOLLOW_SYSTEM))
    }

    @Test
    fun `模式图标三态闭合`() {
        assertEquals("🔊", SpeakerStateVisualPlan.glyph(SpeakerMode.ON))
        assertEquals("🔈", SpeakerStateVisualPlan.glyph(SpeakerMode.MUTED))
        assertEquals("🔇", SpeakerStateVisualPlan.glyph(SpeakerMode.FOLLOW_SYSTEM))
    }

    @Test
    fun `未显式跟随系统不锁定`() {
        assertFalse(SpeakerStateVisualPlan.overrideLocked(state()))
        assertFalse(SpeakerStateVisualPlan.plan(state()).overrideLocked)
    }

    @Test
    fun `显式选开后系统音量变化模式恒定 不被覆盖`() {
        val store = SpeakerStateStore()
        store.select(SpeakerMode.ON)
        store.onSystemVolumeChanged(0.2f)
        store.onSystemVolumeChanged(0.9f)
        val plan = SpeakerStateVisualPlan.plan(store.current())
        assertEquals(SpeakerMode.ON, plan.activeMode)
        assertTrue(plan.overrideLocked)
    }

    @Test
    fun `同状态两次方案相等 纯函数确定性`() {
        val host = state(mode = SpeakerMode.MUTED, explicit = true, persisted = true)
        assertEquals(SpeakerStateVisualPlan.plan(host), SpeakerStateVisualPlan.plan(host))
    }

    @Test
    fun `激活入口回读`() {
        val plan = SpeakerStateVisualPlan.plan(state(mode = SpeakerMode.MUTED, explicit = true))
        assertEquals(SpeakerMode.MUTED, SpeakerStateVisualPlan.activeEntry(plan).mode)
        assertEquals("静音", SpeakerStateVisualPlan.activeEntry(plan).label)
    }
}
