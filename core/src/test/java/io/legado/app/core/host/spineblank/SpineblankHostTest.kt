package io.legado.app.core.host.spineblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spineblank 书架空态裁决纯 JVM 单测。
 *
 * 判据回源 W759：零本书 / 屏宽不足 / 弧半径非法三类各给文案键与建议，
 * 优先级空架 > 窄屏 > 半径非法，就绪建议为空串，复位清空、统计留存。
 */
class SpineblankHostTest {

    private fun assess(count: Int, width: Int, radius: Int): SpineblankHost {
        val host = SpineblankHost()
        host.accept(SpineblankEvent.Assess(count, width, radius, 1_700_000_000_000L))
        return host
    }

    // 正例 · 三项齐备：就绪态，文案键 ready，建议为空串。
    @Test
    fun `valid inputs land ready`() {
        val host = assess(12, 360, 300)
        val outcome = host.state().outcome
        assertEquals(SpineblankStage.Ready, host.stage())
        assertEquals("spine.blank.ready", outcome.copyKey)
        assertEquals("", outcome.suggestion)
        assertEquals(1, host.stats().ready)
    }

    // 空态 · 本数为零：落空架态，文案键 empty，建议指向导入书籍。
    @Test
    fun `zero books lands empty with copy key`() {
        val host = assess(0, 360, 300)
        val outcome = host.state().outcome
        assertEquals(SpineblankStage.Empty, host.stage())
        assertEquals("spine.blank.empty", outcome.copyKey)
        assertTrue(outcome.suggestion.contains("导入"))
        assertEquals(1, host.stats().empty)
    }

    // 空态 · 本数为负同样落空架态。
    @Test
    fun `negative books lands empty`() {
        val host = assess(-3, 360, 300)
        assertEquals(SpineblankStage.Empty, host.stage())
        assertEquals("spine.blank.empty", host.state().outcome.copyKey)
    }

    // 降级 · 屏宽不足：落降级态，文案键 narrow，建议指向旋转或收窄。
    @Test
    fun `narrow screen lands degraded with copy key`() {
        val host = assess(12, 12, 300)
        val outcome = host.state().outcome
        assertEquals(SpineblankStage.Degraded, host.stage())
        assertEquals("spine.blank.narrow", outcome.copyKey)
        assertTrue(outcome.suggestion.contains("旋转"))
        assertEquals(1, host.stats().narrow)
    }

    // 边界 · 屏宽 47 仍不足；48 恰好达标。
    @Test
    fun `screen width boundary at forty eight`() {
        val narrow = assess(12, 47, 300)
        assertEquals(SpineblankStage.Degraded, narrow.stage())
        val fit = assess(12, 48, 300)
        assertEquals(SpineblankStage.Ready, fit.stage())
    }

    // 失败 · 弧半径为零：落失败态，文案键 radius，建议退回平铺。
    @Test
    fun `zero radius lands failed with copy key`() {
        val host = assess(12, 360, 0)
        val outcome = host.state().outcome
        assertEquals(SpineblankStage.Failed, host.stage())
        assertEquals("spine.blank.radius", outcome.copyKey)
        assertTrue(outcome.suggestion.contains("平铺"))
        assertEquals(1, host.stats().invalidRadius)
    }

    // 失败 · 弧半径为负同样落失败态。
    @Test
    fun `negative radius lands failed`() {
        val host = assess(12, 360, -5)
        assertEquals(SpineblankStage.Failed, host.stage())
        assertEquals("spine.blank.radius", host.state().outcome.copyKey)
    }

    // 优先级 · 本数为零且半径非法：空架态优先于失败态。
    @Test
    fun `empty outranks invalid radius`() {
        val host = assess(0, 360, -5)
        assertEquals(SpineblankStage.Empty, host.stage())
        assertEquals("spine.blank.empty", host.state().outcome.copyKey)
    }

    // 优先级 · 窄屏且半径非法：降级态优先于失败态。
    @Test
    fun `narrow outranks invalid radius`() {
        val host = assess(12, 12, -5)
        assertEquals(SpineblankStage.Degraded, host.stage())
        assertEquals("spine.blank.narrow", host.state().outcome.copyKey)
    }

    // 正例 · Reset 清空裁决回就绪空壳；累计事件统计不清零。
    @Test
    fun `reset clears verdict while stats retained`() {
        val host = assess(0, 12, -5)
        host.accept(SpineblankEvent.Reset)
        assertEquals(SpineblankStage.Ready, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = assess(12, 360, 300)
        val stats = host.stats()
        assertTrue(stats.snapshot().containsKey("invalidRadius"))
        assertTrue(stats.snapshot().containsKey("narrow"))
        assertTrue(SpineblankStats.Empty !== stats)
        assertEquals(0, SpineblankStats.Empty.snapshot()["ready"])
    }

    // 兜底 · 就绪建议为空串而非 null；非法三态建议均非空。
    @Test
    fun `suggestions never null across stages`() {
        val ready = assess(1, 48, 1).state().outcome.suggestion
        val empty = assess(0, 48, 1).state().outcome.suggestion
        val narrow = assess(1, 12, 1).state().outcome.suggestion
        val radius = assess(1, 48, 0).state().outcome.suggestion
        assertEquals("", ready)
        assertTrue(empty.isNotEmpty())
        assertTrue(narrow.isNotEmpty())
        assertTrue(radius.isNotEmpty())
    }
}
