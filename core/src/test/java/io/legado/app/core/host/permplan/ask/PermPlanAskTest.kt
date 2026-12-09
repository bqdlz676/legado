package io.legado.app.core.host.permplan.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 申请时机与重复弹窗裁决单测：逐条对照批单 §三 ask 判据，断言均为具体值。
 */
class PermPlanAskTest {

    @Test
    fun `default timing by kind`() {
        assertEquals(AskTiming.FIRST_USE, defaultTimingFor(PermKind.STORAGE))
        assertEquals(AskTiming.FIRST_USE, defaultTimingFor(PermKind.NETWORK))
        assertEquals(AskTiming.ON_USER_ACTION, defaultTimingFor(PermKind.NOTIFICATION))
        assertEquals(AskTiming.ON_USER_ACTION, defaultTimingFor(PermKind.LOCATION))
        assertEquals(AskTiming.ON_USER_ACTION, defaultTimingFor(PermKind.MICROPHONE))
    }

    @Test
    fun `denied repeated suggests settings and never prompts again`() {
        val d = AskPolicy.decide(
            timing = AskTiming.FIRST_USE,
            askedBefore = true,
            granted = false,
            deniedOnce = false,
            deniedRepeated = true,
            triggeredByUser = true,
        )
        assertEquals(AskDecision.SETTINGS_SUGGEST, d)
    }

    @Test
    fun `denied once without gesture skips but gesture reprompts`() {
        val passive = AskPolicy.decide(
            timing = AskTiming.FIRST_USE,
            askedBefore = true,
            granted = false,
            deniedOnce = true,
            deniedRepeated = false,
            triggeredByUser = false,
        )
        assertEquals(AskDecision.SKIPPED_DENIED, passive)

        val active = AskPolicy.decide(
            timing = AskTiming.FIRST_USE,
            askedBefore = true,
            granted = false,
            deniedOnce = true,
            deniedRepeated = false,
            triggeredByUser = true,
        )
        assertEquals(AskDecision.PROMPT, active)
    }

    @Test
    fun `granted never prompts again`() {
        val d = AskPolicy.decide(
            timing = AskTiming.ON_PAGE_ENTER,
            askedBefore = true,
            granted = true,
            deniedOnce = false,
            deniedRepeated = false,
            triggeredByUser = false,
        )
        assertEquals(AskDecision.SKIPPED_GRANTED, d)
    }

    @Test
    fun `first ask page enter prompts but use gated timing waits gesture`() {
        val enter = AskPolicy.decide(
            timing = AskTiming.ON_PAGE_ENTER,
            askedBefore = false,
            granted = false,
            deniedOnce = false,
            deniedRepeated = false,
            triggeredByUser = false,
        )
        assertEquals(AskDecision.PROMPT, enter)

        val firstUse = AskPolicy.decide(
            timing = AskTiming.FIRST_USE,
            askedBefore = false,
            granted = false,
            deniedOnce = false,
            deniedRepeated = false,
            triggeredByUser = false,
        )
        assertEquals(AskDecision.SKIPPED_NOT_REACHED, firstUse)

        val action = AskPolicy.decide(
            timing = AskTiming.ON_USER_ACTION,
            askedBefore = false,
            granted = false,
            deniedOnce = false,
            deniedRepeated = false,
            triggeredByUser = false,
        )
        assertEquals(AskDecision.SKIPPED_NOT_REACHED, action)

        val actionActive = AskPolicy.decide(
            timing = AskTiming.ON_USER_ACTION,
            askedBefore = false,
            granted = false,
            deniedOnce = false,
            deniedRepeated = false,
            triggeredByUser = true,
        )
        assertEquals(AskDecision.PROMPT, actionActive)
    }

    @Test
    fun `trace ring keeps newest and drops oldest`() {
        val trace = AskTrace(capacity = 3)
        trace.record(AskRecord(PermKind.STORAGE, AskTiming.FIRST_USE, AskResult.DENIED, 10L))
        trace.record(AskRecord(PermKind.NETWORK, AskTiming.FIRST_USE, AskResult.GRANTED, 20L))
        trace.record(AskRecord(PermKind.LOCATION, AskTiming.ON_USER_ACTION, AskResult.CANCELED, 30L))
        trace.record(AskRecord(PermKind.MICROPHONE, AskTiming.ON_USER_ACTION, AskResult.DENIED, 40L))

        val snap = trace.snapshot()
        assertEquals(3, snap.size)
        assertEquals(20L, snap.first().atMs)
        assertEquals(40L, snap.last().atMs)
        assertEquals(3, trace.size())
    }

    @Test
    fun `trace last for kind and negative capacity fallback`() {
        val trace = AskTrace(capacity = 0)
        trace.record(AskRecord(PermKind.STORAGE, AskTiming.FIRST_USE, AskResult.GRANTED, 5L))
        trace.record(AskRecord(PermKind.NETWORK, AskTiming.FIRST_USE, AskResult.DENIED, 6L))
        assertEquals(1, trace.size())
        val lastStorage = trace.lastFor(PermKind.STORAGE)
        assertNull(lastStorage)
        val lastNetwork = trace.lastFor(PermKind.NETWORK)
        assertTrue(lastNetwork != null)
        assertEquals(AskResult.DENIED, lastNetwork!!.result)
        assertEquals(6L, lastNetwork!!.atMs)
    }
}
