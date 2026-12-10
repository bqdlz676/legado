package io.legado.app.core.host.herbjarblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底测试：覆盖六类情形、安全取值、优先级、幂等与空态统计。 */
class HerbjarblankHostTest {

    private val host = HerbjarblankHost()
    private val stats = HerbjarblankStats()

    @Test
    fun `空圃畦回落待补对象且不计已回落`() {
        val fallback = host.resolve(emptyList())
        assertEquals(BlankKind.EMPTY_BED, fallback.kind)
        assertFalse(fallback.recovered)
        assertEquals(0L, fallback.safePlantCount)
    }

    @Test
    fun `零株距识别为零株距兜底`() {
        val fallback = host.resolve(listOf(3.0, 2.0, 0.0))
        assertEquals(BlankKind.ZERO_SPACING, fallback.kind)
        assertTrue(fallback.recovered)
        assertEquals(BlankErr.ERR_ZERO, fallback.errorCode)
    }

    @Test
    fun `负畦宽识别为负值兜底`() {
        val fallback = host.resolve(listOf(3.0, -1.0, 1.0))
        assertEquals(BlankKind.NEGATIVE_WIDTH, fallback.kind)
        assertEquals(BlankErr.ERR_NEGATIVE, fallback.errorCode)
    }

    @Test
    fun `参数全 NaN 识别为非有限兜底`() {
        val fallback = host.resolve(listOf(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
        assertEquals(BlankErr.ERR_NAN, fallback.errorCode)
    }

    @Test
    fun `极巨参数识别为超上限兜底`() {
        val fallback = host.resolve(listOf(BLANK_MAX + 1.0, 2.0, 1.0))
        assertEquals(BlankKind.OVERSIZE, fallback.kind)
        assertEquals(BlankErr.ERR_OVER, fallback.errorCode)
    }

    @Test
    fun `极微参数识别为低于下限兜底`() {
        val fallback = host.resolve(listOf(3.0, 2.0, BLANK_MIN / 2.0))
        assertEquals(BlankKind.UNDERSIZE, fallback.kind)
        assertEquals(BlankErr.ERR_UNDER, fallback.errorCode)
    }

    @Test
    fun `六类情形解析结果均不为 null`() {
        val rows = listOf(
            emptyList(),
            listOf(3.0, 2.0, 0.0),
            listOf(3.0, -1.0, 1.0),
            listOf(Double.NaN, Double.NaN),
            listOf(BLANK_MAX + 1.0, 2.0, 1.0),
            listOf(3.0, BLANK_MIN / 2.0, 1.0),
        )
        host.resolveAll(rows).forEach { assertNotNull(it) }
    }

    @Test
    fun `安全取值遇 NaN 回落 fallback`() {
        assertEquals(0.0, host.safeDouble(Double.NaN, 0.0), 1e-9)
    }

    @Test
    fun `安全取值遇无穷大回落 fallback`() {
        assertEquals(0.0, host.safeDouble(Double.POSITIVE_INFINITY, 0.0), 1e-9)
    }

    @Test
    fun `安全取值超上限回落 fallback`() {
        assertEquals(7.0, host.safeDouble(BLANK_MAX + 1.0, 7.0), 1e-9)
    }

    @Test
    fun `安全取值低于下限回落 fallback`() {
        assertEquals(7.0, host.safeDouble(BLANK_MIN / 2.0, 7.0), 1e-9)
    }

    @Test
    fun `安全取值合法时原样返回`() {
        assertEquals(2.5, host.safeDouble(2.5, 0.0), 1e-9)
    }

    @Test
    fun `同一参数两次解析幂等一致`() {
        val first = host.resolve(listOf(3.0, -1.0, 1.0))
        val second = host.resolve(listOf(3.0, -1.0, 1.0))
        assertEquals(first, second)
    }

    @Test
    fun `合法参数不触发测算仅按待补空态返回`() {
        val fallback = host.resolve(listOf(3.0, 2.0, 1.0))
        assertEquals(BlankKind.EMPTY_BED, fallback.kind)
        assertFalse(fallback.recovered)
    }

    @Test
    fun `统计按情形计数并计算回落占比`() {
        val rows = listOf(
            listOf(3.0, 2.0, 0.0),
            listOf(3.0, -1.0, 1.0),
            emptyList(),
        )
        val snapshot = stats.summarize(host.resolveAll(rows))
        assertEquals(3, snapshot.sampleCount)
        assertEquals(2, snapshot.recoveredCount)
        assertEquals(1, snapshot.pendingCount)
        assertEquals(1, snapshot.byKind[BlankKind.ZERO_SPACING.code])
        assertEquals(2.0 / 3.0, snapshot.recoveredRatio, 1e-9)
    }

    @Test
    fun `空批次统计等于 Empty 兜底`() {
        assertEquals(BlankStats.Empty, stats.summarize(emptyList()))
    }

    @Test
    fun `原始参数快照完整留存`() {
        val raw = listOf(3.0, -1.0, 1.0)
        val fallback = host.resolve(raw)
        assertEquals(raw, fallback.rawSnapshot)
    }

    @Test
    fun `批量兜底保持入参顺序`() {
        val rows = listOf(
            listOf(BLANK_MAX + 1.0, 2.0, 1.0),
            listOf(3.0, 2.0, 0.0),
        )
        val result = host.resolveAll(rows)
        assertEquals(BlankKind.OVERSIZE, result[0].kind)
        assertEquals(BlankKind.ZERO_SPACING, result[1].kind)
    }

    @Test
    fun `负值优先于零株距归类`() {
        // 同时含负畦宽与零株距时，先归负值，避免一条参数重复计两类。
        val fallback = host.resolve(listOf(3.0, -1.0, 0.0))
        assertEquals(BlankKind.NEGATIVE_WIDTH, fallback.kind)
    }

    @Test
    fun `混合 NaN 与合法值归非有限兜底`() {
        val fallback = host.resolve(listOf(Double.NaN, 2.0, 1.0))
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
    }

    // 对账 · 问题记录：空表挂空圃畦码，合法参数回落 null 不挂问题。
    @Test
    fun `issue code for empty and null for valid`() {
        val emptyIssue = host.issueOf(emptyList())
        assertEquals(BlankErr.ERR_EMPTY, emptyIssue!!.code)
        assertTrue(host.issueOf(listOf(3.0, 2.0, 1.0)) == null)
    }

    // 对账 · 待补种类数与空快照条数；情形计数回查。
    @Test
    fun `pending kinds empty snapshot and kind count`() {
        val fallbacks = host.resolveAll(listOf(emptyList(), listOf(3.0, 2.0, 0.0)))
        assertEquals(1, stats.pendingKinds(fallbacks))
        assertEquals(1, stats.emptySnapshotCount(fallbacks))
        assertEquals(1, stats.countOfKind(fallbacks, BlankKind.ZERO_SPACING))
    }
}
