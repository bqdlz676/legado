package io.legado.app.core.audiobridge

import io.legado.app.core.audiobridge.cue.CueEvent
import io.legado.app.core.audiobridge.cue.CueKind
import io.legado.app.core.audiobridge.cue.CueTrigger
import io.legado.app.core.audiobridge.cue.CueVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CueTrigger] 音效触发规则单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：三类放行、同事件去重、冷却期压制与剩余毫秒、跨类别不共享冷却、
 * 类别停用、非法入参拒绝、负冷却配置被拒；冷却判定只用入参 nowMs。
 */
class CueTest {

    /** 夹具快捷构造事件；atMs 默认 0，可按需入参盖戳。 */
    private fun evt(kind: CueKind, ref: String, at: Long = 0L) = CueEvent(kind, ref, at)

    @Test
    fun `首次候选事件放行并回盖戳时间`() {
        // 红点：首事件被误压，或 afterMs 丢带入参时间。
        val trigger = CueTrigger()
        val verdict = trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1"), 1000L)
        assertTrue(verdict is CueVerdict.Fired)
        assertEquals(1000L, (verdict as CueVerdict.Fired).afterMs)
    }

    @Test
    fun `同类同锚点重复事件去重压制`() {
        // 红点：重复同事件又放一遍，去重锚点失效。
        val trigger = CueTrigger()
        trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1"), 0L)
        val verdict = trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1", 50L), 60L)
        assertTrue(verdict is CueVerdict.SuppressedDedup)
    }

    @Test
    fun `冷却期内同类不同锚点压制并回剩余毫秒`() {
        // 红点：冷却期穿放，或剩余毫秒算错。
        val trigger = CueTrigger()
        trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1"), 0L)
        val verdict = trigger.evaluate(evt(CueKind.PAGE_FLIP, "p2"), 200L)
        assertTrue(verdict is CueVerdict.SuppressedCooldown)
        assertEquals(100L, (verdict as CueVerdict.SuppressedCooldown).remainingMs)
    }

    @Test
    fun `冷却期满后同类不同锚点放行`() {
        val trigger = CueTrigger()
        trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1"), 0L)
        val verdict = trigger.evaluate(evt(CueKind.PAGE_FLIP, "p2"), 300L)
        assertTrue(verdict is CueVerdict.Fired)
    }

    @Test
    fun `跨类别不共享冷却`() {
        // 红点：翻页刚放，章节切换被误压到翻页冷却里。
        val trigger = CueTrigger()
        trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1"), 0L)
        val verdict = trigger.evaluate(evt(CueKind.CHAPTER_CHANGE, "c1"), 10L)
        assertTrue(verdict is CueVerdict.Fired)
    }

    @Test
    fun `类别停用后候选压制`() {
        val trigger = CueTrigger()
        trigger.configure(CueKind.GOAL_MET, enabledFlag = false, cooldownMs = 1000L)
        val verdict = trigger.evaluate(evt(CueKind.GOAL_MET, "g1"), 0L)
        assertTrue(verdict is CueVerdict.Disabled)
    }

    @Test
    fun `类别重新启用后恢复放行`() {
        val trigger = CueTrigger()
        trigger.configure(CueKind.GOAL_MET, enabledFlag = false, cooldownMs = 1000L)
        trigger.configure(CueKind.GOAL_MET, enabledFlag = true, cooldownMs = 1000L)
        assertTrue(trigger.isEnabled(CueKind.GOAL_MET))
        assertTrue(trigger.evaluate(evt(CueKind.GOAL_MET, "g1"), 0L) is CueVerdict.Fired)
    }

    @Test
    fun `空锚点事件判不可受理`() {
        val trigger = CueTrigger()
        assertTrue(trigger.evaluate(evt(CueKind.PAGE_FLIP, "  "), 0L) is CueVerdict.Rejected)
    }

    @Test
    fun `负事件时间戳判不可受理`() {
        val trigger = CueTrigger()
        assertTrue(trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1", at = -1L), 0L) is CueVerdict.Rejected)
    }

    @Test
    fun `负裁决时间戳判不可受理`() {
        val trigger = CueTrigger()
        assertTrue(trigger.evaluate(evt(CueKind.PAGE_FLIP, "p1"), -5L) is CueVerdict.Rejected)
    }

    @Test
    fun `负冷却配置被拒且原档位保留`() {
        // 红点：负冷却静默改档，或配置拒绝后旧档被冲掉。
        val trigger = CueTrigger()
        assertFalse(trigger.configure(CueKind.PAGE_FLIP, enabledFlag = true, cooldownMs = -1L))
        assertEquals(300L, trigger.currentCooldown(CueKind.PAGE_FLIP))
    }

    @Test
    fun `自定义冷却档位生效`() {
        // 红点：configure 改不动冷却，仍走默认档。
        val trigger = CueTrigger()
        trigger.configure(CueKind.GOAL_MET, enabledFlag = true, cooldownMs = 50L)
        trigger.evaluate(evt(CueKind.GOAL_MET, "g1"), 0L)
        val verdict = trigger.evaluate(evt(CueKind.GOAL_MET, "g2"), 40L)
        assertTrue(verdict is CueVerdict.SuppressedCooldown)
        assertEquals(10L, (verdict as CueVerdict.SuppressedCooldown).remainingMs)
    }

    @Test
    fun `初始三类均启用`() {
        val trigger = CueTrigger()
        assertTrue(trigger.isEnabled(CueKind.PAGE_FLIP))
        assertTrue(trigger.isEnabled(CueKind.CHAPTER_CHANGE))
        assertTrue(trigger.isEnabled(CueKind.GOAL_MET))
    }
}
