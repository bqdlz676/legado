package io.legado.app.ui.map.crossing.shell

import io.legado.app.audio.SfxMode
import io.legado.app.audio.sfx.SfxRingerMode
import io.legado.app.ui.map.crossing.engine.FeedbackCues
import io.legado.app.ui.map.crossing.engine.HapticGate
import io.legado.app.ui.map.crossing.engine.HapticKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡13 壳层触感分发桥 [emitCueHaptics] 纯 JVM 单测（不启 Compose / Android）。
 *
 * 把守口径：
 * - 交战暴露 → COMBAT_HEAVY、溃散 → LOSS_ROUT 逐条经闸门分发；贴不上的 cue（损兵 / 投降 / 归建 / 士气）
 *   静默跳过，不兜底造档；
 * - 三态 MUTED 与非 NORMAL 铃态（SILENT / VIBRATE）从严拦截不出触感；SFX_ONLY 放行；
 * - 壳层接线只经本桥与 HapticGate，不在壳层重写闸门（既有 HapticCuesTest 8 例口径不被顶掉）。
 */
class HapticWireTest {

    private fun cue(kind: FeedbackCues.CueKind, id: String = "a") = FeedbackCues.FeedbackCue(
        corpsId = id,
        corpsName = id,
        sideId = "A",
        kind = kind,
        severity = FeedbackCues.CueSeverity.HIGH,
    )

    @Test
    fun `交战暴露与溃散逐条经闸门分发到对应档位`() {
        val out = mutableListOf<HapticKind>()
        emitCueHaptics(
            cues = listOf(
                cue(FeedbackCues.CueKind.CONTACT_EXPOSED, "a"),
                cue(FeedbackCues.CueKind.ROUTED, "b"),
                cue(FeedbackCues.CueKind.STRENGTH_LOSS, "c"),
            ),
            gate = HapticGate(),
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            dispatch = { out += it },
        )
        assertEquals(listOf(HapticKind.COMBAT_HEAVY, HapticKind.LOSS_ROUT), out)
    }

    @Test
    fun `静音态与非正常铃态从严拦截不出触感`() {
        val out = mutableListOf<HapticKind>()
        emitCueHaptics(
            listOf(cue(FeedbackCues.CueKind.CONTACT_EXPOSED)),
            HapticGate(),
            SfxMode.MUTED,
            SfxRingerMode.NORMAL,
        ) { out += it }
        emitCueHaptics(
            listOf(cue(FeedbackCues.CueKind.CONTACT_EXPOSED)),
            HapticGate(),
            SfxMode.ALL,
            SfxRingerMode.SILENT,
        ) { out += it }
        emitCueHaptics(
            listOf(cue(FeedbackCues.CueKind.ROUTED)),
            HapticGate(),
            SfxMode.ALL,
            SfxRingerMode.VIBRATE,
        ) { out += it }
        emitCueHaptics(
            listOf(cue(FeedbackCues.CueKind.ROUTED)),
            HapticGate(),
            SfxMode.ALL,
            SfxRingerMode.UNKNOWN,
        ) { out += it }
        assertTrue("拦截口径下不得出任何档位", out.isEmpty())
    }

    @Test
    fun `仅音效态放行且贴不上的 cue 静默跳过`() {
        val out = mutableListOf<HapticKind>()
        emitCueHaptics(
            cues = listOf(
                cue(FeedbackCues.CueKind.SURRENDERED),
                cue(FeedbackCues.CueKind.CORPS_APPEARED),
                cue(FeedbackCues.CueKind.MORALE_DROP),
                cue(FeedbackCues.CueKind.CORPS_LOST_IN_ORDER),
                cue(FeedbackCues.CueKind.ROUTED),
            ),
            gate = HapticGate(),
            mode = SfxMode.SFX_ONLY,
            ringer = SfxRingerMode.NORMAL,
            dispatch = { out += it },
        )
        assertEquals(listOf(HapticKind.LOSS_ROUT), out)
    }

    @Test
    fun `空 cue 列表不触发分发`() {
        val out = mutableListOf<HapticKind>()
        emitCueHaptics(
            cues = emptyList(),
            gate = HapticGate(),
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            dispatch = { out += it },
        )
        assertTrue(out.isEmpty())
    }
}