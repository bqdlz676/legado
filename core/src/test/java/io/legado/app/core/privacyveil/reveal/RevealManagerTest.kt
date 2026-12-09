package io.legado.app.core.privacyveil.reveal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RevealManager] 临时揭示会话单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：时长 0 / 负 / 超上限显式判 DurationInvalid；已关闭续期判 Closed，
 * 到期后续期判 Expired；续期顺延截止时刻、累计时长与次数；到期等号边界判到期。时间一律
 * 入参传入，测试内不读系统钟。每条用例标注「改坏哪条生产规则会让它红」。
 */
class RevealManagerTest {

    private val maxGrantMs = 10_000L

    @Test
    fun `开启会话在窗口内有效`() {
        // 红点：截止时刻算错，或开启即被判失效。
        val verdict = RevealManager.open(durationMs = 5_000, nowMs = 1_000, maxGrantMs)
        assertTrue(verdict is RevealVerdict.Revealed)
        val session = (verdict as RevealVerdict.Revealed).session
        assertEquals(1_000, session.openedAtMs)
        assertEquals(6_000, session.expiresAtMs)
        assertEquals(5_000, session.totalGrantedMs)
        assertEquals(0, session.renewCount)
        assertFalse(session.closed)
        assertTrue(RevealManager.isActive(session, 1_000))
    }

    @Test
    fun `续期顺延截止时刻并累计时长`() {
        // 红点：续期未顺延截止时刻，或累计时长不叠加。
        val opened = RevealManager.open(5_000, 1_000, maxGrantMs) as RevealVerdict.Revealed
        val renewed = RevealManager.renew(opened.session, extraMs = 2_000, nowMs = 3_000, maxGrantMs)
        assertTrue(renewed is RevealVerdict.Revealed)
        val session = (renewed as RevealVerdict.Revealed).session
        assertEquals(5_000, session.expiresAtMs)
        assertEquals(7_000, session.totalGrantedMs)
        assertEquals(1, session.renewCount)
    }

    @Test
    fun `主动关闭后不再活跃`() {
        // 红点：关闭未置 closed，或截止时刻未对齐到关闭时刻。
        val opened = RevealManager.open(5_000, 1_000, maxGrantMs) as RevealVerdict.Revealed
        val closed = RevealManager.close(opened.session, nowMs = 2_000)
        assertTrue(closed is RevealVerdict.Revealed)
        val session = (closed as RevealVerdict.Revealed).session
        assertTrue(session.closed)
        assertEquals(2_000, session.expiresAtMs)
        assertFalse(RevealManager.isActive(session, 2_000))
    }

    @Test
    fun `状态裁决窗口内 Revealed`() {
        // 红点：窗口内状态被判成关闭或到期。
        val opened = RevealManager.open(5_000, 1_000, maxGrantMs) as RevealVerdict.Revealed
        val status = RevealManager.status(opened.session, nowMs = 4_000)
        assertTrue(status is RevealVerdict.Revealed)
    }

    @Test
    fun `零时长分流 DurationInvalid`() {
        // 红点：0 时长被放行，开出零长窗口。
        val verdict = RevealManager.open(durationMs = 0, nowMs = 1_000, maxGrantMs)
        assertTrue(verdict is RevealVerdict.DurationInvalid)
        assertTrue((verdict as RevealVerdict.DurationInvalid).reason.isNotBlank())
    }

    @Test
    fun `负时长分流 DurationInvalid`() {
        // 红点：负时长未拦截，截止时刻早于开启时刻。
        val verdict = RevealManager.open(durationMs = -1_000, nowMs = 1_000, maxGrantMs)
        assertTrue(verdict is RevealVerdict.DurationInvalid)
        assertTrue((verdict as RevealVerdict.DurationInvalid).reason.isNotBlank())
    }

    @Test
    fun `超上限时长分流 DurationInvalid`() {
        // 红点：超上限授予未拦截，单次窗口突破封顶。
        val verdict = RevealManager.open(durationMs = 15_000, nowMs = 1_000, maxGrantMs)
        assertTrue(verdict is RevealVerdict.DurationInvalid)
        assertTrue((verdict as RevealVerdict.DurationInvalid).reason.isNotBlank())
    }

    @Test
    fun `已关闭再续期分流 Closed`() {
        // 红点：关闭会话仍接受续期，关闭态可被绕过。
        val opened = RevealManager.open(5_000, 1_000, maxGrantMs) as RevealVerdict.Revealed
        val closed = RevealManager.close(opened.session, 2_000) as RevealVerdict.Revealed
        val renewed = RevealManager.renew(closed.session, extraMs = 2_000, nowMs = 2_500, maxGrantMs)
        assertTrue(renewed is RevealVerdict.Closed)
        assertTrue((renewed as RevealVerdict.Closed).reason.isNotBlank())
    }

    @Test
    fun `到期后续期分流 Expired`() {
        // 红点：过期会话仍可续期，到期口径漏边界。
        val opened = RevealManager.open(5_000, 1_000, maxGrantMs) as RevealVerdict.Revealed
        val renewed = RevealManager.renew(opened.session, extraMs = 2_000, nowMs = 6_000, maxGrantMs)
        assertTrue(renewed is RevealVerdict.Expired)
        assertTrue((renewed as RevealVerdict.Expired).reason.isNotBlank())
    }

    @Test
    fun `多次续期累计时长正确`() {
        // 红点：累计时长只记最后一次，或续期次数不递增。
        var session = (RevealManager.open(3_000, 1_000, maxGrantMs) as RevealVerdict.Revealed).session
        session = (RevealManager.renew(session, 2_000, 2_000, maxGrantMs) as RevealVerdict.Revealed).session
        session = (RevealManager.renew(session, 1_500, 3_000, maxGrantMs) as RevealVerdict.Revealed).session
        assertEquals(6_500, session.totalGrantedMs)
        assertEquals(2, session.renewCount)
        assertEquals(4_500, session.expiresAtMs)
    }

    @Test
    fun `到期等号边界判定到期`() {
        // 红点：nowMs == expiresAtMs 仍判活跃，过期边界漏等号。
        val opened = RevealManager.open(5_000, 1_000, maxGrantMs) as RevealVerdict.Revealed
        assertFalse(RevealManager.isActive(opened.session, 6_000))
        val status = RevealManager.status(opened.session, 6_000)
        assertTrue(status is RevealVerdict.Expired)
    }

    @Test
    fun `同输入两次开启结果一致`() {
        // 红点：会话生成含不确定字段，两次快照不等。
        val first = RevealManager.open(5_000, 1_000, maxGrantMs)
        val second = RevealManager.open(5_000, 1_000, maxGrantMs)
        assertEquals(first, second)
    }
}
