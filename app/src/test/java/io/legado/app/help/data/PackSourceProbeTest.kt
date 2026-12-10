package io.legado.app.help.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PackSourceProbe] 纯 JVM 契约测试：注入假的状态码读取器与固定时钟，不发真实网络请求。
 *
 * 覆盖口径：状态码分派（404 / 403 / 410 / 500 / 200）、耗时超阈值判超时、
 * 瞬时失败重试恰好一次、确定结论不重试、异常收口为网络错误、五种判定文案均非空且不含「未知错误」。
 */
class PackSourceProbeTest {

    @Test
    fun `404 and 403 classify as not published`() {
        // 404 资源不存在与 403 未发布 / 拒访同属「分发源尚未发布」，重试无用。
        assertEquals(PackSourceVerdict.NotPublished, classifyProbe(404, 100L))
        assertEquals(PackSourceVerdict.NotPublished, classifyProbe(403, 100L))
    }

    @Test
    fun `410 classifies as client stale`() {
        // 410 Gone：资源永久下线，属确定结论，不等同于服务端临时故障。
        assertEquals(PackSourceVerdict.ClientStale, classifyProbe(410, 100L))
    }

    @Test
    fun `500 classifies as network error`() {
        // 5xx 服务端故障归网络异常，允许执行器补探一次。
        assertEquals(PackSourceVerdict.NetworkError, classifyProbe(500, 100L))
    }

    @Test
    fun `elapsed over threshold classifies as timeout`() {
        // 耗时突破 2500ms 预算即超时，状态码不再参与分派。
        assertEquals(PackSourceVerdict.Timeout, classifyProbe(200, 2_501L))
    }

    @Test
    fun `200 within budget classifies as ok`() {
        // 边界口径：耗时正好等于阈值不算超时；200 且预算内判可达。
        assertEquals(PackSourceVerdict.Ok, classifyProbe(200, 2_500L))
    }

    @Test
    fun `transient failure retries exactly once`() {
        // 计数器断言：首轮 + 1 次重试共 2 次取码；第二次仍 500 时收口为 NetworkError。
        var calls = 0
        val probe = PackSourceProbe(
            fetchHead = { calls += 1; 500 },
            clockMs = { 0L },
        )
        val verdict = probe.probe("https://example.invalid/data-packs-v1/sample.zip")
        assertEquals(PackSourceVerdict.NetworkError, verdict)
        assertEquals("重试应恰好发生 1 次（共 2 次探测）", 2, calls)
    }

    @Test
    fun `definitive verdict does not retry`() {
        // 未发布是确定结论：只探一轮，不补第二次。
        var calls = 0
        val probe = PackSourceProbe(
            fetchHead = { calls += 1; 404 },
            clockMs = { 0L },
        )
        assertEquals(PackSourceVerdict.NotPublished, probe.probe("https://example.invalid/data-packs-v1/sample.zip"))
        assertEquals(1, calls)
    }

    @Test
    fun `thrown exception maps to network error`() {
        // 取码接缝抛异常不外抛：收口为 NetworkError，瞬时异常仍允许补探一次。
        var calls = 0
        val probe = PackSourceProbe(
            fetchHead = { calls += 1; throw IllegalStateException("boom") },
            clockMs = { 0L },
        )
        val verdict = probe.probe("https://example.invalid/data-packs-v1/sample.zip")
        assertEquals(PackSourceVerdict.NetworkError, verdict)
        assertEquals(2, calls)
    }

    @Test
    fun `user hints are non-empty and never say unknown error`() {
        // 五种判定的文案都必须非空、可读，且不许出现「未知错误」字样。
        val verdicts = listOf(
            PackSourceVerdict.Ok,
            PackSourceVerdict.NotPublished,
            PackSourceVerdict.Timeout,
            PackSourceVerdict.NetworkError,
            PackSourceVerdict.ClientStale,
        )
        verdicts.forEach { v ->
            val hint = userHint(v)
            assertTrue("$v 文案为空", hint.isNotBlank())
            assertFalse("$v 文案含「未知错误」", hint.contains("未知错误"))
        }
    }
}
