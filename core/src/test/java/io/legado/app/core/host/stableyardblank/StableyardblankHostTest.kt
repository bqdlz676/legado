package io.legado.app.core.host.stableyardblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底宿主测试（JUnit4）。
 * 覆盖：六类输入各自的回收值与错误码、未知种类、极大极小值、NaN 入口归一、
 * 边界区间、幂等、空态与批量汇总。断言落到回收值、稳定性与错误码。
 */
class StableyardblankHostTest {

    private val host = StableyardblankHost()

    @Test
    fun `空马具按零值兜底对象确定非空`() {
        val state = host.resolve(BlankKind.EMPTY_TACK, 0.0)
        assertEquals(BlankCode.FALLBACK_EMPTY, state.code)
        assertEquals(0.0, state.repaired, 1e-9)
        assertFalse(state.stable)
    }

    @Test
    fun `零驮载保留零值且标记稳定`() {
        val state = host.resolve(BlankKind.ZERO_LOAD, 0.0)
        assertEquals(BlankCode.FALLBACK_ZERO, state.code)
        assertEquals(0.0, state.repaired, 1e-9)
        assertTrue(state.stable)
    }

    @Test
    fun `负肩高回收到合法下限`() {
        val state = host.resolve(BlankKind.NEGATIVE_SHOULDER, -30.0)
        assertEquals(BlankCode.FALLBACK_NEGATIVE, state.code)
        assertEquals(80.0, state.repaired, 1e-9)
        assertTrue(state.stable)
    }

    @Test
    fun `参数全 NaN 按零值兜底不崩溃`() {
        val state = host.resolve(BlankKind.ALL_NAN, Double.NaN)
        assertEquals(BlankCode.FALLBACK_NAN, state.code)
        assertEquals(0.0, state.repaired, 1e-9)
    }

    @Test
    fun `极巨输入截断到上限`() {
        val state = host.resolve(BlankKind.OVERSIZE, 500.0)
        assertEquals(BlankCode.FALLBACK_OVERSIZE, state.code)
        assertEquals(200.0, state.repaired, 1e-9)
    }

    @Test
    fun `极微输入回收到下限`() {
        val state = host.resolve(BlankKind.UNDERSIZE, 10.0)
        assertEquals(BlankCode.FALLBACK_UNDERSIZE, state.code)
        assertEquals(80.0, state.repaired, 1e-9)
    }

    @Test
    fun `六类种类与结果码一一对应`() {
        assertEquals(BlankCode.FALLBACK_EMPTY, host.resolve(BlankKind.EMPTY_TACK, 0.0).code)
        assertEquals(BlankCode.FALLBACK_ZERO, host.resolve(BlankKind.ZERO_LOAD, 0.0).code)
        assertEquals(BlankCode.FALLBACK_NEGATIVE, host.resolve(BlankKind.NEGATIVE_SHOULDER, -1.0).code)
        assertEquals(BlankCode.FALLBACK_NAN, host.resolve(BlankKind.ALL_NAN, Double.NaN).code)
        assertEquals(BlankCode.FALLBACK_OVERSIZE, host.resolve(BlankKind.OVERSIZE, 999.0).code)
        assertEquals(BlankCode.FALLBACK_UNDERSIZE, host.resolve(BlankKind.UNDERSIZE, -999.0).code)
    }

    @Test
    fun `未知种类返回未知码零值`() {
        val state = host.resolveUnknown(5.0)
        assertEquals(BlankCode.UNKNOWN_KIND, state.code)
        assertEquals(0.0, state.repaired, 1e-9)
    }

    @Test
    fun `同种类同原始值两次解析一致幂等`() {
        val first = host.resolve(BlankKind.OVERSIZE, 300.0)
        val second = host.resolve(BlankKind.OVERSIZE, 300.0)
        assertEquals(first.repaired, second.repaired, 1e-9)
        assertEquals(first.code, second.code)
        assertEquals(first.stable, second.stable)
    }

    @Test
    fun `六种种类汉文名均非空`() {
        for (kind in BlankKind.values()) {
            assertTrue(kind.label.isNotEmpty())
        }
    }

    @Test
    fun `每条兜底说明文案非空`() {
        for (kind in BlankKind.values()) {
            assertTrue(host.resolve(kind, 1.0).note.isNotEmpty())
        }
    }

    @Test
    fun `十亿量级极巨值不溢出截断上限`() {
        val state = host.resolve(BlankKind.OVERSIZE, 1.0e9)
        assertEquals(200.0, state.repaired, 1e-9)
    }

    @Test
    fun `负十亿量级极微值回收到下限`() {
        val state = host.resolve(BlankKind.UNDERSIZE, -1.0e9)
        assertEquals(80.0, state.repaired, 1e-9)
    }

    @Test
    fun `恰在上限视为合法区间内`() {
        assertTrue(host.isWithinBounds(200.0))
        assertTrue(host.isWithinBounds(80.0))
        assertFalse(host.isWithinBounds(200.1))
    }

    @Test
    fun `空状态对象确定数值归零`() {
        val empty = host.emptyState()
        assertEquals(0.0, empty.repaired, 1e-9)
        assertEquals(BlankCode.UNKNOWN_KIND, empty.code)
    }

    @Test
    fun `批量兜底按种类计数汇总`() {
        val states = host.resolveAll(
            listOf(
                BlankKind.EMPTY_TACK to 0.0,
                BlankKind.ZERO_LOAD to 0.0,
                BlankKind.NEGATIVE_SHOULDER to -1.0,
                BlankKind.ALL_NAN to Double.NaN,
                BlankKind.OVERSIZE to 300.0,
                BlankKind.UNDERSIZE to 5.0
            )
        )
        val stats = BlankStats.fromStates(states)
        assertEquals(6, stats.samples)
        assertEquals(1, stats.emptyTackCount)
        assertEquals(1, stats.zeroLoadCount)
        assertEquals(1, stats.negativeShoulderCount)
        assertEquals(1, stats.allNanCount)
        assertEquals(1, stats.oversizeCount)
        assertEquals(1, stats.undersizeCount)
    }

    @Test
    fun `空统计件计数与累加全零`() {
        assertEquals(0, BlankStats.Empty.samples)
        assertEquals(0.0, BlankStats.Empty.repairedSum, 1e-9)
    }

    // 主路径：数值恰为回收下限 80.0 等号，落在合法区间内，归空马具复核支路，不判极微。
    @Test
    fun `lower bound equal classifies in range`() {
        assertEquals(BlankKind.EMPTY_TACK, host.classify(BlankBounds.LOWER))
        assertTrue(host.isWithinBounds(BlankBounds.LOWER))
    }

    // 边界：数值恰为回收上限 200.0 等号，落在合法区间内，归空马具复核支路，不判极巨。
    @Test
    fun `upper bound equal classifies in range`() {
        assertEquals(BlankKind.EMPTY_TACK, host.classify(BlankBounds.UPPER))
        assertTrue(host.isWithinBounds(BlankBounds.UPPER))
    }
}
