package io.legado.app.core.host.permplan.state

import io.legado.app.core.host.permplan.ask.PermKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 权限状态机 / 串化 / 审计单测：合法非法转移、坏串回落、审计计数口径。
 */
class PermPlanStateTest {

    @Test
    fun `legal transitions walk the five states`() {
        val granted = PermTransition.transition(PermState.NOT_ASKED, PermEvent.GRANTED)
        assertTrue(granted.accepted)
        assertEquals(PermState.GRANTED, granted.next)
        assertNull(granted.reason)

        val once = PermTransition.transition(PermState.NOT_ASKED, PermEvent.DENIED)
        assertTrue(once.accepted)
        assertEquals(PermState.DENIED_ONCE, once.next)

        val multiple = PermTransition.transition(PermState.DENIED_ONCE, PermEvent.DENIED)
        assertTrue(multiple.accepted)
        assertEquals(PermState.DENIED_MULTIPLE, multiple.next)

        val permanent = PermTransition.transition(PermState.DENIED_MULTIPLE, PermEvent.DENIED_AGAIN)
        assertTrue(permanent.accepted)
        assertEquals(PermState.PERMANENTLY_DENIED, permanent.next)

        val reopen = PermTransition.transition(PermState.PERMANENTLY_DENIED, PermEvent.GRANTED)
        assertTrue(reopen.accepted)
        assertEquals(PermState.GRANTED, reopen.next)

        val reset = PermTransition.transition(PermState.GRANTED, PermEvent.RESET)
        assertTrue(reset.accepted)
        assertEquals(PermState.NOT_ASKED, reset.next)
    }

    @Test
    fun `illegal transition keeps state and records reason`() {
        val illegal = PermTransition.transition(PermState.NOT_ASKED, PermEvent.DENIED_AGAIN)
        assertFalse(illegal.accepted)
        assertEquals(PermState.NOT_ASKED, illegal.next)
        assertEquals(PermTransition.ILLEGAL_REASON, illegal.reason)

        val illegal2 = PermTransition.transition(PermState.GRANTED, PermEvent.DENIED_AGAIN)
        assertFalse(illegal2.accepted)
        assertEquals(PermState.GRANTED, illegal2.next)
        assertEquals(PermTransition.ILLEGAL_REASON, illegal2.reason)

        val illegal3 = PermTransition.transition(PermState.DENIED_ONCE, PermEvent.REQUESTED)
        assertFalse(illegal3.accepted)
        assertEquals(PermState.DENIED_ONCE, illegal3.next)
    }

    @Test
    fun `persist round trip keeps every entry`() {
        val snapshot = mapOf(
            PermKind.STORAGE to PermState.GRANTED,
            PermKind.NETWORK to PermState.DENIED_ONCE,
            PermKind.MICROPHONE to PermState.PERMANENTLY_DENIED,
        )
        val encoded = PermPersist.encode(snapshot)
        val decoded = PermPersist.decode(encoded)
        assertEquals(snapshot, decoded)
        assertEquals(PermState.GRANTED, decoded[PermKind.STORAGE])
        assertEquals(PermState.DENIED_ONCE, decoded[PermKind.NETWORK])
    }

    @Test
    fun `bad string falls back to not asked`() {
        assertTrue(PermPersist.decode(null).isEmpty())
        assertTrue(PermPersist.decode("").isEmpty())
        assertTrue(PermPersist.decode("   ").isEmpty())

        val garbled = PermPersist.decode("STORAGE=GRANTED;bogus;NETWORK=BOGUS_STATE;=NOT_ASKED")
        assertEquals(PermState.GRANTED, garbled[PermKind.STORAGE])
        assertEquals(PermState.NOT_ASKED, garbled[PermKind.NETWORK])
        assertFalse(garbled.containsKey(PermKind.LOCATION))
    }

    @Test
    fun `audit recorder records state ask time and guide count`() {
        val recorder = PermAuditRecorder()
        recorder.noteState(PermKind.NETWORK, PermState.DENIED_MULTIPLE)
        recorder.noteAsk(PermKind.NETWORK, 1000L)
        recorder.noteAsk(PermKind.NETWORK, 2000L)
        recorder.noteSettingsGuide(PermKind.NETWORK)
        recorder.noteSettingsGuide(PermKind.NETWORK)
        recorder.noteSettingsGuide(PermKind.LOCATION)

        val snap = recorder.snapshot()
        assertEquals(PermState.DENIED_MULTIPLE, snap.states[PermKind.NETWORK])
        assertEquals(2000L, snap.lastAskedMs[PermKind.NETWORK])
        assertEquals(2, snap.settingsGuideCount[PermKind.NETWORK])
        assertEquals(1, snap.settingsGuideCount[PermKind.LOCATION])
        assertNull(snap.states[PermKind.STORAGE])

        assertTrue(PermAudit.Empty.states.isEmpty())
        assertTrue(PermAudit.Empty.lastAskedMs.isEmpty())
        assertTrue(PermAudit.Empty.settingsGuideCount.isEmpty())
    }
}
