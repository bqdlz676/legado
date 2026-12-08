package io.legado.app.core.host.spineblank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spineblank2 书脊三空态纯 JVM 单测。
 *
 * 判据回源 W783：书名为空落空态、书脊过窄落降级态、字号过大落失败态；
 * 各给固定文案键与建议，优先级书名 > 窄脊 > 字号。
 */
class Spineblank2HostTest {

    private fun assess(title: String, width: Int, font: Int): Spineblank2Host {
        val host = Spineblank2Host()
        host.accept(Spineblank2Event.Assess(title, width, font, 1_700_000_000_000L))
        return host
    }

    // 正例 · 三项齐备：就绪态，文案键 ready，建议为空串。
    @Test
    fun `valid inputs land ready`() {
        val host = assess("红楼梦", 36, 18)
        val outcome = host.state().outcome
        assertEquals(Spineblank2Stage.Ready, host.stage())
        assertEquals("spine.blank2.ready", outcome.copyKey)
        assertEquals("", outcome.suggestion)
        assertEquals(3, outcome.titleLength)
        assertEquals(1, host.stats().ready)
    }

    // 空态 · 书名为空：落空态，文案键 title，建议指向补录书名。
    @Test
    fun `empty title lands empty with copy key`() {
        val host = assess("", 36, 18)
        val outcome = host.state().outcome
        assertEquals(Spineblank2Stage.Empty, host.stage())
        assertEquals("spine.blank2.title", outcome.copyKey)
        assertTrue(outcome.suggestion.contains("补录"))
        assertEquals(1, host.stats().empty)
    }

    // 空态 · 书名全空白同样落空态。
    @Test
    fun `blank title lands empty`() {
        val host = assess("   ", 36, 18)
        assertEquals(Spineblank2Stage.Empty, host.stage())
        assertEquals("spine.blank2.title", host.state().outcome.copyKey)
    }

    // 降级 · 书脊过窄：落降级态，文案键 narrow，建议指向横排或收窄字距。
    @Test
    fun `narrow spine lands degraded with copy key`() {
        val host = assess("红楼梦", 12, 18)
        val outcome = host.state().outcome
        assertEquals(Spineblank2Stage.Degraded, host.stage())
        assertEquals("spine.blank2.narrow", outcome.copyKey)
        assertTrue(outcome.suggestion.contains("横排"))
        assertEquals(1, host.stats().degraded)
    }

    // 边界 · 书脊宽 23 仍不足；24 恰好达标。
    @Test
    fun `spine width boundary at twenty four`() {
        val narrow = assess("红楼梦", 23, 18)
        assertEquals(Spineblank2Stage.Degraded, narrow.stage())
        val fit = assess("红楼梦", 24, 18)
        assertEquals(Spineblank2Stage.Ready, fit.stage())
    }

    // 降级 · 书脊宽为零同样按窄脊落降级态。
    @Test
    fun `zero width treated as narrow`() {
        val host = assess("红楼梦", 0, 18)
        assertEquals(Spineblank2Stage.Degraded, host.stage())
        assertEquals("spine.blank2.narrow", host.state().outcome.copyKey)
    }

    // 失败 · 字号过大：落失败态，文案键 font，建议下调字号。
    @Test
    fun `oversize font lands failed with copy key`() {
        val host = assess("红楼梦", 36, 41)
        val outcome = host.state().outcome
        assertEquals(Spineblank2Stage.Failed, host.stage())
        assertEquals("spine.blank2.font", outcome.copyKey)
        assertTrue(outcome.suggestion.contains("字号"))
        assertEquals(1, host.stats().failed)
    }

    // 边界 · 字号 40 恰好达标；41 越界失败。
    @Test
    fun `font size boundary at forty`() {
        val fit = assess("红楼梦", 36, 40)
        assertEquals(Spineblank2Stage.Ready, fit.stage())
        val over = assess("红楼梦", 36, 41)
        assertEquals(Spineblank2Stage.Failed, over.stage())
    }

    // 失败 · 字号为零同样落失败态。
    @Test
    fun `zero font lands failed`() {
        val host = assess("红楼梦", 36, 0)
        assertEquals(Spineblank2Stage.Failed, host.stage())
        assertEquals("spine.blank2.font", host.state().outcome.copyKey)
    }

    // 优先级 · 空书名优先于窄脊：空态先于降级态。
    @Test
    fun `empty title outranks narrow spine`() {
        val host = assess("", 12, 18)
        assertEquals(Spineblank2Stage.Empty, host.stage())
        assertEquals("spine.blank2.title", host.state().outcome.copyKey)
    }

    // 优先级 · 窄脊优先于字号过大：降级态先于失败态。
    @Test
    fun `narrow spine outranks oversize font`() {
        val host = assess("红楼梦", 12, 41)
        assertEquals(Spineblank2Stage.Degraded, host.stage())
        assertEquals("spine.blank2.narrow", host.state().outcome.copyKey)
    }

    // 对账 · 快照记录送检宽度与字号原值。
    @Test
    fun `state records raw width and font`() {
        val state = assess("山海", 30, 16).state()
        assertEquals(30, state.outcome.spineWidth)
        assertEquals(16, state.outcome.fontSize)
    }

    // 正例 · Reset 清空裁决回就绪空壳；累计事件统计不清零。
    @Test
    fun `reset clears verdict while stats retained`() {
        val host = assess("", 12, 41)
        host.accept(Spineblank2Event.Reset)
        assertEquals(Spineblank2Stage.Ready, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 兜底 · 就绪建议为空串；空态、降级、失败建议均非空。
    @Test
    fun `suggestions never null across stages`() {
        val ready = assess("红", 36, 18).state().outcome.suggestion
        val empty = assess("", 36, 18).state().outcome.suggestion
        val narrow = assess("红", 12, 18).state().outcome.suggestion
        val font = assess("红", 36, 41).state().outcome.suggestion
        assertEquals("", ready)
        assertTrue(empty.isNotEmpty())
        assertTrue(narrow.isNotEmpty())
        assertTrue(font.isNotEmpty())
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = assess("红楼梦", 36, 18)
        val stats = host.stats()
        assertTrue(stats.snapshot().containsKey("degraded"))
        assertTrue(stats.snapshot().containsKey("failed"))
        assertTrue(Spineblank2Stats.Empty !== stats)
        assertEquals(0, Spineblank2Stats.Empty.snapshot()["empty"])
    }

    // 空态 · 书名长度在空态快照中记零。
    @Test
    fun `empty outcome records zero title length`() {
        val outcome = assess("   ", 36, 18).state().outcome
        assertEquals(0, outcome.titleLength)
    }
}
