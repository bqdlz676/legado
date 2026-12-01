package io.legado.app.help.http

import io.legado.app.help.webView.WebViewPool
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Q-858 前台 WebView 在飞并发闸单测。
 * 样例全部为合成值（无网络、无 Android View、无语料数据依赖）；闸为进程内单例，
 * 每条用例内 acquire / release 严格配对，不把占用遗留给下一条用例。
 */
class ForegroundWebViewGateTest {

    private val limit = WebViewPool.CACHED_WEB_VIEW_MAX_NUM

    @Test
    fun `foreground gate fills at pool limit and next permit queues without drop`() = runBlocking {
        repeat(limit) { ForegroundWebViewGate.acquire() }

        // 第 limit+1 个请求拿不到空闲许可：非阻塞探测失败，只能 FIFO 排队，不被静默丢弃。
        assertFalse("foreground gate must be full after $limit acquisitions", ForegroundWebViewGate.tryAcquire())

        repeat(limit) { ForegroundWebViewGate.release() }
    }

    @Test
    fun `releasing a permit restores capacity for the queued request`() = runBlocking {
        repeat(limit) { ForegroundWebViewGate.acquire() }
        assertFalse(ForegroundWebViewGate.tryAcquire())

        ForegroundWebViewGate.release()

        // 归还一个在飞额度后，排队的下一个请求可继续拿到许可。
        assertTrue(ForegroundWebViewGate.tryAcquire())
        ForegroundWebViewGate.release()

        repeat(limit - 1) { ForegroundWebViewGate.release() }
    }

    @Test
    fun `foreground and background gates do not consume each other quota`() = runBlocking {
        // 占满前台闸全部额度，后台闸额度应不受影响：后台许可仍可非阻塞取满。
        repeat(limit) { ForegroundWebViewGate.acquire() }
        repeat(limit) { assertTrue(BackstageScrapeGate.tryAcquire()) }
        repeat(limit) { BackstageScrapeGate.release() }
        repeat(limit) { ForegroundWebViewGate.release() }

        // 反向：占满后台闸，前台闸额度同样不受影响。
        repeat(limit) { BackstageScrapeGate.acquire() }
        repeat(limit) { assertTrue(ForegroundWebViewGate.tryAcquire()) }
        repeat(limit) { ForegroundWebViewGate.release() }
        repeat(limit) { BackstageScrapeGate.release() }
    }

    @Test
    fun `exception inside permit block releases the permit without leak`() = runBlocking {
        val boom = IllegalStateException("synthetic-foreground-boom")

        val result = runCatching {
            ForegroundWebViewGate.withForegroundPermit { throw boom }
        }

        assertTrue(result.exceptionOrNull() === boom)

        // 异常路径经 finally 归还许可：额度回到满档，三个许可都可非阻塞取得，无残留占用。
        repeat(limit) { assertTrue(ForegroundWebViewGate.tryAcquire()) }
        repeat(limit) { ForegroundWebViewGate.release() }
    }
}
