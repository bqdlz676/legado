package io.legado.app.core.host.zhushablank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 空样本兜底验收：六种病态输入各有确定出口，不许 null、不许崩。 */
class BlankSampleHostTest {

    private val host = BlankSampleHost()

    @Test
    fun `空样本归类 EMPTY`() {
        val result = host.resolve(BlankInput(5.0, 0.5, 0.5, emptyList()))
        assertEquals(BlankKind.EMPTY, result.kind)
    }

    @Test
    fun `单滴归类 SINGLE_DROP`() {
        val result = host.resolve(BlankInput(5.0, 0.6, 0.5, listOf(0.7)))
        assertEquals(BlankKind.SINGLE_DROP, result.kind)
    }

    @Test
    fun `半径零归类 ZERO_RADIUS`() {
        val result = host.resolve(BlankInput(0.0, 0.6, 0.5, listOf(0.5, 0.4)))
        assertEquals(BlankKind.ZERO_RADIUS, result.kind)
    }

    @Test
    fun `采样全 NaN 归类 ALL_NAN`() {
        val result = host.resolve(BlankInput(5.0, 0.6, 0.5, listOf(Double.NaN, Double.NaN)))
        assertEquals(BlankKind.ALL_NAN, result.kind)
    }

    @Test
    fun `极浓归类 SUPER_THICK`() {
        val result = host.resolve(BlankInput(5.0, 0.9, 0.98, listOf(0.9, 0.9)))
        assertEquals(BlankKind.SUPER_THICK, result.kind)
    }

    @Test
    fun `极淡归类 SUPER_THIN`() {
        val result = host.resolve(BlankInput(5.0, 0.2, 0.02, listOf(0.1, 0.1)))
        assertEquals(BlankKind.SUPER_THIN, result.kind)
    }

    // 边界值恰等于极浓下限 0.95：判定式 `concentration >= THICK`（Model:85），含端点；
    // 手算：0.95 不超 1，封顶 min(1,0.95)=0.95，归 SUPER_THICK 且浓度保留 0.95。
    @Test
    fun `浓度恰 零点九五 归极浓且不压到一`() {
        val stats = host.resolve(BlankInput(5.0, 0.9, 0.95, listOf(0.9, 0.9))).stats
        assertEquals(BlankKind.SUPER_THICK, stats.kind)
        assertEquals(0.95, stats.concentration, 1e-6)
        assertEquals(0.95, stats.centerConcentration, 1e-6)
    }

    // 边界值恰等于极淡上限 0.05：判定式 `concentration <= THIN`（Model:86），含端点；
    // 手算：0.05 不低于 0，托底 max(0,0.05)=0.05，归 SUPER_THIN 且浓度保留 0.05。
    @Test
    fun `浓度恰 零点零五 归极淡且不压到零`() {
        val stats = host.resolve(BlankInput(5.0, 0.2, 0.05, listOf(0.1, 0.1))).stats
        assertEquals(BlankKind.SUPER_THIN, stats.kind)
        assertEquals(0.05, stats.concentration, 1e-6)
    }

    // 边界内邻：0.06 高于极淡上限、0.94 低于极浓下限，均不命中极端分支，归 NORMAL 不走兜底。
    @Test
    fun `浓度 零点零六 与 零点九四 落在正常段`() {
        val low = host.resolve(BlankInput(5.0, 0.6, 0.06, listOf(0.7, 0.5))).stats
        val high = host.resolve(BlankInput(5.0, 0.6, 0.94, listOf(0.7, 0.5))).stats
        assertEquals(BlankKind.NORMAL, low.kind)
        assertEquals(BlankKind.NORMAL, high.kind)
    }

    @Test
    fun `空样本快照不可渲染`() {
        val stats = host.resolve(BlankInput(5.0, 0.5, 0.5, emptyList())).stats
        assertTrue(!stats.renderable())
    }

    @Test
    fun `空样本数值字段归零不抛异常`() {
        val stats = host.resolve(BlankInput(5.0, 0.5, 0.5, emptyList())).stats
        assertEquals(0.0, stats.centerConcentration, 1e-6)
        assertEquals(0.0, stats.haloRadius, 1e-6)
        assertEquals(0, stats.validSampleCount)
    }

    @Test
    fun `全 NaN 快照不抛异常且样本数为零`() {
        val stats = host.resolve(BlankInput(5.0, 0.6, 0.5, listOf(Double.NaN))).stats
        assertEquals(0, stats.validSampleCount)
        assertNotNull(stats.message)
    }

    @Test
    fun `极浓浓度封顶为一`() {
        val stats = host.resolve(BlankInput(5.0, 0.9, 1.4, listOf(0.9, 0.9))).stats
        assertEquals(1.0, stats.concentration, 1e-6)
        assertEquals(1.0, stats.centerConcentration, 1e-6)
    }

    @Test
    fun `极淡浓度托底为零`() {
        val stats = host.resolve(BlankInput(5.0, 0.2, -0.3, listOf(0.1, 0.1))).stats
        assertEquals(0.0, stats.concentration, 1e-6)
    }

    @Test
    fun `同一输入两次解析快照相等即幂等`() {
        val input = BlankInput(5.0, 0.6, 0.5, listOf(0.7, 0.5))
        val first = host.resolve(input).stats
        val second = host.resolve(input).stats
        assertEquals(first, second)
    }

    @Test
    fun `正常样本归类 NORMAL 且不走兜底`() {
        val stats = host.resolve(BlankInput(5.0, 0.6, 0.5, listOf(0.7, 0.5))).stats
        assertEquals(BlankKind.NORMAL, stats.kind)
        assertTrue(!stats.needsFallback())
    }

    @Test
    fun `单滴中心浓度等于该滴取值`() {
        val stats = host.resolve(BlankInput(5.0, 0.6, 0.5, listOf(0.7))).stats
        assertEquals(0.7, stats.centerConcentration, 1e-6)
    }

    @Test
    fun `半径零外晕半径为零`() {
        val stats = host.resolve(BlankInput(0.0, 0.6, 0.5, listOf(0.5, 0.4))).stats
        assertEquals(0.0, stats.haloRadius, 1e-6)
    }

    @Test
    fun `快照所有字段均有确定值`() {
        val stats = host.resolve(BlankInput(5.0, 0.5, 0.5, emptyList())).stats
        assertNotNull(stats.message)
        assertNotNull(stats.kind)
        assertTrue(stats.radius >= 0.0)
    }
}
