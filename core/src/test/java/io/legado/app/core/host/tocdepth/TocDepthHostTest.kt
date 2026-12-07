package io.legado.app.core.host.tocdepth

import io.legado.app.core.host.tocdepth.DepthEvent
import io.legado.app.core.host.tocdepth.DepthScheme
import io.legado.app.core.host.tocdepth.DepthStage
import io.legado.app.core.host.tocdepth.TocDepthHost
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 标题层级推断单测：编号方案、深度值与异常归约逐条断言具体值。
 */
class TocDepthHostTest {

    private fun host() = TocDepthHost()

    @Test
    fun `juan chinese numeral resolves depth zero`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("卷一")))
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(0, h.state.entries[0].depth)
        assertEquals(DepthScheme.JUAN_CN, h.state.entries[0].scheme)
    }

    @Test
    fun `zhang chinese numeral resolves depth one`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("第三章")))
        assertEquals(1, h.state.entries[0].depth)
        assertEquals(DepthScheme.ZHANG_CN, h.state.entries[0].scheme)
    }

    @Test
    fun `zhang arabic numeral resolves depth one`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("第12章")))
        assertEquals(1, h.state.entries[0].depth)
        assertEquals(DepthScheme.ZHANG_CN, h.state.entries[0].scheme)
    }

    @Test
    fun `dotted two segments resolve depth one`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("1.2")))
        assertEquals(1, h.state.entries[0].depth)
        assertEquals(DepthScheme.DOTTED, h.state.entries[0].scheme)
    }

    @Test
    fun `dotted three segments resolve depth two`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("2.3.4")))
        assertEquals(2, h.state.entries[0].depth)
        assertEquals(DepthScheme.DOTTED, h.state.entries[0].scheme)
    }

    @Test
    fun `cn dunhao numeral resolves depth one`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("一、 山居秋暝")))
        assertEquals(1, h.state.entries[0].depth)
        assertEquals(DepthScheme.CN_DUN, h.state.entries[0].scheme)
    }

    @Test
    fun `residual zhang numbering degrades as unknown`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("第章")))
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(-1, h.state.entries[0].depth)
        assertEquals(DepthScheme.UNKNOWN, h.state.entries[0].scheme)
        assertEquals(1, h.state.degradedTitles.size)
    }

    @Test
    fun `blank title counts invalid`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("   ")))
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(-1, h.state.entries[0].depth)
    }

    @Test
    fun `over deep dotted number fails as degraded`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("1.2.3.4")))
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(DepthScheme.UNKNOWN, h.state.entries[0].scheme)
        assertEquals(-1, h.state.entries[0].depth)
    }

    @Test
    fun `plain unnumbered title degrades`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("番外篇")))
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `analyze one appends entry to batch`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("卷一")))
        h.dispatch(DepthEvent.AnalyzeOne("第二章"))
        assertEquals(2, h.state.entries.size)
        assertEquals(DepthStage.Ready, h.stage)
    }

    @Test
    fun `empty title list settles empty`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(emptyList()))
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(0, h.state.entries.size)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(DepthEvent.DataMissing("titles offline", nowMs = 11L))
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals("titles offline", h.reason)
    }

    @Test
    fun `mixed ready and abnormal batch degrades`() {
        val h = host()
        h.dispatch(DepthEvent.Analyze(listOf("卷一", "怪异标题")))
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(0, h.state.entries[0].depth)
        assertEquals(-1, h.state.entries[1].depth)
        assertEquals(1, h.stats.degradedCount)
    }
}
