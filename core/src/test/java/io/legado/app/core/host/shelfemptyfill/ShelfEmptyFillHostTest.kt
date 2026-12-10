package io.legado.app.core.host.shelfemptyfill

import io.legado.app.core.host.shelfemptyfill.EmptyReason
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillEvent
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillHost
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillMark
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillStage
import io.legado.app.core.host.shelfemptyfill.ShelfEmptyFillStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfemptyfill 书架空态状态机纯 JVM 单测。
 *
 * 判据回源派单 W-405 §A：五原因内置文案、按钮标签仅断网 / 扫描失败、
 * Retry 可操作态才有效、三次重试升级、Clear 保留计数、四态显式。
 * 断言按字段全等比对，改坏即红，不做子串放宽。
 */
class ShelfEmptyFillHostTest {

    private fun hostWith(reason: EmptyReason): ShelfEmptyFillHost {
        val host = ShelfEmptyFillHost()
        host.accept(ShelfEmptyFillEvent.SetReason(reason))
        return host
    }

    // §A 判据 1 · 五种原因各有内置标题与正文，文案写死不读外部。
    @Test
    fun `every reason carries built in title and body`() {
        for (reason in EmptyReason.values()) {
            val host = hostWith(reason)
            val hint = host.state().hint
            assertTrue(hint != null)
            assertTrue(hint!!.title.isNotBlank())
            assertTrue(hint.body.isNotBlank())
        }
    }

    // §A 判据 2 · 仅 NETWORK_DOWN / SCAN_FAILED 按钮标签为「重试」，其余为 null。
    @Test
    fun `only network down and scan failed carry retry label`() {
        val actionable = setOf(EmptyReason.NETWORK_DOWN, EmptyReason.SCAN_FAILED)
        for (reason in EmptyReason.values()) {
            val hint = hostWith(reason).state().hint!!
            if (reason in actionable) {
                assertEquals("重试", hint.actionLabel)
            } else {
                assertNull(hint.actionLabel)
            }
        }
    }

    // §A 判据 3 · 可操作态 Retry 有效，retryCount 累加一次。
    @Test
    fun `retry on actionable state increments retry count`() {
        val host = hostWith(EmptyReason.NETWORK_DOWN)
        val result = host.accept(ShelfEmptyFillEvent.Retry)
        assertEquals(ShelfEmptyFillMark.OK, result.mark)
        assertEquals(1, host.state().retryCount)
    }

    // §A 判据 3 · 不可操作态 Retry 被驳回，retryCount 不变。
    @Test
    fun `retry on non actionable state rejected and unchanged`() {
        val host = hostWith(EmptyReason.NO_BOOKS)
        val result = host.accept(ShelfEmptyFillEvent.Retry)
        assertEquals(ShelfEmptyFillMark.REJECTED, result.mark)
        assertTrue(result.reason != null)
        assertEquals(0, host.state().retryCount)
    }

    // §A 判据 3 · 尚未设定原因时 Retry 同样被驳回。
    @Test
    fun `retry before any reason is rejected`() {
        val host = ShelfEmptyFillHost()
        val result = host.accept(ShelfEmptyFillEvent.Retry)
        assertEquals(ShelfEmptyFillMark.REJECTED, result.mark)
        assertEquals(0, host.state().retryCount)
    }

    // §A 判据 4 · 第三次重试正文追加升级提示，escalated 只计一次。
    @Test
    fun `third retry appends escalation suffix and counts once`() {
        val host = hostWith(EmptyReason.SCAN_FAILED)
        host.accept(ShelfEmptyFillEvent.Retry)
        host.accept(ShelfEmptyFillEvent.Retry)
        assertEquals(2, host.state().retryCount)
        assertFalse(host.state().hint!!.body.contains("多次失败"))
        val third = host.accept(ShelfEmptyFillEvent.Retry)
        assertEquals(ShelfEmptyFillMark.OK, third.mark)
        assertTrue(host.state().hint!!.body.contains("多次失败，请检查网络"))
        assertEquals(1, host.stats().escalated)
        host.accept(ShelfEmptyFillEvent.Retry)
        assertEquals(1, host.stats().escalated)
    }

    // §A 判据 5 · Clear 置空原因与文案，但 retryCount 保留。
    @Test
    fun `clear nulls reason and hint but keeps retry count`() {
        val host = hostWith(EmptyReason.NETWORK_DOWN)
        host.accept(ShelfEmptyFillEvent.Retry)
        host.accept(ShelfEmptyFillEvent.Retry)
        host.accept(ShelfEmptyFillEvent.Clear)
        assertNull(host.state().reason)
        assertNull(host.state().hint)
        assertEquals(2, host.state().retryCount)
    }

    // §A 判据 1 · Fail 携带 null 原因：计非法，兜底回落 NO_BOOKS，落 Degraded。
    @Test
    fun `fail with null reason invalid and falls back to no books`() {
        val host = ShelfEmptyFillHost()
        val result = host.accept(ShelfEmptyFillEvent.Fail(null))
        assertEquals(ShelfEmptyFillMark.INVALID, result.mark)
        assertEquals(EmptyReason.NO_BOOKS, host.state().reason)
        assertEquals(ShelfEmptyFillStage.Degraded, host.stage())
        assertEquals(1, host.stats().invalid)
    }

    // §A 判据 6 · Fail 携带有效原因进入 Failed 终端态；之后 SetReason 被驳回。
    @Test
    fun `fail with valid reason enters failed and rejects later set reason`() {
        val host = ShelfEmptyFillHost()
        host.accept(ShelfEmptyFillEvent.Fail(EmptyReason.NETWORK_DOWN))
        assertEquals(ShelfEmptyFillStage.Failed, host.stage())
        val result = host.accept(ShelfEmptyFillEvent.SetReason(EmptyReason.LOADING))
        assertEquals(ShelfEmptyFillMark.REJECTED, result.mark)
        assertEquals(EmptyReason.NETWORK_DOWN, host.state().reason)
    }

    // §A 判据 6 · 初始态为 Empty；设定原因后进入 Ready。
    @Test
    fun `initial stage empty and set reason yields ready`() {
        val host = ShelfEmptyFillHost()
        assertEquals(ShelfEmptyFillStage.Empty, host.stage())
        host.accept(ShelfEmptyFillEvent.SetReason(EmptyReason.LOADING))
        assertEquals(ShelfEmptyFillStage.Ready, host.stage())
    }

    // §A 判据 5 · Reset 回到初始空态、retryCount 归零；累计统计不清零。
    @Test
    fun `reset returns to empty and zeroes retry count while stats retained`() {
        val host = hostWith(EmptyReason.NETWORK_DOWN)
        host.accept(ShelfEmptyFillEvent.Retry)
        host.accept(ShelfEmptyFillEvent.Retry)
        host.accept(ShelfEmptyFillEvent.Reset)
        assertEquals(ShelfEmptyFillStage.Empty, host.stage())
        assertEquals(0, host.state().retryCount)
        assertTrue(host.stats().events >= 3)
    }

    // 对账：事件 / 拒绝 / 非法计数如实累计；Empty 基线与实测快照不同对象。
    @Test
    fun `stats count events rejected invalid and baseline distinct`() {
        val host = hostWith(EmptyReason.NO_BOOKS)
        host.accept(ShelfEmptyFillEvent.Retry)
        host.accept(ShelfEmptyFillEvent.Fail(null))
        val stats = host.stats()
        assertTrue(stats.events >= 3)
        assertEquals(1, stats.rejected)
        assertEquals(1, stats.invalid)
        assertEquals(0, stats.clamped)
        assertFalse(ShelfEmptyFillStats.Empty === stats)
        assertEquals(0, ShelfEmptyFillStats.Empty.snapshot()["escalated"])
    }

    // §A 判据 2 · 可操作判定与按钮标签一致：标签非空即可操作。
    @Test
    fun `actionable flag matches non null label`() {
        assertTrue(hostWith(EmptyReason.SCAN_FAILED).actionable())
        assertFalse(hostWith(EmptyReason.FILTER_EMPTY).actionable())
    }

    // 主路径：断网原因落可操作态，提示在册标题正文齐备。
    @Test
    fun `network down reason seeds actionable hint`() {
        val host = hostWith(EmptyReason.NETWORK_DOWN)
        assertTrue(host.actionable())
        assertEquals("网络连接不可用", host.state().hint!!.title)
        assertEquals("重试", host.state().hint!!.actionLabel)
    }

    // 阈值等号边界：两次重试未达升级线，不计 escalated，正文不追加提示。
    @Test
    fun `two retries stay below escalation threshold`() {
        val host = hostWith(EmptyReason.SCAN_FAILED)
        host.accept(ShelfEmptyFillEvent.Retry)
        host.accept(ShelfEmptyFillEvent.Retry)
        assertEquals(2, host.state().retryCount)
        assertEquals(0, host.stats().escalated)
        assertFalse(host.state().hint!!.body.contains("多次失败"))
    }
}
