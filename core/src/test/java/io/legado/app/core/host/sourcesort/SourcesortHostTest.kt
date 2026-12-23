package io.legado.app.core.host.sourcesort

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourcesort 三因子加权排序纯 JVM 单测。
 *
 * 判据回源派单：可用性 / 耗时 / 启用三因子折算 0..100 分后加权降序；
 * 缺失耗时排末尾；越界可用性钳制；空白标识剔除；四态显式。断言取具体名次与分值。
 */
class SourcesortHostTest {

    private fun source(id: String, available: Int, latencyMs: Long, enabled: Boolean) =
        SortableSource(id, available, latencyMs, enabled)

    private fun hostWith(sources: List<SortableSource>): SourcesortHost {
        val host = SourcesortHost()
        host.accept(SortEvent.DataReady(sources))
        return host
    }

    private fun ordered(result: SortResult): List<RankedSource> = when (result.state) {
        is SortHostState.Ready -> result.state.ordered
        is SortHostState.Degraded -> result.state.ordered
        is SortHostState.Empty -> result.state.ordered
        is SortHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun ids(result: SortResult): List<String> = ordered(result).map { it.id }

    // 判据 1 · 三因子加权：高可用 + 低耗时 + 启用者居首。
    @Test
    fun `weighted order ranks best source first`() {
        val sources = listOf(
            source("a", 90, 100, enabled = true),
            source("b", 70, 50, enabled = true),
            source("c", 80, 300, enabled = false),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        assertEquals(listOf("a", "b", "c"), ids(result))
        val top = ordered(result).first()
        assertEquals(92, top.breakdown.total)
        assertEquals(90, top.breakdown.availabilityScore)
        assertEquals(90, top.breakdown.latencyScore)
        assertEquals(100, top.breakdown.enabledScore)
    }

    // 判据 1 · 可用性因子：同耗时同启用时，可用性高者在前。
    @Test
    fun `availability factor breaks tie upward`() {
        val sources = listOf(
            source("low", 60, 200, enabled = true),
            source("high", 95, 200, enabled = true),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        assertEquals(listOf("high", "low"), ids(result))
    }

    // 判据 1 · 耗时因子：可用性与启用相同时，耗时低者在前。
    @Test
    fun `latency factor favors faster source`() {
        val sources = listOf(
            source("slow", 50, 500, enabled = true),
            source("fast", 50, 0, enabled = true),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        assertEquals(listOf("fast", "slow"), ids(result))
        assertEquals(100, ordered(result).first().breakdown.latencyScore)
        assertEquals(50, ordered(result).last().breakdown.latencyScore)
    }

    // 判据 1 · 启用因子：同可用性同耗时，停用条目排在启用条目之后。
    @Test
    fun `disabled source loses enabled factor`() {
        val sources = listOf(
            source("off", 80, 200, enabled = false),
            source("on", 80, 200, enabled = true),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        assertEquals(listOf("on", "off"), ids(result))
        assertEquals(0, ordered(result).last().breakdown.enabledScore)
    }

    // 判据 2 · 等值条目保持输入次序，排序稳定。
    @Test
    fun `equal sources keep input order`() {
        val sources = listOf(
            source("a", 70, 200, enabled = true),
            source("b", 70, 200, enabled = true),
            source("c", 70, 200, enabled = true),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        assertEquals(listOf("a", "b", "c"), ids(result))
    }

    // 判据 3 · 耗时缺失记缺失排末尾，并计入 missing。
    @Test
    fun `missing latency goes last and counted`() {
        val sources = listOf(
            source("miss", 50, -1, enabled = true),
            source("ok", 50, 500, enabled = true),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        assertEquals(listOf("ok", "miss"), ids(result))
        val degraded = result.state as SortHostState.Degraded
        assertEquals(1, degraded.missing)
        assertEquals(0, ordered(result).last().breakdown.latencyScore)
    }

    // 判据 4 · 可用性越界钳到 [0,100]，不剔除，计入 clamped。
    @Test
    fun `out of range availability is clamped and counted`() {
        val sources = listOf(
            source("high", 150, 100, enabled = true),
            source("low", -20, 100, enabled = true),
            source("mid", 60, 100, enabled = true),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        val degraded = result.state as SortHostState.Degraded
        assertEquals(2, degraded.clamped)
        assertEquals(100, ordered(result).first { it.id == "high" }.breakdown.availabilityScore)
        assertEquals(0, ordered(result).first { it.id == "low" }.breakdown.availabilityScore)
    }

    // 判据 5 · 标识空白记非法条目，剔除并计入 invalid。
    @Test
    fun `blank id is invalid and dropped`() {
        val sources = listOf(
            source("", 80, 100, enabled = true),
            source("ok", 70, 100, enabled = true),
        )
        val result = hostWith(sources).accept(SortEvent.DataReady(sources))
        assertEquals(listOf("ok"), ids(result))
        val degraded = result.state as SortHostState.Degraded
        assertEquals(1, degraded.invalid)
    }

    // 判据 6 · 空列表进入 Empty 态，列表为空而非 null。
    @Test
    fun `empty list yields empty state`() {
        val result = hostWith(emptyList()).accept(SortEvent.DataReady(emptyList()))
        assertTrue(result.state is SortHostState.Empty)
        assertTrue(ordered(result).isEmpty())
    }

    // 判据 6 · DataMissing 进入 Failed 态并携带原因；后续事件被驳回。
    @Test
    fun `failed state guards later events`() {
        val host = SourcesortHost()
        host.accept(SortEvent.DataMissing("书源列表离线"))
        val guarded = host.accept(SortEvent.SetWeights(SortWeights(100, 0, 0)))
        assertTrue(guarded.state is SortHostState.Failed)
        assertEquals("书源列表离线", (guarded.state as SortHostState.Failed).reason)
        assertEquals(SortMark.INVALID, guarded.mark)
        assertTrue(host.stats().rejected >= 1)
    }

    // 判据 2 · 自定义权重：可用性权重拉满后，次序只随可用性变化。
    @Test
    fun `custom weights reshape total score`() {
        val host = SourcesortHost()
        host.accept(
            SortEvent.DataReady(
                listOf(
                    source("a", 60, 900, enabled = false),
                    source("b", 90, 0, enabled = true),
                ),
            ),
        )
        val weighted = host.accept(SortEvent.SetWeights(SortWeights(100, 0, 0)))
        assertEquals(listOf("b", "a"), ids(weighted))
        assertEquals(90, ordered(weighted).first().breakdown.total)
    }

    // 判据 6 · Reset 清空列表并回默认权重。
    @Test
    fun `reset clears list and restores defaults`() {
        val host = hostWith(listOf(source("a", 80, 100, enabled = true)))
        host.accept(SortEvent.SetWeights(SortWeights(10, 20, 70)))
        val reset = host.accept(SortEvent.Reset)
        assertTrue(reset.state is SortHostState.Empty)
        assertTrue(ordered(reset).isEmpty())
    }

    // 对账：Empty 基线与实测快照不同对象；快照键名固定。
    @Test
    fun `stats baseline distinct and snapshot keys fixed`() {
        val host = hostWith(
            listOf(
                source("a", 80, 100, enabled = true),
                source("b", 80, -1, enabled = false),
            ),
        )
        assertFalse(SourcesortStats.Empty === host.stats())
        assertEquals(0, SourcesortStats.Empty.snapshot()["clamped"])
        assertEquals(1, host.stats().missing.toInt())
        assertEquals(setOf("events", "rejected", "invalid", "clamped", "missing", "degraded"), host.stats().snapshot().keys)
    }
}
