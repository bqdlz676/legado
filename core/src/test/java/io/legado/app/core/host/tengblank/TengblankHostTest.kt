package io.legado.app.core.host.tengblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tengblank 单测：六种输入情形各钉一条，另覆盖非空契约、幂等、确定性与批量汇总。
 * 空态链路的最高契约是“不许 null、不许崩”，因此每个用例都先取到对象再断言字段。
 */
class TengblankHostTest {

    private val host = TengblankHost()

    @Test
    fun `无墨滴返回 EMPTY 兜底对象`() {
        val fallback = host.resolve(emptyList())
        assertEquals(BlankKind.EMPTY, fallback.kind)
        assertNotNull(fallback)
    }

    @Test
    fun `单滴普通采样返回 SINGLE`() {
        val fallback = host.resolve(listOf(BlankRing(1.5, 0.6)))
        assertEquals(BlankKind.SINGLE, fallback.kind)
    }

    @Test
    fun `半径为 0 返回 ZERO_RADIUS`() {
        val fallback = host.resolve(listOf(BlankRing(0.0, 0.7)))
        assertEquals(BlankKind.ZERO_RADIUS, fallback.kind)
    }

    @Test
    fun `采样全 NaN 返回 ALL_NAN 且不崩溃`() {
        val fallback = host.resolve(listOf(BlankRing(Double.NaN, Double.NaN)))
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
    }

    @Test
    fun `极浓采样返回 SATURATED`() {
        val fallback = host.resolve(listOf(BlankRing(1.0, 1.0)))
        assertEquals(BlankKind.SATURATED, fallback.kind)
    }

    @Test
    fun `极淡采样返回 FAINT`() {
        val fallback = host.resolve(listOf(BlankRing(1.0, 0.0)))
        assertEquals(BlankKind.FAINT, fallback.kind)
    }

    @Test
    fun `任何输入结果对象都不为 null`() {
        val fallback = host.resolve(listOf(BlankRing(Double.POSITIVE_INFINITY, Double.NaN)))
        assertNotNull(fallback)
    }

    @Test
    fun `同一输入重复解析情形一致即幂等`() {
        val rings = listOf(BlankRing(2.0, 0.5))
        assertEquals(host.resolve(rings).kind, host.resolve(rings).kind)
    }

    @Test
    fun `EMPTY 兜底半径与不透明度均为 0`() {
        val fallback = host.resolve(emptyList())
        assertEquals(0.0, fallback.radius, 1e-9)
        assertEquals(0.0, fallback.opacity, 1e-9)
    }

    @Test
    fun `单滴结果保留原半径与不透明度`() {
        val fallback = host.resolve(listOf(BlankRing(1.8, 0.66)))
        assertEquals(1.8, fallback.radius, 1e-9)
        assertEquals(0.66, fallback.opacity, 1e-9)
    }

    @Test
    fun `ALL_NAN 兜底半径为 0`() {
        val fallback = host.resolve(listOf(BlankRing(Double.NaN, 0.3)))
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
        assertEquals(0.0, fallback.radius, 1e-9)
    }

    @Test
    fun `SATURATED 兜底不透明度为 1`() {
        val fallback = host.resolve(listOf(BlankRing(0.8, 1.0)))
        assertEquals(1.0, fallback.opacity, 1e-9)
    }

    @Test
    fun `FAINT 兜底不透明度为 0`() {
        val fallback = host.resolve(listOf(BlankRing(0.8, 0.0)))
        assertEquals(0.0, fallback.opacity, 1e-9)
    }

    @Test
    fun `多滴混合列表返回确定 SINGLE 代表`() {
        val rings = listOf(BlankRing(1.0, 0.5), BlankRing(2.0, 0.4))
        val fallback = host.resolve(rings)
        assertEquals(BlankKind.SINGLE, fallback.kind)
        assertEquals(1.0, fallback.radius, 1e-9)
    }

    @Test
    fun `空列表汇总得到确定空快照`() {
        val stats = BlankStats.from(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.singleCount)
    }

    @Test
    fun `全无穷采样同样归入 ALL_NAN`() {
        val fallback = host.resolve(listOf(BlankRing(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)))
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
    }

    @Test
    fun `六种兜底情形枚举齐全`() {
        assertEquals(6, BlankKind.values().size)
    }

    @Test
    fun `批量汇总各情形计数与输入一致`() {
        val groups = listOf(
            emptyList(),
            listOf(BlankRing(1.5, 0.6)),
            listOf(BlankRing(0.0, 0.7)),
            listOf(BlankRing(Double.NaN, Double.NaN)),
            listOf(BlankRing(1.0, 1.0)),
            listOf(BlankRing(1.0, 0.0))
        )
        val stats = BlankStats.from(host.resolveAll(groups))
        assertEquals(6, stats.total)
        assertEquals(1, stats.emptyCount)
        assertEquals(1, stats.singleCount)
        assertEquals(1, stats.zeroRadiusCount)
        assertEquals(1, stats.allNanCount)
        assertEquals(1, stats.saturatedCount)
        assertEquals(1, stats.faintCount)
    }
}
