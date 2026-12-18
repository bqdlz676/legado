package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 逍遥态单测（庄子思想融入）：心斋三境门槛、有己则不能化、有待账与逍遥度。
 * 纯 JVM，喂固定毫秒断言，不依赖系统时钟。
 */
class XiaoyaoStateTest {

    // ── 心斋三境门槛 ──

    @Test
    fun `静置时长按 8s 24s 48s 三档落境`() {
        assertEquals(ZhaiPhase.AWAKE, XiaoyaoState.phaseFor(0))
        assertEquals(ZhaiPhase.AWAKE, XiaoyaoState.phaseFor(XiaoyaoState.XU_AFTER_MS - 1))
        assertEquals(ZhaiPhase.XU, XiaoyaoState.phaseFor(XiaoyaoState.XU_AFTER_MS))
        assertEquals(ZhaiPhase.XU, XiaoyaoState.phaseFor(XiaoyaoState.WANG_AFTER_MS - 1))
        assertEquals(ZhaiPhase.WANG, XiaoyaoState.phaseFor(XiaoyaoState.WANG_AFTER_MS))
        assertEquals(ZhaiPhase.WANG, XiaoyaoState.phaseFor(XiaoyaoState.HUA_AFTER_MS - 1))
        assertEquals(ZhaiPhase.HUA, XiaoyaoState.phaseFor(XiaoyaoState.HUA_AFTER_MS))
    }

    @Test
    fun `有己则不能化 选着棋子时停在忘`() {
        assertEquals(ZhaiPhase.WANG, XiaoyaoState.phaseFor(XiaoyaoState.HUA_AFTER_MS, hasSelection = true))
        assertEquals(ZhaiPhase.WANG, XiaoyaoState.phaseFor(XiaoyaoState.HUA_AFTER_MS * 10, hasSelection = true))
        // 松开选择（无己）之后才允许入化。
        assertEquals(ZhaiPhase.HUA, XiaoyaoState.phaseFor(XiaoyaoState.HUA_AFTER_MS, hasSelection = false))
    }

    @Test
    fun `触摸把心斋归零并重新计时`() {
        var now = 100_000L
        val state = XiaoyaoState(clock = { now })
        assertEquals(ZhaiPhase.AWAKE, state.phase)

        now += XiaoyaoState.XU_AFTER_MS
        assertEquals(ZhaiPhase.XU, state.update())
        assertEquals(ZhaiPhase.XU, state.phase)

        // 虚中一触：立刻回醒。
        state.touch()
        assertEquals(ZhaiPhase.AWAKE, state.phase)

        now += XiaoyaoState.XU_AFTER_MS - 1
        assertEquals(ZhaiPhase.AWAKE, state.update())
        now += 1
        assertEquals(ZhaiPhase.XU, state.update())
    }

    @Test
    fun `一路静置可从醒走到化`() {
        var now = 0L
        val state = XiaoyaoState(clock = { now })
        assertEquals(ZhaiPhase.AWAKE, state.update(0))
        assertEquals(ZhaiPhase.XU, state.update(XiaoyaoState.XU_AFTER_MS))
        assertEquals(ZhaiPhase.WANG, state.update(XiaoyaoState.WANG_AFTER_MS))
        assertEquals(ZhaiPhase.HUA, state.update(XiaoyaoState.HUA_AFTER_MS))
        assertEquals(ZhaiPhase.HUA, state.update(XiaoyaoState.HUA_AFTER_MS + 60_000))
    }

    @Test
    fun `update 带选择时最高停在忘 松开后才入化`() {
        var now = 0L
        val state = XiaoyaoState(clock = { now })
        now = XiaoyaoState.HUA_AFTER_MS
        assertEquals(ZhaiPhase.WANG, state.update(now, hasSelection = true))
        assertEquals(ZhaiPhase.WANG, state.phase)
        assertEquals(ZhaiPhase.HUA, state.update(now, hasSelection = false))
    }

    // ── 有待账与逍遥度 ──

    @Test
    fun `有待账按 己 物 言 顺序清点`() {
        assertEquals(
            listOf(Dependence.JI, Dependence.WU, Dependence.YAN),
            XiaoyaoState.pending(hudVisible = true, hasSelection = true, hasCard = true),
        )
        assertEquals(
            listOf(Dependence.WU),
            XiaoyaoState.pending(hudVisible = true, hasSelection = false, hasCard = false),
        )
    }

    @Test
    fun `三条全清即无待 逍遥度 100`() {
        assertTrue(XiaoyaoState.wuDai(hudVisible = false, hasSelection = false, hasCard = false))
        assertFalse(XiaoyaoState.wuDai(hudVisible = true, hasSelection = false, hasCard = false))
        assertEquals(100, XiaoyaoState.xiaoyaoDu(false, false, false))
        assertEquals(0, XiaoyaoState.xiaoyaoDu(true, true, true))
        // 每清一条加一档：3→2 条 33，2→1 条 66，1→0 条 100。
        assertEquals(66, XiaoyaoState.xiaoyaoDu(true, false, false))
        assertEquals(33, XiaoyaoState.xiaoyaoDu(true, true, false))
    }

    @Test
    fun `有待项自带解法文案 非空且不重复`() {
        val labels = Dependence.entries.map { it.label }
        val releases = Dependence.entries.map { it.release }
        assertEquals(3, Dependence.entries.size)
        assertEquals(labels.size, labels.toSet().size)
        assertEquals(releases.size, releases.toSet().size)
        assertTrue(Dependence.entries.all { it.label.isNotBlank() && it.release.isNotBlank() })
    }
}