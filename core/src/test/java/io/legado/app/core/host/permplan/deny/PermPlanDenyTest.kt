package io.legado.app.core.host.permplan.deny

import io.legado.app.core.host.permplan.ask.PermKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拒绝降级路径单测：候选顺序、按次数退让、空候选兜底、文案恒非空、条数预算合并。
 */
class PermPlanDenyTest {

    @Test
    fun `paths ordered by kind`() {
        assertEquals(
            listOf(DenyPath.USE_CACHE, DenyPath.DISABLE_FEATURE),
            DenyPick.pathsFor(PermKind.STORAGE),
        )
        assertEquals(
            listOf(DenyPath.USE_CACHE, DenyPath.MANUAL_INPUT, DenyPath.DISABLE_FEATURE),
            DenyPick.pathsFor(PermKind.NETWORK),
        )
        assertEquals(
            listOf(DenyPath.DISABLE_FEATURE),
            DenyPick.pathsFor(PermKind.NOTIFICATION),
        )
        assertEquals(
            listOf(DenyPath.MANUAL_INPUT, DenyPath.DISABLE_FEATURE),
            DenyPick.pathsFor(PermKind.LOCATION),
        )
        assertEquals(
            listOf(DenyPath.MANUAL_INPUT, DenyPath.DISABLE_FEATURE),
            DenyPick.pathsFor(PermKind.MICROPHONE),
        )
    }

    @Test
    fun `pick escalates with deny count and clamps to last`() {
        val first = DenyPick.pick(PermKind.NETWORK, 1)
        assertEquals(DenyPath.USE_CACHE, first.path)
        assertFalse(first.fallback)

        val second = DenyPick.pick(PermKind.NETWORK, 2)
        assertEquals(DenyPath.MANUAL_INPUT, second.path)
        assertFalse(second.fallback)

        val third = DenyPick.pick(PermKind.NETWORK, 3)
        assertEquals(DenyPath.DISABLE_FEATURE, third.path)

        val overflow = DenyPick.pick(PermKind.NETWORK, 9)
        assertEquals(DenyPath.DISABLE_FEATURE, overflow.path)

        val nonPositive = DenyPick.pick(PermKind.LOCATION, 0)
        assertEquals(DenyPath.MANUAL_INPUT, nonPositive.path)
    }

    @Test
    fun `empty candidate list falls back to disable feature`() {
        val result = DenyPick.pickFrom(emptyList(), 1)
        assertEquals(DenyPath.DISABLE_FEATURE, result.path)
        assertTrue(result.fallback)
    }

    @Test
    fun `copy never blank for every kind and path`() {
        var nonBlank = 0
        PermKind.entries.forEach { kind ->
            DenyPath.entries.forEach { path ->
                val text = DenyCopy.copy(kind, path)
                assertFalse(text.isBlank())
                nonBlank++
            }
        }
        assertEquals(20, nonBlank)
    }

    @Test
    fun `budget under limit keeps all and no summary`() {
        val items = listOf(
            DenyItem(PermKind.STORAGE, DenyCopy.copy(PermKind.STORAGE, DenyPath.USE_CACHE)),
            DenyItem(PermKind.NETWORK, DenyCopy.copy(PermKind.NETWORK, DenyPath.USE_CACHE)),
        )
        val result = DenyBudget(limit = 3).admit(items)
        assertEquals(2, result.kept.size)
        assertNull(result.mergedSummary)
        assertEquals(0, result.mergedCount)
    }

    @Test
    fun `budget over limit merges tail into one summary`() {
        val items = (0 until 4).map { i ->
            DenyItem(PermKind.NETWORK, "降级说明 $i")
        }
        val result = DenyBudget(limit = 2).admit(items)
        assertEquals(1, result.kept.size)
        assertEquals(3, result.mergedCount)
        assertNotNull(result.mergedSummary)
        assertFalse(result.mergedSummary!!.isBlank())
        assertTrue(result.mergedSummary!!.contains("另有 3 项"))
    }

    @Test
    fun `budget zero limit falls back to one and merges all`() {
        val items = (0 until 3).map { i ->
            DenyItem(PermKind.LOCATION, "定位降级 $i")
        }
        val result = DenyBudget(limit = 0).admit(items)
        assertTrue(result.kept.isEmpty())
        assertEquals(3, result.mergedCount)
        assertNotNull(result.mergedSummary)
    }
}
