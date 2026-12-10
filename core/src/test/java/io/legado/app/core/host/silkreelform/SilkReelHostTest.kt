package io.legado.app.core.host.silkreelform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 丝车形制推算测试：覆盖正常换算、0/1/极大/NaN 边界、非法入参、幂等与空态。
 */
class SilkReelHostTest {

    private fun model(
        count: Int = 100,
        rate: Double = 0.3,
        circumference: Double = 1.0,
        target: Double = 0.0
    ) = SilkReelModel(count, rate, circumference, target)

    @Test
    fun `正常换算 百茧三成 周长一米 丝长四万五千米`() {
        val stats = SilkReelHost.calculate(model())
        assertEquals(SilkReelStats.OK, stats.errorCode)
        assertEquals(45000.0, stats.usableLength, 1e-6)
        assertEquals(45000.0, stats.reelTurns, 1e-6)
    }

    @Test
    fun `单茧半成丝长七百五十米`() {
        val stats = SilkReelHost.calculate(model(count = 1, rate = 0.5))
        assertEquals(750.0, stats.usableLength, 1e-6)
    }

    @Test
    fun `圈数按周长相除 两米周长折半`() {
        val stats = SilkReelHost.calculate(model(count = 10, rate = 0.2, circumference = 2.0))
        assertEquals(3000.0, stats.usableLength, 1e-6)
        assertEquals(1500.0, stats.reelTurns, 1e-6)
    }

    @Test
    fun `需茧量向上取整 不足一枚按一枚`() {
        val stats = SilkReelHost.calculate(model(rate = 0.5, target = 1000.0))
        // 单茧 750 米，1000 / 750 = 1.333，向上取整 2 枚
        assertEquals(2, stats.cocoonsNeeded)
    }

    @Test
    fun `零茧数属合法空产 丝长为零`() {
        val stats = SilkReelHost.calculate(model(count = 0))
        assertEquals(SilkReelStats.OK, stats.errorCode)
        assertEquals(0.0, stats.usableLength, 1e-6)
    }

    @Test
    fun `单枚茧为合法下界`() {
        val stats = SilkReelHost.calculate(model(count = 1))
        assertEquals(SilkReelStats.OK, stats.errorCode)
    }

    @Test
    fun `周长超上限退回周长错误码`() {
        val stats = SilkReelHost.calculate(model(circumference = 200.0))
        assertEquals(SilkReelStats.ERR_CIRCUMFERENCE, stats.errorCode)
    }

    @Test
    fun `负茧数退回计数错误码`() {
        val stats = SilkReelHost.calculate(model(count = -1))
        assertEquals(SilkReelStats.ERR_COUNT_NEGATIVE, stats.errorCode)
    }

    @Test
    fun `茧层率超过一退回比例错误码`() {
        val stats = SilkReelHost.calculate(model(rate = 1.5))
        assertEquals(SilkReelStats.ERR_RATE_OUT_OF_RANGE, stats.errorCode)
    }

    @Test
    fun `茧层率低于零退回比例错误码`() {
        val stats = SilkReelHost.calculate(model(rate = -0.2))
        assertEquals(SilkReelStats.ERR_RATE_OUT_OF_RANGE, stats.errorCode)
    }

    @Test
    fun `周长为零前置拦截 不触发除零`() {
        val stats = SilkReelHost.calculate(model(circumference = 0.0))
        assertEquals(SilkReelStats.ERR_CIRCUMFERENCE, stats.errorCode)
        assertEquals(0.0, stats.reelTurns, 1e-6)
    }

    @Test
    fun `茧层率为 NaN 退回非数值错误码`() {
        val stats = SilkReelHost.calculate(model(rate = Double.NaN))
        assertEquals(SilkReelStats.ERR_NON_FINITE, stats.errorCode)
    }

    @Test
    fun `周长为 NaN 退回非数值错误码`() {
        val stats = SilkReelHost.calculate(model(circumference = Double.NaN))
        assertEquals(SilkReelStats.ERR_NON_FINITE, stats.errorCode)
    }

    @Test
    fun `目标长为负退回目标错误码`() {
        val stats = SilkReelHost.calculate(model(target = -5.0))
        assertEquals(SilkReelStats.ERR_TARGET, stats.errorCode)
    }

    @Test
    fun `同一份入参两次调用结果一致 幂等`() {
        val first = SilkReelHost.calculate(model())
        val second = SilkReelHost.calculate(model())
        assertEquals(first.usableLength, second.usableLength, 1e-6)
        assertEquals(first.cocoonsNeeded, second.cocoonsNeeded)
        assertEquals(first.reelTurns, second.reelTurns, 1e-6)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun `零茧层率丝长为零 不反推需茧量`() {
        val stats = SilkReelHost.calculate(model(rate = 0.0, target = 1000.0))
        assertEquals(0.0, stats.usableLength, 1e-6)
        assertEquals(0, stats.cocoonsNeeded)
    }

    @Test
    fun `结果字段全部非空`() {
        val stats = SilkReelHost.calculate(model())
        assertNotNull(stats.note)
        assertFalse(stats.note.isEmpty())
    }

    @Test
    fun `满框圈数预览 合法取整 非法归零`() {
        val valid = SilkReelHost.calculate(model(circumference = 1.5))
        assertEquals(30000, SilkReelHost.fullTurnPreview(valid))
        val invalid = SilkReelHost.calculate(model(circumference = 0.0))
        assertEquals(0, SilkReelHost.fullTurnPreview(invalid))
    }

    // 主路径：周长 0.1 为工程下界等号合法，百茧三成丝长回读四万五千米。
    @Test
    fun `周长零点一下限等号合法出单`() {
        val stats = SilkReelHost.calculate(model(circumference = 0.1))
        assertEquals(SilkReelStats.OK, stats.errorCode)
        assertEquals(45000.0, stats.usableLength, 1e-6)
    }

    // 边界：茧层率 1.0 为上限等号合法，单茧丝长回读一千五百米。
    @Test
    fun `层率一上限等号合法出单`() {
        val stats = SilkReelHost.calculate(model(count = 1, rate = 1.0))
        assertEquals(SilkReelStats.OK, stats.errorCode)
        assertEquals(1500.0, stats.usableLength, 1e-6)
    }
}
