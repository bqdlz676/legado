package io.legado.app.ui.map.crossing.engine

import io.legado.app.audio.SfxMode
import io.legado.app.audio.sfx.SfxRingerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HapticCues] / [HapticGate] 纯 JVM 单测（卡 13 / P2-13 验收锚点）。
 *
 * 把守口径：MUTED 闸门拦截；ALL / SFX_ONLY 放行；四类事件各映射档位；终局重复进入不重复；
 * 存档失败不出事件；铃态 VIBRATE 从严默认拦截；同源提示适配交战 / 溃散；NOOP 桩不抛。
 * 全程不构造 Android View / Vibrator，普通 JVM 可跑。
 */
class HapticCuesTest {

    @Test
    fun `MUTED 闸门拦截四类事件均不出触感`() {
        val gate = HapticGate()
        HapticEvent.entries.forEach { event ->
            val kind = gate.evaluate(event, mode = SfxMode.MUTED, ringer = SfxRingerMode.NORMAL)
            assertNull("MUTED 下 $event 不应触感", kind)
        }
    }

    @Test
    fun `ALL 与 SFX_ONLY 在 NORMAL 铃态放行`() {
        val gate = HapticGate()
        assertEquals(
            HapticKind.COMBAT_HEAVY,
            gate.evaluate(HapticEvent.ENGAGE, mode = SfxMode.ALL, ringer = SfxRingerMode.NORMAL),
        )
        assertEquals(
            HapticKind.COMBAT_HEAVY,
            gate.evaluate(HapticEvent.ENGAGE, mode = SfxMode.SFX_ONLY, ringer = SfxRingerMode.NORMAL),
        )
    }

    @Test
    fun `四类事件各映射到对应触感档位`() {
        assertEquals(HapticKind.COMBAT_HEAVY, HapticCues.resolveHapticEvent(HapticEvent.ENGAGE))
        assertEquals(HapticKind.LOSS_ROUT, HapticCues.resolveHapticEvent(HapticEvent.ROUT))
        assertEquals(HapticKind.SAVE_OK, HapticCues.resolveHapticEvent(HapticEvent.SAVE_OK))
        assertEquals(HapticKind.FINALE, HapticCues.resolveHapticEvent(HapticEvent.FINALE))
    }

    @Test
    fun `终局重复进入只落一次不重复出事件`() {
        val gate = HapticGate()
        val first = gate.evaluate(HapticEvent.FINALE, mode = SfxMode.ALL, ringer = SfxRingerMode.NORMAL)
        assertEquals(HapticKind.FINALE, first)
        assertTrue(gate.finaleAlreadyEmitted)

        val second = gate.evaluate(HapticEvent.FINALE, mode = SfxMode.ALL, ringer = SfxRingerMode.NORMAL)
        assertNull("终局重复进入不应再出触感", second)
        assertTrue(gate.finaleAlreadyEmitted)
    }

    @Test
    fun `存档失败路径不出存档成功触感`() {
        val gate = HapticGate()
        val failed = gate.evaluate(
            HapticEvent.SAVE_OK,
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            saveSucceeded = false,
        )
        assertNull("存档失败不应出触感", failed)

        val saved = gate.evaluate(
            HapticEvent.SAVE_OK,
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            saveSucceeded = true,
        )
        assertEquals(HapticKind.SAVE_OK, saved)
    }

    @Test
    fun `铃态 VIBRATE 从严默认拦截 NORMAL 放行`() {
        val gate = HapticGate()
        assertNull(
            "VIBRATE 铃态默认从严拦截",
            gate.evaluate(HapticEvent.ENGAGE, mode = SfxMode.ALL, ringer = SfxRingerMode.VIBRATE),
        )
        assertNull(
            "SILENT 铃态从严拦截",
            gate.evaluate(HapticEvent.ENGAGE, mode = SfxMode.ALL, ringer = SfxRingerMode.SILENT),
        )
        assertNull(
            "UNKNOWN 铃态从严拦截",
            gate.evaluate(HapticEvent.ENGAGE, mode = SfxMode.ALL, ringer = SfxRingerMode.UNKNOWN),
        )
        assertEquals(
            HapticKind.COMBAT_HEAVY,
            gate.evaluate(HapticEvent.ENGAGE, mode = SfxMode.ALL, ringer = SfxRingerMode.NORMAL),
        )
    }

    @Test
    fun `同源提示适配交战与溃散其余提示无触感档`() {
        val routed = FeedbackCues.FeedbackCue(
            corpsId = "c-1",
            corpsName = "溃军",
            sideId = "A",
            kind = FeedbackCues.CueKind.ROUTED,
            severity = FeedbackCues.CueSeverity.CRITICAL,
        )
        val exposed = FeedbackCues.FeedbackCue(
            corpsId = "c-2",
            corpsName = "接敌",
            sideId = "B",
            kind = FeedbackCues.CueKind.CONTACT_EXPOSED,
            severity = FeedbackCues.CueSeverity.MODERATE,
        )
        val loss = FeedbackCues.FeedbackCue(
            corpsId = "c-3",
            corpsName = "损兵",
            sideId = "A",
            kind = FeedbackCues.CueKind.STRENGTH_LOSS,
            severity = FeedbackCues.CueSeverity.HIGH,
        )

        assertEquals(HapticEvent.ROUT, HapticCues.eventForCue(routed))
        assertEquals(HapticEvent.ENGAGE, HapticCues.eventForCue(exposed))
        assertNull("兵力损失提示无触感档", HapticCues.eventForCue(loss))
        assertNull("空提示不抛", HapticCues.eventForCue(null))
    }

    @Test
    fun `NOOP 分发器不调平台 API 不抛异常`() {
        var dispatched = 0
        val dispatcher = HapticDispatcher { dispatched++ }
        dispatcher.dispatch(HapticKind.SAVE_OK)
        assertEquals(1, dispatched)

        // NOOP 桩不调平台 API、不抛；无返回值可断言，仅确认调用不炸。
        HapticDispatcher.NOOP.dispatch(HapticKind.FINALE)
    }
}
