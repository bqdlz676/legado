package io.legado.app.core.a11y

import io.legado.app.core.a11y.speech.ProgressAnnouncer
import io.legado.app.core.a11y.speech.ProgressAnnouncer.AnnounceResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressAnnouncer] 朗读进度播报单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：分钟按速度向上取整；速度缺失 / 非法走兜底并留痕；总数 ≤ 0 或序号越界
 * 落 Invalid；剩余字数为零报「已读完」。每条用例标注「改坏哪条规则会让它红」。
 */
class ProgressAnnouncerTest {

    private fun ready(result: AnnounceResult): AnnounceResult.Ready = result as AnnounceResult.Ready

    @Test
    fun `正常进度生成播报句分钟向上取整`() {
        // 红点：分钟折算未向上取整，或播报句模板错位，本用例红。
        val result = ready(ProgressAnnouncer.announce(current = 2, total = 10, remainingChars = 900, speedCharsPerMin = 300))
        val announcement = result.announcement
        assertEquals(3, announcement.minutesRemaining)
        assertEquals("第 2 段，共 10 段，还剩 3 分钟", announcement.spoken)
        assertFalse(announcement.speedFallback)
    }

    @Test
    fun `速度缺失走兜底速度并留痕`() {
        // 红点：null 速度抛异常，或未标 fallback，本用例红。
        val result = ready(ProgressAnnouncer.announce(current = 1, total = 5, remainingChars = 600, speedCharsPerMin = null))
        val announcement = result.announcement
        assertTrue(announcement.speedFallback)
        assertEquals(ProgressAnnouncer.DEFAULT_SPEED_CHARS_PER_MIN, announcement.speedUsed)
    }

    @Test
    fun `速度非法非正值同样回落兜底`() {
        // 红点：0 或负速度进入除法，或未走兜底，本用例红。
        val result = ready(ProgressAnnouncer.announce(current = 1, total = 5, remainingChars = 300, speedCharsPerMin = 0))
        assertTrue(result.announcement.speedFallback)
        assertEquals(ProgressAnnouncer.DEFAULT_SPEED_CHARS_PER_MIN, result.announcement.speedUsed)
    }

    @Test
    fun `不足一分钟按一分钟播报`() {
        // 红点：有余数被向下取整为 0，本用例红。
        val result = ready(ProgressAnnouncer.announce(current = 3, total = 8, remainingChars = 301, speedCharsPerMin = 300))
        assertEquals(2, result.announcement.minutesRemaining)
    }

    @Test
    fun `剩余字数为零播报已读完`() {
        // 红点：读完仍报剩余分钟，或抛异常，本用例红。
        val result = ready(ProgressAnnouncer.announce(current = 8, total = 8, remainingChars = 0, speedCharsPerMin = 300))
        assertEquals(0, result.announcement.minutesRemaining)
        assertEquals("已读完", result.announcement.spoken)
    }

    @Test
    fun `总数非正落非法输入态`() {
        // 红点：total ≤ 0 仍出 Ready，本用例红。
        assertTrue(ProgressAnnouncer.announce(current = 1, total = 0, remainingChars = 0, speedCharsPerMin = 300) is AnnounceResult.Invalid)
    }

    @Test
    fun `当前序号越界落非法输入态`() {
        // 红点：current < 1 或 > total 被钳位兜底，本用例红。
        assertTrue(ProgressAnnouncer.announce(current = 11, total = 10, remainingChars = 10, speedCharsPerMin = 300) is AnnounceResult.Invalid)
        assertTrue(ProgressAnnouncer.announce(current = 0, total = 10, remainingChars = 10, speedCharsPerMin = 300) is AnnounceResult.Invalid)
    }
}
