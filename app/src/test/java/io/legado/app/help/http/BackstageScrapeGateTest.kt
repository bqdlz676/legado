package io.legado.app.help.http

import io.legado.app.help.webView.WebViewPool
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Q-851 后台抓取在飞并发闸单测。
 * 样例全部为合成值（无网络、无语料数据依赖）；闸为进程内单例，每条用例内
 * acquire / release 严格配对，不把占用遗留给下一条用例。
 */
class BackstageScrapeGateTest {

    private val limit = WebViewPool.CACHED_WEB_VIEW_MAX_NUM

    @Test
    fun `gate fills at pool limit and next permit cannot be taken immediately`() = runBlocking {
        repeat(limit) { BackstageScrapeGate.acquire() }

        // 第 limit+1 个请求拿不到空闲许可：非阻塞探测失败，只能排队等位。
        assertFalse("gate must be full after $limit acquisitions", BackstageScrapeGate.tryAcquire())

        repeat(limit) { BackstageScrapeGate.release() }
    }

    @Test
    fun `releasing a permit restores capacity for the next request`() = runBlocking {
        repeat(limit) { BackstageScrapeGate.acquire() }
        assertFalse(BackstageScrapeGate.tryAcquire())

        BackstageScrapeGate.release()

        // 归还一个在飞额度后，排队的下一个请求可继续拿到许可。
        assertTrue(BackstageScrapeGate.tryAcquire())
        BackstageScrapeGate.release()

        repeat(limit - 1) { BackstageScrapeGate.release() }
    }

    @Test
    fun `exception inside permit block releases the permit without leak`() = runBlocking {
        val boom = IllegalStateException("synthetic-boom")

        val result = runCatching {
            BackstageScrapeGate.withScrapePermit { throw boom }
        }

        assertEquals(boom, result.exceptionOrNull())

        // 异常路径经 finally 归还许可：额度回到满档，三个许可都可非阻塞取得，无残留占用。
        repeat(limit) { assertTrue(BackstageScrapeGate.tryAcquire()) }
        repeat(limit) { BackstageScrapeGate.release() }
    }
}
