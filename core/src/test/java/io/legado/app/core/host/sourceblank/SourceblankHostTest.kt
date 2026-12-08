package io.legado.app.core.host.sourceblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourceblank 书源空态纯 JVM 单测。
 *
 * 判据回源派单：无书源 / 全停用 / 全失效三种场景给文案键与建议；
 * 正常态无空态；自定义建议优先、全空回退内置；四态显式。断言取具体键与建议。
 */
class SourceblankHostTest {

    private fun brief(id: String, enabled: Boolean, healthy: Boolean) =
        SourceBrief(id, enabled, healthy)

    private fun evaluate(
        briefs: List<SourceBrief>,
        custom: List<String> = emptyList(),
        host: SourceblankHost = SourceblankHost(),
    ): BlankResult = host.accept(BlankEvent.Evaluate(briefs, custom))

    private fun snapshotOf(result: BlankResult): BlankSnapshot = when (result.state) {
        is BlankHostState.Ready -> result.state.snapshot
        is BlankHostState.Degraded -> result.state.snapshot
        is BlankHostState.Empty -> result.state.snapshot
        is BlankHostState.Failed -> result.state.snapshot
    }

    // 判据 1 · 无书源：Empty 态，文案键 no_source，内置两条建议。
    @Test
    fun `no source yields empty state with copy key`() {
        val result = evaluate(emptyList())
        assertTrue(result.state is BlankHostState.Empty)
        val snapshot = snapshotOf(result)
        assertEquals(BlankKind.NoSource, snapshot.kind)
        assertEquals("source.blank.no_source", snapshot.copyKey)
        assertEquals(listOf("导入本地书源", "从网络订阅书源"), snapshot.suggestions)
    }

    // 判据 1 · 全停用：Degraded 态，文案键 all_disabled。
    @Test
    fun `all disabled yields degraded state`() {
        val result = evaluate(listOf(brief("a", enabled = false, healthy = false)))
        assertTrue(result.state is BlankHostState.Degraded)
        assertEquals(BlankKind.AllDisabled, snapshotOf(result).kind)
        assertEquals("source.blank.all_disabled", snapshotOf(result).copyKey)
    }

    // 判据 1 · 启用但全失效：Failed 态，文案键 all_failed。
    @Test
    fun `all failed yields failed state`() {
        val result = evaluate(listOf(brief("a", enabled = true, healthy = false)))
        assertTrue(result.state is BlankHostState.Failed)
        assertEquals(BlankKind.AllFailed, snapshotOf(result).kind)
        assertEquals("source.blank.all_failed", snapshotOf(result).copyKey)
    }

    // 判据 1 · 存在健康可用书源：Ready 正常态，文案键为空。
    @Test
    fun `healthy source yields ready normal state`() {
        val result = evaluate(listOf(brief("a", enabled = true, healthy = true)))
        assertTrue(result.state is BlankHostState.Ready)
        assertEquals(BlankKind.Normal, snapshotOf(result).kind)
        assertEquals("", snapshotOf(result).copyKey)
    }

    // 判据 2 · 自定义建议非空时覆盖内置，标记 CUSTOM。
    @Test
    fun `custom suggestions override builtin`() {
        val result = evaluate(
            emptyList(),
            custom = listOf("自定义建议一", "自定义建议二"),
        )
        assertEquals(BlankMark.CUSTOM, result.mark)
        assertEquals(listOf("自定义建议一", "自定义建议二"), snapshotOf(result).suggestions)
    }

    // 判据 2 · 自定义建议逐项去空白后全空，回退内置，标记 FALLBACK。
    @Test
    fun `blank custom falls back to builtin`() {
        val host = SourceblankHost()
        val result = evaluate(emptyList(), custom = listOf("   ", "　"), host)
        assertEquals(BlankMark.FALLBACK, result.mark)
        assertEquals(listOf("导入本地书源", "从网络订阅书源"), snapshotOf(result).suggestions)
        assertTrue(host.stats().fallback >= 1)
    }

    // 判据 4 · 标识空白记非法条目剔除；其余条目照常判定。
    @Test
    fun `blank id is invalid and skipped`() {
        val host = SourceblankHost()
        val result = evaluate(
            listOf(
                brief("", enabled = true, healthy = true),
                brief("ok", enabled = true, healthy = true),
            ),
            host = host,
        )
        assertTrue(result.state is BlankHostState.Ready)
        assertTrue(host.stats().invalid >= 1)
    }

    // 判据 4 · 条目全部非法时落 NoSource 空态。
    @Test
    fun `all invalid yields no source`() {
        val result = evaluate(listOf(brief("", enabled = false, healthy = false)))
        assertTrue(result.state is BlankHostState.Empty)
        assertEquals(BlankKind.NoSource, snapshotOf(result).kind)
    }

    // 判据 1 · 三种空态文案键各自稳定，不随建议项变化。
    @Test
    fun `copy keys are stable per kind`() {
        val noSource = evaluate(emptyList())
        val allDisabled = evaluate(listOf(brief("a", false, false)))
        val allFailed = evaluate(listOf(brief("a", true, false)))
        assertEquals("source.blank.no_source", snapshotOf(noSource).copyKey)
        assertEquals("source.blank.all_disabled", snapshotOf(allDisabled).copyKey)
        assertEquals("source.blank.all_failed", snapshotOf(allFailed).copyKey)
    }

    // 判据 3 · 建议项数量夹到构造上限。
    @Test
    fun `suggestions are capped by limit`() {
        val host = SourceblankHost(maxSuggestions = 2)
        val result = evaluate(
            emptyList(),
            custom = listOf("甲", "乙", "丙", "丁"),
            host,
        )
        assertEquals(listOf("甲", "乙"), snapshotOf(result).suggestions)
    }

    // 判据 6 · Reset 回到未初始化空基线。
    @Test
    fun `reset returns to empty baseline`() {
        val host = SourceblankHost()
        evaluate(listOf(brief("a", false, false)), host = host)
        val reset = host.accept(BlankEvent.Reset)
        assertTrue(reset.state is BlankHostState.Empty)
        assertEquals("", snapshotOf(reset).copyKey)
    }

    // 判据 6 · DataMissing 进入 Failed 态；后续 Evaluate 被驳回。
    @Test
    fun `failed state guards later events`() {
        val host = SourceblankHost()
        host.accept(BlankEvent.DataMissing("空态数据缺失"))
        val guarded = host.accept(BlankEvent.Evaluate(emptyList(), emptyList()))
        assertTrue(guarded.state is BlankHostState.Failed)
        // Failed 守卫回执 reason 为固定拦截文案（Host.kt:77-80「数据缺失态，事件被驳回」），不回带首次 DataMissing 的首因；mark INVALID 保留。
        assertEquals("数据缺失态，事件被驳回", guarded.reason)
        assertEquals(BlankMark.INVALID, guarded.mark)
    }

    // 对账：Empty 基线与实测快照不同对象；快照键名固定。
    @Test
    fun `stats baseline distinct and snapshot keys fixed`() {
        val host = SourceblankHost()
        evaluate(listOf(brief("a", true, true)), host = host)
        assertFalse(SourceblankStats.Empty === host.stats())
        assertEquals(0, SourceblankStats.Empty.snapshot()["invalid"])
        assertEquals(setOf("events", "custom", "fallback", "invalid", "degraded"), host.stats().snapshot().keys)
    }

    // 主路径：建议上限 1 为下限等号合法，三条自定义建议只留首条。
    @Test
    fun `suggestion limit one lower bound keeps first`() {
        val host = SourceblankHost(maxSuggestions = 1)
        val result = evaluate(
            emptyList(),
            custom = listOf("甲", "乙", "丙"),
            host,
        )
        assertEquals(listOf("甲"), snapshotOf(result).suggestions)
    }

    // 边界：建议上限 8 为上限等号合法，八条自定义建议全部保留不截断。
    @Test
    fun `suggestion limit eight upper bound keeps all`() {
        val host = SourceblankHost(maxSuggestions = 8)
        val custom = listOf("一", "二", "三", "四", "五", "六", "七", "八")
        val result = evaluate(emptyList(), custom = custom, host)
        assertEquals(8, snapshotOf(result).suggestions.size)
    }
}
