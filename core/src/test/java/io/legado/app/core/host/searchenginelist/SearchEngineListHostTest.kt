package io.legado.app.core.host.searchenginelist

import io.legado.app.core.host.searchenginelist.EngineEvent
import io.legado.app.core.host.searchenginelist.EngineHostState
import io.legado.app.core.host.searchenginelist.EngineItem
import io.legado.app.core.host.searchenginelist.EngineMark
import io.legado.app.core.host.searchenginelist.EngineResult
import io.legado.app.core.host.searchenginelist.EngineStage
import io.legado.app.core.host.searchenginelist.EngineState
import io.legado.app.core.host.searchenginelist.SearchEngineListHost
import io.legado.app.core.host.searchenginelist.SearchEngineListStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * searchenginelist 引擎列表状态机纯 JVM 单测。
 *
 * 判据回源派单 W-409 包 C：全禁用拒绝选中、禁用态拒绝选中、序号冲突按 id
 * 字典序稳定裁决、越界 id 拒绝、空白名 id 占位、四态显式、复位与幂等。断言按
 * 列表 / 计数全等比对，改坏即红，不做子串放宽。
 */
class SearchEngineListHostTest {

    private fun host(): SearchEngineListHost = SearchEngineListHost()

    private fun stateOf(result: EngineResult): EngineState = when (result.state) {
        is EngineHostState.Ready -> result.state.snapshot
        is EngineHostState.Degraded -> result.state.snapshot
        is EngineHostState.Empty -> result.state.snapshot
        is EngineHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun engine(
        id: String,
        name: String,
        enabled: Boolean = true,
        order: Int = 0,
    ): EngineItem = EngineItem(id, name, enabled, order)

    // 判据②：排序按 order 升序；序号冲突按 id 字典序稳定裁决，计 stabled。
    @Test
    fun `orders by order then id lexically on tie`() {
        val h = host()
        val result = h.accept(
            EngineEvent.DataReady(
                listOf(
                    engine("e3", "三", order = 3),
                    engine("e1", "一", order = 1),
                    engine("e2", "二", order = 1),
                ),
            ),
        )
        assertEquals(listOf("e1", "e2", "e3"), stateOf(result).engines.map { it.id })
        assertEquals(1L, h.stats().stabled)
    }

    // 判据⑤：展示名空白用 id 占位，计 fallback，落 Degraded。
    @Test
    fun `blank name falls back to id`() {
        val h = host()
        val result = h.accept(
            EngineEvent.DataReady(listOf(engine("g1", ""), engine("g2", "谷歌"))),
        )
        val state = stateOf(result)
        assertEquals("g1", state.engines.first { it.id == "g1" }.name)
        assertEquals(1L, h.stats().fallback)
        assertTrue(result.state is EngineHostState.Degraded)
    }

    // 判据④：选中禁用态引擎被拒，currentId 不动。
    @Test
    fun `select disabled engine is rejected`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一", enabled = false))))
        val result = h.accept(EngineEvent.Select("e1"))
        assertEquals(EngineMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertNull(stateOf(result).currentId)
        assertEquals(1L, h.stats().rejected)
    }

    // 判据①：全部引擎禁用时 Select 被拒。
    @Test
    fun `select rejected when all engines disabled`() {
        val h = host()
        h.accept(
            EngineEvent.DataReady(
                listOf(
                    engine("e1", "一", enabled = false),
                    engine("e2", "二", enabled = false),
                ),
            ),
        )
        val result = h.accept(EngineEvent.Select("e2"))
        assertEquals(EngineMark.INVALID, result.mark)
        assertEquals(1L, h.stats().rejected)
        assertNull(stateOf(result).currentId)
    }

    // 判据③：Reorder 到不存在的 id 被拒，计 invalid + rejected。
    @Test
    fun `reorder unknown id is rejected`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一"))))
        val result = h.accept(EngineEvent.Reorder("ghost", 2))
        assertEquals(EngineMark.INVALID, result.mark)
        assertEquals(1L, h.stats().invalid)
        assertEquals(1L, h.stats().rejected)
    }

    // 判据③边界：SetEnabled 引用不存在引擎被拒。
    @Test
    fun `set enabled unknown id is rejected`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一"))))
        val result = h.accept(EngineEvent.SetEnabled("ghost", true))
        assertEquals(EngineMark.INVALID, result.mark)
        assertEquals(1L, h.stats().invalid)
        assertEquals(1L, h.stats().rejected)
    }

    // 判据④：选中启用引擎成功，currentId 落定。
    @Test
    fun `select enabled engine succeeds`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一", order = 1), engine("e2", "二", order = 2))))
        val result = h.accept(EngineEvent.Select("e2"))
        assertEquals(EngineMark.OK, result.mark)
        assertEquals("e2", stateOf(result).currentId)
        assertTrue(result.state is EngineHostState.Ready)
    }

    // 判据边界：禁用当前引擎后 currentId 清空。
    @Test
    fun `disable current engine clears current selection`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一"), engine("e2", "二"))))
        h.accept(EngineEvent.Select("e1"))
        val result = h.accept(EngineEvent.SetEnabled("e1", false))
        assertNull(stateOf(result).currentId)
    }

    // 判据③：Reorder 存在引擎更新序号并重排。
    @Test
    fun `reorder existing engine updates order and re sorts`() {
        val h = host()
        h.accept(
            EngineEvent.DataReady(
                listOf(engine("e1", "一", order = 3), engine("e2", "二", order = 1)),
            ),
        )
        val result = h.accept(EngineEvent.Reorder("e1", 0))
        assertEquals(listOf("e1", "e2"), stateOf(result).engines.map { it.id })
    }

    // 判据⑥：空 DataReady 落 Empty 态。
    @Test
    fun `empty data ready yields empty state`() {
        val h = host()
        val result = h.accept(EngineEvent.DataReady(emptyList()))
        assertTrue(result.state is EngineHostState.Empty)
        assertTrue(stateOf(result).engines.isEmpty())
        assertNull(stateOf(result).currentId)
    }

    // 判据：Reset 回到空列表初始态；累计统计不清零。
    @Test
    fun `reset restores empty list and keeps stats`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一"))))
        h.accept(EngineEvent.Select("e1"))
        h.accept(EngineEvent.Reorder("ghost", 5))
        h.accept(EngineEvent.Reset)
        assertTrue(h.state() is EngineHostState.Empty)
        assertTrue(stateOf(h.accept(EngineEvent.DataReady(emptyList()))).engines.isEmpty())
        assertTrue(h.stats().events >= 3)
        assertEquals(1L, h.stats().invalid)
    }

    // 判据②：同序号两条，字典序稳定确定（b 与 a 同序号 → a 在前）。
    @Test
    fun `same order tie broken by id lexical`() {
        val h = host()
        val result = h.accept(
            EngineEvent.DataReady(listOf(engine("b", "乙", order = 2), engine("a", "甲", order = 2))),
        )
        assertEquals(listOf("a", "b"), stateOf(result).engines.map { it.id })
    }

    // 判据⑥：有兜底 / 冲突落 Degraded；干净数据落 Ready。
    @Test
    fun `degraded with fallback or tie and ready otherwise`() {
        val degraded = host()
        degraded.accept(EngineEvent.DataReady(listOf(engine("x", ""), engine("y", "二"))))
        assertTrue(degraded.state() is EngineHostState.Degraded)
        val ready = host()
        ready.accept(EngineEvent.DataReady(listOf(engine("x", "一", order = 1), engine("y", "二", order = 2))))
        assertTrue(ready.state() is EngineHostState.Ready)
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一"))))
        h.accept(EngineEvent.Select("ghost"))
        val stats: SearchEngineListStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "invalid", "stabled", "fallback"),
            stats.snapshot().keys,
        )
        assertFalse(SearchEngineListStats.Empty === stats)
        assertEquals(0, SearchEngineListStats.Empty.snapshot()["fallback"])
    }

    // 主路径：空清单 stage 为 Empty，干净数据上报后 stage 转 Ready。
    @Test
    fun `stage starts empty and turns ready on clean data`() {
        val h = host()
        assertEquals(EngineStage.Empty, h.stage())
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一"))))
        assertEquals(EngineStage.Ready, h.stage())
    }

    // 边界：存在引擎禁用后再启用，启用态随开关翻转。
    @Test
    fun `existing engine enabled flag flips on toggle`() {
        val h = host()
        h.accept(EngineEvent.DataReady(listOf(engine("e1", "一"))))
        val off = h.accept(EngineEvent.SetEnabled("e1", false))
        assertFalse(stateOf(off).engines.first().enabled)
        val on = h.accept(EngineEvent.SetEnabled("e1", true))
        assertTrue(stateOf(on).engines.first().enabled)
    }
}
