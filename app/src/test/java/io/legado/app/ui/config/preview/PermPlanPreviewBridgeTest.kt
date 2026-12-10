package io.legado.app.ui.config.preview

import io.legado.app.core.host.permplan.ask.AskDecision
import io.legado.app.core.host.permplan.ask.AskTiming
import io.legado.app.core.host.permplan.ask.PermKind
import io.legado.app.core.host.permplan.state.PermState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 权限申请计划桥单测：经 [PermPlanPreviewBridge] 对 core `permplan`
 * 规则件（AskTiming / AskPolicy / DenyPick / PermAuditRecorder）做断言。
 * 断言对象为时机档、本轮裁决、申请顺序、审计留痕与降级说明；改坏行为即变红。
 */
class PermPlanPreviewBridgeTest {

    private companion object {
        const val NOW_MS: Long = 1_700_000_000_000L
    }

    private fun bridge() = PermPlanPreviewBridge()

    @Test
    fun `initial snapshot is empty with blank audit`() {
        val view = bridge().snapshot()
        assertNull(view.scenario)
        assertTrue(view.empty)
        assertTrue(view.rows.isEmpty())
        assertTrue(view.audit.states.isEmpty())
        assertTrue(view.audit.lastAskedMs.isEmpty())
        assertTrue(view.audit.settingsGuideCount.isEmpty())
    }

    @Test
    fun `fresh install without gesture reaches not reached for every kind`() {
        val view = bridge().plan(
            scenario = PermPlanPreviewBridge.PlanScenario.FRESH_INSTALL,
            triggeredByUser = false,
            nowMs = NOW_MS,
        )
        assertFalse(view.empty)
        assertEquals(5, view.rows.size)
        view.rows.forEach { row ->
            assertEquals(AskDecision.SKIPPED_NOT_REACHED, row.decision)
            assertTrue(row.reason.isNotBlank())
            assertNull(row.denyNote)
        }
    }

    @Test
    fun `plan order puts first use kinds before user action kinds`() {
        val view = bridge().plan(
            scenario = PermPlanPreviewBridge.PlanScenario.FRESH_INSTALL,
            triggeredByUser = false,
            nowMs = NOW_MS,
        )
        val kinds = view.rows.map { it.kind }
        assertEquals(
            listOf(PermKind.STORAGE, PermKind.NETWORK, PermKind.NOTIFICATION, PermKind.LOCATION, PermKind.MICROPHONE),
            kinds,
        )
        assertEquals(AskTiming.FIRST_USE, view.rows[0].timing)
        assertEquals(AskTiming.FIRST_USE, view.rows[1].timing)
        assertEquals(AskTiming.ON_USER_ACTION, view.rows[2].timing)
        assertEquals(AskTiming.ON_USER_ACTION, view.rows[3].timing)
        assertEquals(AskTiming.ON_USER_ACTION, view.rows[4].timing)
    }

    @Test
    fun `fresh install with gesture prompts first use and action kinds`() {
        val view = bridge().plan(
            scenario = PermPlanPreviewBridge.PlanScenario.FRESH_INSTALL,
            triggeredByUser = true,
            nowMs = NOW_MS,
        )
        view.rows.forEach { row ->
            assertEquals(AskDecision.PROMPT, row.decision)
        }
        view.audit.lastAskedMs.forEach { (kind, atMs) ->
            assertEquals(NOW_MS, atMs)
            assertTrue(kind in PermKind.entries)
        }
        assertEquals(5, view.audit.lastAskedMs.size)
    }

    @Test
    fun `denied once without gesture skips but granted never prompts again`() {
        val deniedOnce = bridge().plan(
            scenario = PermPlanPreviewBridge.PlanScenario.DENIED_ONCE,
            triggeredByUser = false,
            nowMs = NOW_MS,
        )
        deniedOnce.rows.forEach { row ->
            assertEquals(AskDecision.SKIPPED_DENIED, row.decision)
            val denyNote = requireNotNull(row.denyNote)
            assertTrue(denyNote.isNotBlank())
        }

        val seeded = bridge()
        seeded.seedEncoded("STORAGE=GRANTED")
        val granted = seeded.plan(
            scenario = PermPlanPreviewBridge.PlanScenario.FRESH_INSTALL,
            triggeredByUser = true,
            nowMs = NOW_MS,
        )
        val storage = granted.rows.first { it.kind == PermKind.STORAGE }
        assertEquals(AskDecision.SKIPPED_GRANTED, storage.decision)
        assertEquals(PermState.GRANTED, storage.state)
        assertNull(storage.denyNote)
    }

    @Test
    fun `repeated denied lands settings suggestion and records guide count`() {
        val view = bridge().plan(
            scenario = PermPlanPreviewBridge.PlanScenario.DENIED_MULTIPLE,
            triggeredByUser = false,
            nowMs = NOW_MS,
        )
        view.rows.forEach { row ->
            assertEquals(AskDecision.SETTINGS_SUGGEST, row.decision)
            val denyNote = requireNotNull(row.denyNote)
            assertTrue(denyNote.isNotBlank())
            assertEquals(PermState.DENIED_MULTIPLE, row.state)
        }
        assertEquals(5, view.audit.settingsGuideCount.size)
        view.audit.settingsGuideCount.values.forEach { count ->
            assertEquals(1, count)
        }
    }

    @Test
    fun `bad seed string decodes to empty states and roundtrips encode`() {
        val seeded = bridge()
        seeded.seedEncoded(";;bad-segment;STORAGE=GRANTED;NETWORK=DENIED_ONCE")
        val view = seeded.plan(
            scenario = PermPlanPreviewBridge.PlanScenario.FRESH_INSTALL,
            triggeredByUser = false,
            nowMs = NOW_MS,
        )
        assertEquals(PermState.GRANTED, view.audit.states.getValue(PermKind.STORAGE))
        assertEquals(PermState.DENIED_ONCE, view.audit.states.getValue(PermKind.NETWORK))
        val encoded = seeded.encodeAudit()
        assertTrue(encoded.contains("STORAGE=GRANTED"))
        assertTrue(encoded.contains("NETWORK=DENIED_ONCE"))
    }

    @Test
    fun `reset clears scenario and seeded states`() {
        val bridge = bridge()
        bridge.seedEncoded("STORAGE=GRANTED")
        bridge.plan(
            scenario = PermPlanPreviewBridge.PlanScenario.FIRST_USE,
            triggeredByUser = true,
            nowMs = NOW_MS,
        )
        val view = bridge.reset()
        assertNull(view.scenario)
        assertTrue(view.empty)
        assertTrue(view.audit.states.isEmpty())
    }
}
