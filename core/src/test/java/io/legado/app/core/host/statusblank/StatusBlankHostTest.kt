package io.legado.app.core.host.statusblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StatusBlankHostTest {

    private fun host() = StatusBlankHost()

    @Test
    fun `time missing descriptor exact`() {
        val h = host()
        val out = h.timeMissing()
        assertTrue(out is BlankOutcome.Ready)
        val ready = out as BlankOutcome.Ready
        assertEquals(BlankKind.TIME_MISSING, ready.kind)
        assertEquals("blank.time-missing", ready.reasonKey)
        assertTrue(ready.suggestion.isNotBlank())
    }

    @Test
    fun `batt unknown descriptor exact`() {
        val h = host()
        val ready = h.battUnknown() as BlankOutcome.Ready
        assertEquals(BlankKind.BATT_UNKNOWN, ready.kind)
        assertEquals("blank.batt-unknown", ready.reasonKey)
        assertTrue(ready.suggestion.isNotBlank())
    }

    @Test
    fun `duration illegal descriptor exact`() {
        val h = host()
        val ready = h.durationIllegal() as BlankOutcome.Ready
        assertEquals(BlankKind.DURATION_ILLEGAL, ready.kind)
        assertEquals("blank.duration-illegal", ready.reasonKey)
        assertTrue(ready.suggestion.isNotBlank())
    }

    @Test
    fun `resolve code zero maps time missing`() {
        val h = host()
        val ready = h.resolve(0) as BlankOutcome.Ready
        assertEquals(BlankKind.TIME_MISSING, ready.kind)
        assertEquals("blank.time-missing", ready.reasonKey)
    }

    @Test
    fun `resolve code one maps batt unknown`() {
        val h = host()
        val ready = h.resolve(1) as BlankOutcome.Ready
        assertEquals(BlankKind.BATT_UNKNOWN, ready.kind)
    }

    @Test
    fun `resolve code two maps duration illegal`() {
        val h = host()
        val ready = h.resolve(2) as BlankOutcome.Ready
        assertEquals(BlankKind.DURATION_ILLEGAL, ready.kind)
    }

    @Test
    fun `unregistered code degrades fallback`() {
        val h = host()
        val out = h.resolve(7)
        assertTrue(out is BlankOutcome.Degraded)
        val degraded = out as BlankOutcome.Degraded
        assertEquals("blank.unknown-kind", degraded.reasonKey)
        assertEquals("kind-code-unrecognized", degraded.note)
    }

    @Test
    fun `missing sentinel reports empty`() {
        val h = host()
        val out = h.resolve(-1)
        assertTrue(out is BlankOutcome.Empty)
        val empty = out as BlankOutcome.Empty
        assertEquals("blank.descriptor-missing", empty.reasonKey)
    }

    @Test
    fun `corrupt sentinel fails`() {
        val h = host()
        val out = h.resolve(-99)
        assertTrue(out is BlankOutcome.Failed)
        val failed = out as BlankOutcome.Failed
        assertEquals("blank.code-corrupt", failed.errorKey)
    }

    @Test
    fun `three registered reason keys are distinct`() {
        val h = host()
        val keys = setOf(
            (h.timeMissing() as BlankOutcome.Ready).reasonKey,
            (h.battUnknown() as BlankOutcome.Ready).reasonKey,
            (h.durationIllegal() as BlankOutcome.Ready).reasonKey,
        )
        assertEquals(3, keys.size)
    }

    @Test
    fun `all suggestions carry non empty text`() {
        val h = host()
        assertTrue((h.timeMissing() as BlankOutcome.Ready).suggestion.isNotBlank())
        assertTrue((h.battUnknown() as BlankOutcome.Ready).suggestion.isNotBlank())
        assertTrue((h.durationIllegal() as BlankOutcome.Ready).suggestion.isNotBlank())
    }

    @Test
    fun `resolve code two duration suggestion non empty`() {
        val h = host()
        val ready = h.resolve(2) as BlankOutcome.Ready
        assertTrue(ready.suggestion.isNotBlank())
        assertEquals(BlankKind.DURATION_ILLEGAL, ready.kind)
    }

    @Test
    fun `stats accumulate ready degraded empty failed`() {
        val h = host()
        h.timeMissing()
        h.resolve(7)
        h.resolve(-1)
        h.resolve(-99)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
    }
}
