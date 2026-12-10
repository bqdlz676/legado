package io.legado.app.core.host.settingblank

import io.legado.app.core.host.settingblank.BlankAdvice
import io.legado.app.core.host.settingblank.BlankEvent
import io.legado.app.core.host.settingblank.BlankHostState
import io.legado.app.core.host.settingblank.BlankKind
import io.legado.app.core.host.settingblank.BlankMark
import io.legado.app.core.host.settingblank.BlankStage
import io.legado.app.core.host.settingblank.BlankState
import io.legado.app.core.host.settingblank.SettingblankHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settingblank 空态装配状态机纯 JVM 单测。
 *
 * 覆盖：无匹配 / 加载失败两类文案键、建议池透传、空池内置建议兜底、非法时刻拦截、
 * 失败回填、重试口径、不可重试拦截、关闭 / 复位、建议条数、两类文案键区分、统计口径。
 * 断言按列表与计数全等比对，改坏即红，不做子串放宽。
 */
class SettingblankHostTest {

    private fun host(): SettingblankHost = SettingblankHost()

    private fun snapState(state: BlankHostState): BlankState =
        when (state) {
            is BlankHostState.Ready -> state.snapshot
            is BlankHostState.Degraded -> state.snapshot
            is BlankHostState.Empty -> state.snapshot
            is BlankHostState.Failed -> state.snapshot
        }

    private fun snap(result: io.legado.app.core.host.settingblank.BlankResult): BlankState =
        snapState(result.state)

    private fun advice(key: String, label: String): BlankAdvice = BlankAdvice(key, label)

    // 正例①：无匹配装配 Ready，文案键固定且不可重试。
    @Test
    fun `no match assembles ready with fixed keys`() {
        val h = host()
        val result = h.accept(
            BlankEvent.Assess(BlankKind.NO_MATCH, listOf(advice("a", "建议甲")), 1000L),
        )
        assertEquals(BlankStage.Ready, h.stage())
        val panel = snap(result).panel
        assertEquals("blank.noMatch.title", panel.titleKey)
        assertEquals("blank.noMatch.body", panel.bodyKey)
        assertFalse(panel.retryable)
    }

    // 正例②：建议池按顺序透传到面板。
    @Test
    fun `advice pool passes through in order`() {
        val h = host()
        val result = h.accept(
            BlankEvent.Assess(
                BlankKind.NO_MATCH,
                listOf(advice("shelf", "回书架"), advice("source", "找书源")),
                1000L,
            ),
        )
        val labels = snap(result).panel.advice.map { it.label }
        assertEquals(listOf("回书架", "找书源"), labels)
    }

    // 正例③：加载失败装配可重试面板，文案键固定。
    @Test
    fun `load failed assembles retryable panel`() {
        val h = host()
        val result = h.accept(
            BlankEvent.Assess(BlankKind.LOAD_FAILED, listOf(advice("r", "重试")), 1000L),
        )
        val panel = snap(result).panel
        assertEquals("blank.loadFailed.title", panel.titleKey)
        assertEquals("blank.loadFailed.body", panel.bodyKey)
        assertTrue(panel.retryable)
    }

    // 边界④：无匹配建议池为空时，回退内置「试试书源」并落 Degraded。
    @Test
    fun `no match empty pool falls back to book source advice`() {
        val h = host()
        val result = h.accept(BlankEvent.Assess(BlankKind.NO_MATCH, emptyList(), 1000L))
        assertEquals(BlankStage.Degraded, h.stage())
        val panel = snap(result).panel
        assertEquals("openBookSource", panel.advice.first().actionKey)
        assertEquals("试试书源", panel.advice.first().label)
        val degraded = result.state as BlankHostState.Degraded
        assertEquals(listOf("openBookSource"), degraded.fallbackKeys)
    }

    // 边界⑤：加载失败建议池为空时，回退内置「重试」建议。
    @Test
    fun `load failed empty pool falls back to retry advice`() {
        val h = host()
        val result = h.accept(BlankEvent.Assess(BlankKind.LOAD_FAILED, emptyList(), 1000L))
        assertEquals(BlankStage.Degraded, h.stage())
        val panel = snap(result).panel
        assertEquals("retry", panel.advice.first().actionKey)
        assertEquals("重试", panel.advice.first().label)
    }

    // 非法⑥：判定时刻非正被拦截，状态不动。
    @Test
    fun `assess negative now is rejected`() {
        val h = host()
        val result = h.accept(BlankEvent.Assess(BlankKind.NO_MATCH, emptyList(), -1L))
        assertEquals(BlankMark.INVALID, result.mark)
        assertEquals("negativeNow", result.reasonCode)
        assertEquals(1, h.stats().snapshot()["rejected"])
    }

    // 正例⑦：失败回执进入 Failed，原因码原样携带。
    @Test
    fun `failure carries reason code`() {
        val h = host()
        val result = h.accept(BlankEvent.Failure("offline"))
        assertEquals(BlankStage.Failed, h.stage())
        val failed = result.state as BlankHostState.Failed
        assertEquals("offline", failed.reasonCode)
    }

    // 正例⑧：可重试面板点击重试，登记重试次数且面板类别不变。
    @Test
    fun `retry on retryable panel counts attempt`() {
        val h = host()
        h.accept(BlankEvent.Assess(BlankKind.LOAD_FAILED, emptyList(), 1000L))
        h.accept(BlankEvent.Retry)
        h.accept(BlankEvent.Retry)
        assertEquals(2, h.stats().snapshot()["retries"])
        assertEquals(BlankKind.LOAD_FAILED, snapState(h.state()).panel.kind)
    }

    // 非法⑨：不可重试面板点击重试被拦截。
    @Test
    fun `retry on non retryable panel is rejected`() {
        val h = host()
        h.accept(BlankEvent.Assess(BlankKind.NO_MATCH, emptyList(), 1000L))
        val result = h.accept(BlankEvent.Retry)
        assertEquals(BlankMark.INVALID, result.mark)
        assertEquals("notRetryable", result.reasonCode)
        assertEquals(1, h.stats().snapshot()["rejected"])
    }

    // 正例⑩：Dismiss 关闭空态回到未装配初始态。
    @Test
    fun `dismiss returns to empty`() {
        val h = host()
        h.accept(BlankEvent.Assess(BlankKind.LOAD_FAILED, emptyList(), 1000L))
        h.accept(BlankEvent.Dismiss)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("", snapState(h.state()).panel.titleKey)
    }

    // 正例⑪：Reset 从失败态回到未装配初始态。
    @Test
    fun `reset returns to empty after failure`() {
        val h = host()
        h.accept(BlankEvent.Failure("offline"))
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertTrue(snapState(h.state()).panel.advice.isEmpty())
    }

    // 边界⑫：面板建议条数与建议池条数一致。
    @Test
    fun `advice count matches pool size`() {
        val h = host()
        val result = h.accept(
            BlankEvent.Assess(
                BlankKind.NO_MATCH,
                listOf(advice("a", "甲"), advice("b", "乙"), advice("c", "丙")),
                1000L,
            ),
        )
        assertEquals(3, snap(result).adviceCount)
    }

    // 边界⑬：两类空态正文文案键互不相同。
    @Test
    fun `body keys differ between kinds`() {
        val h1 = host()
        h1.accept(BlankEvent.Assess(BlankKind.NO_MATCH, emptyList(), 1000L))
        val h2 = host()
        h2.accept(BlankEvent.Assess(BlankKind.LOAD_FAILED, emptyList(), 1000L))
        assertFalse(
            snapState(h1.state()).panel.bodyKey == snapState(h2.state()).panel.bodyKey,
        )
    }

    // 边界⑭：统计口径记录装配数、降级数、挂载建议数与重试入口数。
    @Test
    fun `stats snapshot records assembly and fallback counters`() {
        val h = host()
        h.accept(BlankEvent.Assess(BlankKind.NO_MATCH, listOf(advice("a", "甲")), 1000L))
        h.accept(BlankEvent.Assess(BlankKind.LOAD_FAILED, emptyList(), 1000L))
        val snap = h.stats().snapshot()
        assertEquals(2, snap["panelsAssembled"])
        assertEquals(1, snap["degradedPanels"])
        assertEquals(2, snap["adviceAttached"])
        assertEquals(1, snap["retryOffered"])
    }

    // 主路径：失败回执后再次正常判定，Failed 态可恢复为 Ready。
    @Test
    fun `failed state recovers on next assess`() {
        val h = host()
        h.accept(BlankEvent.Failure("offline"))
        h.accept(BlankEvent.Assess(BlankKind.NO_MATCH, listOf(advice("a", "甲")), 1000L))
        assertEquals(BlankStage.Ready, h.stage())
    }

    // 边界：判定时刻为 0 非负，不按非法时刻拦截。
    @Test
    fun `zero now ms passes guard`() {
        val h = host()
        val result = h.accept(BlankEvent.Assess(BlankKind.NO_MATCH, emptyList(), 0L))
        assertEquals(BlankMark.OK, result.mark)
        assertEquals(0, h.stats().snapshot()["rejected"])
    }
}
