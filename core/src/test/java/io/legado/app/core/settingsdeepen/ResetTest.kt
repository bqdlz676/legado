package io.legado.app.core.settingsdeepen

import io.legado.app.core.settings.items.model.SettingItem
import io.legado.app.core.settings.items.model.SettingKey
import io.legado.app.core.settings.items.model.SettingType
import io.legado.app.core.settings.items.model.SettingValue
import io.legado.app.core.settingsdeepen.reset.ResetCounters
import io.legado.app.core.settingsdeepen.reset.ResetEngine
import io.legado.app.core.settingsdeepen.reset.ResetRequest
import io.legado.app.core.settingsdeepen.reset.ResetScope
import io.legado.app.core.settingsdeepen.reset.ResetTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settingsdeepen/reset 单测（纯 JVM，只用 org.junit）。
 * 覆盖：口径校验、全量 / 分类 / 显式选键、白名单保留、未知键跳过、按分类计数、
 * 落地回默认且不改原表、留痕三类条数、空表基线。
 */
class ResetTest {

    private fun bool(path: String, current: Boolean, default: Boolean, overridden: Boolean): SettingItem {
        val group = path.substringBefore('.')
        val name = path.substringAfter('.')
        return SettingItem(
            key = SettingKey(group, name, SettingType.BOOLEAN),
            current = SettingValue.BoolValue(current),
            default = SettingValue.BoolValue(default),
            overridden = overridden,
        )
    }

    private fun items(vararg pairs: Pair<String, SettingItem>): Map<String, SettingItem> =
        pairs.associate { it.first to it.second }

    // ---- 请求校验 ----

    @Test
    fun `CATEGORY 缺分类名构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            ResetRequest(ResetScope.CATEGORY, category = "  ", whitelist = emptySet(), explicitKeys = emptySet())
        }
    }

    @Test
    fun `白名单判定与显式收窄标记`() {
        val request = ResetRequest.all(whitelist = setOf("reader.keep"))
        assertTrue(request.isWhitelisted("reader.keep"))
        assertFalse(request.isWhitelisted("reader.drop"))
        assertFalse(request.hasExplicitTargets())
    }

    // ---- 选键与落地 ----

    @Test
    fun `ALL 口径全量重置回默认`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
            "reader.b" to bool("reader.b", current = true, default = false, overridden = true),
        )
        val report = ResetEngine.run(ResetRequest.all(), table, mapOf("reader.a" to "reader", "reader.b" to "reader"), nowMs = 100)
        assertEquals(2, report.plan.resetKeys.size)
        assertFalse(report.items.getValue("reader.a").overridden)
        assertFalse(report.items.getValue("reader.b").overridden)
        assertEquals(SettingValue.BoolValue(false), report.items.getValue("reader.a").current)
    }

    @Test
    fun `白名单键保留现值与已改标记`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
            "reader.keep" to bool("reader.keep", current = true, default = false, overridden = true),
        )
        val report = ResetEngine.run(
            ResetRequest.all(whitelist = setOf("reader.keep")),
            table,
            mapOf("reader.a" to "reader", "reader.keep" to "reader"),
            nowMs = 100,
        )
        assertEquals(listOf("reader.a"), report.plan.resetKeys)
        assertEquals(listOf("reader.keep"), report.plan.keptWhitelist)
        assertTrue(report.items.getValue("reader.keep").overridden)
        assertTrue(report.items.getValue("reader.keep").current == SettingValue.BoolValue(true))
    }

    @Test
    fun `CATEGORY 只重置命中分类`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
            "display.b" to bool("display.b", current = true, default = false, overridden = true),
        )
        val report = ResetEngine.run(
            ResetRequest.category("reader"),
            table,
            mapOf("reader.a" to "reader", "display.b" to "display"),
            nowMs = 100,
        )
        assertEquals(listOf("reader.a"), report.plan.resetKeys)
        assertTrue(report.items.getValue("display.b").overridden)
    }

    @Test
    fun `显式目标键收窄重置范围`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
            "reader.b" to bool("reader.b", current = true, default = false, overridden = true),
        )
        val request = ResetRequest(
            scope = ResetScope.ALL,
            category = null,
            whitelist = emptySet(),
            explicitKeys = setOf("reader.b"),
        )
        val report = ResetEngine.run(request, table, emptyMap(), nowMs = 100)
        assertEquals(listOf("reader.b"), report.plan.resetKeys)
        assertTrue(report.items.getValue("reader.a").overridden)
    }

    @Test
    fun `未知显式键跳过并留痕不捏造项`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
        )
        val request = ResetRequest(
            scope = ResetScope.ALL,
            category = null,
            whitelist = emptySet(),
            explicitKeys = setOf("reader.a", "reader.missing"),
        )
        val report = ResetEngine.run(request, table, emptyMap(), nowMs = 100)
        assertEquals(listOf("reader.missing"), report.plan.skippedUnknown)
        assertEquals(1, report.plan.skippedUnknown.size)
        assertNotNull(report.items["reader.a"])
        assertFalse(report.items.containsKey("reader.missing"))
    }

    // ---- 计数与留痕 ----

    @Test
    fun `计数按分类归集且总数对齐`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
            "reader.b" to bool("reader.b", current = true, default = false, overridden = true),
            "display.c" to bool("display.c", current = true, default = false, overridden = true),
        )
        val report = ResetEngine.run(
            ResetRequest.all(),
            table,
            mapOf("reader.a" to "reader", "reader.b" to "reader", "display.c" to "display"),
            nowMs = 100,
        )
        assertEquals(2, report.counters.countOf("reader"))
        assertEquals(1, report.counters.countOf("display"))
        assertEquals(3, report.counters.total)
    }

    @Test
    fun `缺分类项归入未归类桶`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
        )
        val report = ResetEngine.run(ResetRequest.all(), table, emptyMap(), nowMs = 100)
        assertEquals(1, report.counters.countOf(ResetCounters.UNCLASSIFIED))
        assertEquals(1, report.counters.total)
    }

    @Test
    fun `留痕三类条数与计划一致`() {
        val table = items(
            "reader.a" to bool("reader.a", current = true, default = false, overridden = true),
            "reader.keep" to bool("reader.keep", current = true, default = false, overridden = true),
        )
        val report = ResetEngine.run(
            ResetRequest.all(whitelist = setOf("reader.keep")),
            table,
            mapOf("reader.a" to "reader"),
            nowMs = 100,
        )
        val resetTraces = report.plan.traces.filterIsInstance<ResetTrace.ResetToDefault>()
        val keepTraces = report.plan.traces.filterIsInstance<ResetTrace.KeptWhitelist>()
        assertEquals(1, resetTraces.size)
        assertEquals(1, keepTraces.size)
        assertEquals(2, report.plan.traces.size)
    }

    @Test
    fun `落地不改动原项表`() {
        val original = bool("reader.a", current = true, default = false, overridden = true)
        val table = items("reader.a" to original)
        ResetEngine.run(ResetRequest.all(), table, emptyMap(), nowMs = 100)
        assertTrue(original.overridden)
        assertEquals(SettingValue.BoolValue(true), original.current)
    }

    @Test
    fun `空表运行出空计划与零计数`() {
        val report = ResetEngine.run(ResetRequest.all(), emptyMap(), emptyMap(), nowMs = 100)
        assertTrue(report.plan.resetKeys.isEmpty())
        assertTrue(report.plan.traces.isEmpty())
        assertEquals(0, report.counters.total)
        assertEquals(100, report.counters.recordedAtMs)
    }
}
