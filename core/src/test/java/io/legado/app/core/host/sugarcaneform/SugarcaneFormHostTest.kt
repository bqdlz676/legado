package io.legado.app.core.host.sugarcaneform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蔗料形制核算测试：覆盖正常公式、越界错误码、幂等、空态与汇总口径。
 * 断言口径与 Host 内常数一一对应，常数调整时本类随之复核。
 */
class SugarcaneFormHostTest {

    private companion object {
        const val DELTA = 1e-9
    }

    @Test
    fun `正常核算返回合格模型`() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.12, 0.25)
        assertTrue(model.isValid)
        assertEquals(SugarcaneFormModel.CODE_OK, model.errorCode)
    }

    @Test
    fun `可榨汁量按三榨系数折算`() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.12, 0.25)
        assertEquals(637.5, model.juiceAvailable, DELTA)
    }

    @Test
    fun `出糖率按澄清结晶两道留存折算`() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.12, 0.25)
        assertEquals(0.12 * 0.92 * 0.85, model.sugarYield, DELTA)
    }

    @Test
    fun `蔗渣量带残留水分上浮`() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.12, 0.25)
        assertEquals(280.0, model.bagasse, DELTA)
    }

    @Test
    fun `重量为零返回重量非法码`() {
        val model = SugarcaneFormHost.calculate(0.0, 0.12, 0.25)
        assertEquals(SugarcaneFormModel.CODE_WEIGHT_INVALID, model.errorCode)
    }

    @Test
    fun `负重量返回重量非法码`() {
        val model = SugarcaneFormHost.calculate(-12.0, 0.12, 0.25)
        assertEquals(SugarcaneFormModel.CODE_WEIGHT_INVALID, model.errorCode)
    }

    @Test
    fun `含糖率超过一返回越界码`() {
        val model = SugarcaneFormHost.calculate(1000.0, 1.2, 0.25)
        assertEquals(SugarcaneFormModel.CODE_SUGAR_OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun `含糖率为负返回越界码`() {
        val model = SugarcaneFormHost.calculate(1000.0, -0.01, 0.25)
        assertEquals(SugarcaneFormModel.CODE_SUGAR_OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun `纤维率超过一返回越界码`() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.12, 1.1)
        assertEquals(SugarcaneFormModel.CODE_FIBER_OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun `纤维率为负返回越界码`() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.12, -0.05)
        assertEquals(SugarcaneFormModel.CODE_FIBER_OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun `糖纤之和超过一返回物料矛盾码`() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.7, 0.5)
        assertEquals(SugarcaneFormModel.CODE_MATERIAL_CONFLICT, model.errorCode)
    }

    @Test
    fun `NaN 入参返回非有限码`() {
        val model = SugarcaneFormHost.calculate(Double.NaN, 0.12, 0.25)
        assertEquals(SugarcaneFormModel.CODE_NON_FINITE, model.errorCode)
    }

    @Test
    fun `无穷入参返回非有限码`() {
        val model = SugarcaneFormHost.calculate(1000.0, Double.POSITIVE_INFINITY, 0.25)
        assertEquals(SugarcaneFormModel.CODE_NON_FINITE, model.errorCode)
    }

    @Test
    fun `同一入参两次核算结果一致幂等`() {
        val first = SugarcaneFormHost.calculate(800.0, 0.10, 0.22)
        val second = SugarcaneFormHost.calculate(800.0, 0.10, 0.22)
        assertEquals(first, second)
    }

    @Test
    fun `非法模型推算字段全部归零`() {
        val model = SugarcaneFormHost.calculate(-1.0, 0.2, 0.2)
        assertEquals(0.0, model.juiceAvailable, DELTA)
        assertEquals(0.0, model.sugarYield, DELTA)
        assertEquals(0.0, model.bagasse, DELTA)
    }

    @Test
    fun `糖率纤维率皆零仍属合法边界`() {
        val model = SugarcaneFormHost.calculate(500.0, 0.0, 0.0)
        assertTrue(model.isValid)
        assertEquals(0.0, model.sugarYield, DELTA)
    }

    @Test
    fun `汇总只计合格捆并统计废弃数`() {
        val valid = SugarcaneFormHost.calculate(1000.0, 0.12, 0.25)
        val alsoValid = SugarcaneFormHost.calculate(600.0, 0.10, 0.20)
        val broken = SugarcaneFormHost.calculate(-5.0, 0.1, 0.1)
        val stats = SugarcaneFormStats.summarize(listOf(valid, alsoValid, broken))
        assertEquals(2, stats.qualifiedCount)
        assertEquals(1, stats.droppedCount)
    }

    @Test
    fun `出糖率分级优中薄`() {
        val high = SugarcaneFormHost.calculate(1000.0, 0.12, 0.25)
        val mid = SugarcaneFormHost.calculate(1000.0, 0.07, 0.25)
        val thin = SugarcaneFormHost.calculate(1000.0, 0.02, 0.25)
        assertEquals("优", SugarcaneFormHost.yieldGrade(high))
        assertEquals("中", SugarcaneFormHost.yieldGrade(mid))
        assertEquals("薄", SugarcaneFormHost.yieldGrade(thin))
    }

    @Test
    fun `空批次汇总各字段归零`() {
        val stats = SugarcaneFormStats.summarize(emptyList())
        assertEquals(0, stats.qualifiedCount)
        assertEquals(0.0, stats.totalSugar, DELTA)
        assertEquals(0.0, SugarcaneFormStats.juiceRate(stats), DELTA)
    }

    // 主路径：含糖率 1.0 压比率上限等号、纤维率 0.0，仍在闭区间内合法。
    @Test
    fun ratioUpperOneAccepted() {
        val model = SugarcaneFormHost.calculate(1000.0, 1.0, 0.0)
        assertTrue(model.isValid)
        assertEquals(SugarcaneFormModel.CODE_OK, model.errorCode)
    }

    // 边界：含糖与纤维之和恰为 1.0 等号，不判物料矛盾，合法落阶。
    @Test
    fun ratioSumOneEqualAccepted() {
        val model = SugarcaneFormHost.calculate(1000.0, 0.6, 0.4)
        assertTrue(model.isValid)
        assertEquals(SugarcaneFormModel.CODE_OK, model.errorCode)
    }
}
