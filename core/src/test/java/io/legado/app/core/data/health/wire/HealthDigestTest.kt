package io.legado.app.core.data.health.wire

import io.legado.app.core.data.DataDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [HealthDigest] 聚合与最差域判定单测（纯 JVM，org.junit）。
 *
 * 覆盖点④：perDomain 五档计数与输入逐条对齐；覆盖点⑤：最差域比较序——缺件数优先，
 * 缺件持平才看漂移数。
 */
class HealthDigestTest {

    private fun result(domain: DataDomain, path: String, status: ProbeStatus) =
        ProbeResult(
            domain = domain,
            path = path,
            status = status,
            expectedBytes = null,
            actualBytes = 0L,
            shaRegistered = false,
            detail = null,
        )

    @Test
    fun `perDomain 五档计数与输入逐条对齐`() {
        val results = listOf(
            result(DataDomain.MEASURE, "m1", ProbeStatus.Healthy),
            result(DataDomain.MEASURE, "m2", ProbeStatus.Healthy),
            result(DataDomain.MEASURE, "m3", ProbeStatus.Drifted),
            result(DataDomain.CURRENCY, "c1", ProbeStatus.Missing),
            result(DataDomain.CURRENCY, "c2", ProbeStatus.Unlisted),
            result(DataDomain.CURRENCY, "c3", ProbeStatus.Error("桩异常")),
        )

        val counts = HealthDigest.perDomain(results)
        assertEquals("应出两个域结论", 2, counts.size)

        val measure = counts.first { it.domain == DataDomain.MEASURE }
        assertEquals("healthy 应为 2", 2, measure.healthy)
        assertEquals("drifted 应为 1", 1, measure.drifted)
        assertEquals("unlisted 应为 0", 0, measure.unlisted)
        assertEquals("missing 应为 0", 0, measure.missing)
        assertEquals("error 应为 0", 0, measure.error)
        assertEquals("已核件数应为 3", 3, measure.checked)

        val currency = counts.first { it.domain == DataDomain.CURRENCY }
        assertEquals("healthy 应为 0", 0, currency.healthy)
        assertEquals("unlisted 应为 1", 1, currency.unlisted)
        assertEquals("drifted 应为 0", 0, currency.drifted)
        assertEquals("missing 应为 1", 1, currency.missing)
        assertEquals("error 应为 1", 1, currency.error)
    }

    @Test
    fun `最差域 缺件数优先于漂移数`() {
        // 域 A：缺 1 漂 3；域 B：缺 2 漂 0。缺件影响面更硬，B 缺件多应判最差，漂移少不抵消。
        val counts = listOf(
            DomainCount(DataDomain.MEASURE, healthy = 0, unlisted = 0, drifted = 3, missing = 1, error = 0),
            DomainCount(DataDomain.CURRENCY, healthy = 0, unlisted = 0, drifted = 0, missing = 2, error = 0),
        )
        assertEquals("缺件多的域应判最差", DataDomain.CURRENCY, HealthDigest.worstDomain(counts)?.domain)
    }

    @Test
    fun `最差域 缺件持平再比漂移数`() {
        // 缺件同为 1：漂移 5 的域比漂移 2 的域更差。
        val counts = listOf(
            DomainCount(DataDomain.MEASURE, healthy = 0, unlisted = 0, drifted = 2, missing = 1, error = 0),
            DomainCount(DataDomain.CURRENCY, healthy = 0, unlisted = 0, drifted = 5, missing = 1, error = 0),
        )
        assertEquals("缺件持平应取漂移多者", DataDomain.CURRENCY, HealthDigest.worstDomain(counts)?.domain)
    }

    @Test
    fun `最差域 空表返回 null`() {
        assertNull("空计数表无最差域", HealthDigest.worstDomain(emptyList()))
    }
}
