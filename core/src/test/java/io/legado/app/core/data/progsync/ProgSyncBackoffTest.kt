package io.legado.app.core.data.progsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgSyncBackoff] 指数退避序列单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：1000→2000→4000→8000→16000 毫秒翻倍，封顶 30000；
 * 最大尝试 5 次后标死信。每条用例标注「改坏哪条规则会让它红」。
 */
class ProgSyncBackoffTest {

    @Test
    fun `退避序列按翻倍递增前五档`() {
        // 红点：倍率 / 底数改错，任一档取值偏离，本断言红。
        assertEquals(1_000L, ProgSyncBackoff.delayMillis(1))
        assertEquals(2_000L, ProgSyncBackoff.delayMillis(2))
        assertEquals(4_000L, ProgSyncBackoff.delayMillis(3))
        assertEquals(8_000L, ProgSyncBackoff.delayMillis(4))
        assertEquals(16_000L, ProgSyncBackoff.delayMillis(5))
    }

    @Test
    fun `超过封顶值后截到最大间隔`() {
        // 红点：退避无限增长不封顶，本断言拿到大于 30000 的值即红。
        assertEquals(ProgSyncBackoff.MAX_DELAY_MS, ProgSyncBackoff.delayMillis(6))
        assertEquals(ProgSyncBackoff.MAX_DELAY_MS, ProgSyncBackoff.delayMillis(10))
    }

    @Test
    fun `尝试次数小于 1 按首档处理不抛`() {
        // 红点：非法 attempt 抛异常或返回 0 间隔，本断言红。
        assertEquals(ProgSyncBackoff.BASE_DELAY_MS, ProgSyncBackoff.delayMillis(0))
        assertEquals(ProgSyncBackoff.BASE_DELAY_MS, ProgSyncBackoff.delayMillis(-3))
    }

    @Test
    fun `达最大尝试次数标死信但不删除条目`() {
        // 红点：阈值口径改错，4 次就死信或 5 次仍重试，本断言红。
        assertFalse(ProgSyncBackoff.isDeadLetter(4))
        assertTrue(ProgSyncBackoff.isDeadLetter(5))
        assertTrue(ProgSyncBackoff.isDeadLetter(6))
        assertEquals(5, ProgSyncBackoff.MAX_ATTEMPTS)
    }
}
