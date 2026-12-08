package io.legado.app.core.host.triphammerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 碓身形制宿主测试：正例 / 边界 / 非法 / 空态 / 幂等五类齐。
 * 口径：水碓舂捣工艺，只验形制换算，不碰水磨、砻谷、药碾、辘轳。
 */
class TriphammerFormHostTest {

    private val host = TriphammerFormHost()

    private fun ready(state: TriphammerFormState): TriphammerFormState.Ready =
        state as TriphammerFormState.Ready

    private fun invalid(state: TriphammerFormState): TriphammerFormState.Invalid =
        state as TriphammerFormState.Invalid

    @Test
    fun `合格形制进入 Ready 态`() {
        val state = host.evaluate(1.0, 3.0, 20.0, 12.0)
        assertTrue(state is TriphammerFormState.Ready)
    }

    @Test
    fun `抬锤角落在 0 到 90 度之间`() {
        val r = ready(host.evaluate(1.0, 3.0, 20.0, 12.0))
        assertTrue(r.angleDeg > 0.0)
        assertTrue(r.angleDeg < 90.0)
    }

    @Test
    fun `单次冲击功为正`() {
        val r = ready(host.evaluate(1.0, 3.0, 20.0, 12.0))
        assertTrue(r.impactEnergyJ > 0.0)
    }

    @Test
    fun `单凸轮频次等于额定转速`() {
        val r = ready(host.evaluate(1.0, 3.0, 20.0, 12.0))
        assertEquals(12.0, r.strokesPerMinute, 1e-9)
    }

    @Test
    fun `半径取下限仍合格`() {
        val state = host.evaluate(TRIPHAMMER_FORM_RADIUS_MIN, 3.0, 20.0, 12.0)
        assertTrue(state is TriphammerFormState.Ready)
    }

    @Test
    fun `半径取上限仍合格`() {
        val state = host.evaluate(TRIPHAMMER_FORM_RADIUS_MAX, 8.0, 20.0, 12.0)
        assertTrue(state is TriphammerFormState.Ready)
    }

    @Test
    fun `半径为零判越界`() {
        val state = host.evaluate(0.0, 3.0, 20.0, 12.0)
        assertEquals(TriphammerFormCode.RADIUS_INVALID, invalid(state).code)
    }

    @Test
    fun `半径极巨判越界`() {
        val state = host.evaluate(9999.0, 8.0, 20.0, 12.0)
        assertEquals(TriphammerFormCode.RADIUS_INVALID, invalid(state).code)
    }

    @Test
    fun `杆长为零判越界`() {
        val state = host.evaluate(1.0, 0.0, 20.0, 12.0)
        assertEquals(TriphammerFormCode.LEVER_INVALID, invalid(state).code)
    }

    @Test
    fun `碓头重为负判越界`() {
        val state = host.evaluate(1.0, 3.0, -5.0, 12.0)
        assertEquals(TriphammerFormCode.HEAD_INVALID, invalid(state).code)
    }

    @Test
    fun `参数含 NaN 判非有限`() {
        val state = host.evaluate(Double.NaN, 3.0, 20.0, 12.0)
        assertEquals(TriphammerFormCode.NOT_FINITE, invalid(state).code)
    }

    @Test
    fun `轮径大于杆长判几何无效`() {
        val state = host.evaluate(3.0, 1.0, 20.0, 12.0)
        assertEquals(TriphammerFormCode.GEOMETRY_INVALID, invalid(state).code)
    }

    @Test
    fun `额定转速为零判越界`() {
        val state = host.evaluate(1.0, 3.0, 20.0, 0.0)
        assertEquals(TriphammerFormCode.RPM_INVALID, invalid(state).code)
    }

    @Test
    fun `空规格落 Empty 态`() {
        val state = host.evaluate(TriphammerFormSpec.Empty)
        assertTrue(state is TriphammerFormState.Empty)
    }

    @Test
    fun `两次求值幂等一致`() {
        val first = ready(host.evaluate(1.0, 3.0, 20.0, 12.0))
        val second = ready(host.evaluate(1.0, 3.0, 20.0, 12.0))
        assertEquals(first.angleDeg, second.angleDeg, 1e-12)
        assertEquals(first.impactEnergyJ, second.impactEnergyJ, 1e-12)
        assertEquals(first.strokesPerMinute, second.strokesPerMinute, 1e-12)
    }

    @Test
    fun `对象入口与裸参入口等价`() {
        val bySpec = host.evaluate(TriphammerFormSpec(1.0, 3.0, 20.0, 12.0))
        val byArgs = host.evaluate(1.0, 3.0, 20.0, 12.0)
        assertEquals(bySpec::class, byArgs::class)
    }

    // 主路径：杆长 0.1、重 0.5、转速 1.0 压各自下限等号，合法入算。
    @Test
    fun `all lower bounds equal pass ready`() {
        val state = host.evaluate(
            TRIPHAMMER_FORM_RADIUS_MIN,
            TRIPHAMMER_FORM_LEVER_MIN,
            TRIPHAMMER_FORM_WEIGHT_MIN,
            TRIPHAMMER_FORM_RPM_MIN,
        )
        assertTrue(state is TriphammerFormState.Ready)
    }

    // 边界：轮径恰等于杆长等号，几何成立，不判几何无效。
    @Test
    fun `radius equal lever geometry valid`() {
        val state = host.evaluate(1.0, 1.0, 20.0, 12.0)
        assertTrue(state is TriphammerFormState.Ready)
        assertEquals(90.0, ready(state).angleDeg, 1e-6)
    }
}
