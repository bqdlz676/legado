package io.legado.app.core.host.stairflightblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六类输入逐一返回确定对象，覆盖回退、夹持、幂等、空态与覆盖统计。
 */
class StairflightBlankHostTest {

    private val host = StairflightBlankHost()

    /** 空柱距：回退默认柱距，标记默认回退 */
    @Test
    fun empty_spacing_fallback() {
        val result = host.resolve(BlankCase.EMPTY_SPACING)
        assertEquals(DEFAULT_SPACING, result.spacing, 1e-9)
        assertEquals(BlankCode.FALLBACK, result.code)
    }

    /** 零开间：回退默认开间数 */
    @Test
    fun zero_bays_fallback() {
        val result = host.resolve(BlankCase.ZERO_BAYS)
        assertEquals(DEFAULT_BAYS, result.bays)
        assertEquals(BlankCode.FALLBACK, result.code)
    }

    /** 负台基高：夹持到高度下限零 */
    @Test
    fun negative_height_clamp_zero() {
        val result = host.resolve(BlankCase.NEGATIVE_HEIGHT)
        assertEquals(MIN_HEIGHT, result.height, 1e-9)
        assertEquals(BlankCode.GUARD_CLAMP, result.code)
    }

    /** 参数全 NaN：浮点值回退默认，不抛异常 */
    @Test
    fun all_nan_fallback_defaults() {
        val result = host.resolve(BlankCase.ALL_NAN)
        assertEquals(DEFAULT_SPACING, result.spacing, 1e-9)
        assertEquals(DEFAULT_HEIGHT, result.height, 1e-9)
        assertEquals(BlankCode.FALLBACK, result.code)
    }

    /** 极巨：三个方向分别夹持到合法上限 */
    @Test
    fun huge_clamped_to_max() {
        val result = host.resolve(BlankCase.HUGE)
        assertEquals(MAX_SPACING, result.spacing, 1e-9)
        assertEquals(MAX_BAYS, result.bays)
        assertEquals(MAX_HEIGHT, result.height, 1e-9)
        assertEquals(BlankCode.GUARD_CLAMP, result.code)
    }

    /** 极微：柱距与高度夹持到合法下限 */
    @Test
    fun tiny_clamped_to_min() {
        val result = host.resolve(BlankCase.TINY)
        assertEquals(MIN_SPACING, result.spacing, 1e-9)
        assertEquals(MIN_HEIGHT, result.height, 1e-9)
        assertEquals(BlankCode.GUARD_CLAMP, result.code)
    }

    /** 六类场景全部返回非空确定对象 */
    @Test
    fun all_cases_non_null() {
        BlankCase.values().forEach {
            assertNotNull(host.resolve(it))
        }
    }

    /** 原始链路：NaN 柱距与高度不抛异常并回退默认 */
    @Test
    fun resolveRaw_nan_no_throw() {
        val result = host.resolveRaw(Double.NaN, 3, Double.NaN)
        assertNotNull(result)
        assertEquals(DEFAULT_SPACING, result.spacing, 1e-9)
    }

    /** 原始链路：负高夹持为零，开间保留合法值 */
    @Test
    fun resolveRaw_negative_height_zero() {
        val result = host.resolveRaw(3.0, 4, -2.0)
        assertEquals(0.0, result.height, 1e-9)
        assertEquals(4, result.bays)
    }

    /** 原始链路：极巨值夹持到上限内 */
    @Test
    fun resolveRaw_huge_clamp() {
        val result = host.resolveRaw(1e15, 999999, 1e12)
        assertTrue(result.spacing <= MAX_SPACING)
        assertTrue(result.bays <= MAX_BAYS)
        assertTrue(result.height <= MAX_HEIGHT)
    }

    /** 幂等：同一场景两次兜底结果参数一致 */
    @Test
    fun resolve_idempotent() {
        val first = host.resolve(BlankCase.HUGE)
        val second = host.resolve(BlankCase.HUGE)
        assertEquals(first.spacing, second.spacing, 1e-9)
        assertEquals(first.bays, second.bays)
        assertEquals(first.height, second.height, 1e-9)
        assertEquals(first.code, second.code)
    }

    /** 汇总：六类场景全部覆盖时 allCovered 为真 */
    @Test
    fun stats_all_cases_covered() {
        val pairs = BlankCase.values().map { it to host.resolve(it) }
        val stats = StairflightBlankStats().summarize(pairs)
        assertTrue(stats.allCovered)
        assertEquals(6, stats.sourceCount)
        assertTrue(stats.guardCount >= 3)
    }

    /** 默认对象：三参数取常规值，标记正常复原 */
    @Test
    fun defaults_resolved() {
        val result = host.defaults()
        assertTrue(result.resolved)
        assertEquals(BlankCode.RESOLVED, result.code)
    }

    /** 空态：空批次汇总返回全零对象，覆盖标记为未全覆盖 */
    @Test
    fun stats_empty() {
        val stats = StairflightBlankStats().summarize(emptyList())
        assertEquals(0, stats.sourceCount)
        assertTrue(!stats.allCovered)
    }

    /** 复原判读：清洗后参数均落在合法区间，resolved 为真 */
    @Test
    fun resolved_flag_after_clean() {
        val result = host.resolve(BlankCase.ALL_NAN)
        assertTrue(result.resolved)
        assertTrue(result.spacing in MIN_SPACING..MAX_SPACING)
        assertTrue(result.bays in MIN_BAYS..MAX_BAYS)
    }

    /** 负开间回退默认，不保留非法跨间数 */
    @Test
    fun negative_bays_fallback() {
        val result = host.resolveRaw(3.0, -5, 0.3)
        assertEquals(DEFAULT_BAYS, result.bays)
        assertEquals(BlankCode.FALLBACK, result.code)
    }
}
