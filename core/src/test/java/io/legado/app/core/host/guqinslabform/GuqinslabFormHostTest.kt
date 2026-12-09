package io.legado.app.core.host.guqinslabform

import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_NONFINITE
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_NEGATIVE
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_ZERO_LENGTH
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_OUT_OF_BOUNDS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 琴体形制测试：主路径推算给具体值，边界 / 非法入参走错误码，空态与幂等各有覆盖。
 * 校验顺序见 Host 注释：全缺 → 非有限 → 负值 → 零长 → 越界 → 贴界降级 → 就绪。
 */
class GuqinslabFormHostTest {

    private val host = GuqinslabFormHost()

    private fun spec(length: Double, shoulder: Double, thick: Double) =
        GuqinslabFormSpec(length, shoulder, thick, 0L)

    private fun measureOf(state: GuqinslabFormState): GuqinslabFormMeasure? = when (state) {
        is GuqinslabFormState.Ready -> state.measure
        is GuqinslabFormState.Degraded -> state.measure
        is GuqinslabFormState.Empty -> null
        is GuqinslabFormState.Failed -> null
    }

    @Test
    fun `正常形制推算出具体面积容积弦长`() {
        val state = host.resolve(spec(120.0, 20.0, 6.0))
        assertTrue(state is GuqinslabFormState.Ready)
        val measure = measureOf(state)!!
        assertEquals(2400.0, measure.panelAreaCm2, 1e-9)
        assertEquals(1440.0, measure.cavityVolumeCm3, 1e-9)
        assertEquals(86.4, measure.effectiveStringLengthCm, 1e-9)
    }

    @Test
    fun `板厚毫米换算厘米入容积`() {
        val measure = measureOf(host.resolve(spec(100.0, 15.0, 10.0)))!!
        assertEquals(1500.0, measure.panelAreaCm2, 1e-9)
        assertEquals(1500.0, measure.cavityVolumeCm3, 1e-9)
    }

    @Test
    fun `有效弦长按七成二系数估算`() {
        assertEquals(86.4, host.stringLengthOf(120.0), 1e-9)
        assertEquals(0.0, host.stringLengthOf(0.0), 1e-9)
    }

    @Test
    fun `非有限值返回失败码1001`() {
        val state = host.resolve(spec(Double.NaN, 20.0, 6.0))
        assertTrue(state is GuqinslabFormState.Failed)
        assertEquals(CODE_NONFINITE, (state as GuqinslabFormState.Failed).errorCode)
    }

    @Test
    fun `负面板厚返回失败码1002`() {
        val state = host.resolve(spec(120.0, 20.0, -2.0))
        assertTrue(state is GuqinslabFormState.Failed)
        assertEquals(CODE_NEGATIVE, (state as GuqinslabFormState.Failed).errorCode)
    }

    @Test
    fun `零琴长返回失败码1003`() {
        val state = host.resolve(spec(0.0, 20.0, 6.0))
        assertTrue(state is GuqinslabFormState.Failed)
        assertEquals(CODE_ZERO_LENGTH, (state as GuqinslabFormState.Failed).errorCode)
    }

    @Test
    fun `琴长超上限返回失败码1004`() {
        val state = host.resolve(spec(150.0, 20.0, 6.0))
        assertTrue(state is GuqinslabFormState.Failed)
        assertEquals(CODE_OUT_OF_BOUNDS, (state as GuqinslabFormState.Failed).errorCode)
    }

    @Test
    fun `肩宽过窄返回失败码1004`() {
        val state = host.resolve(spec(120.0, 5.0, 6.0))
        assertEquals(CODE_OUT_OF_BOUNDS, (state as GuqinslabFormState.Failed).errorCode)
    }

    @Test
    fun `板厚超上限返回失败码1004`() {
        val state = host.resolve(spec(120.0, 20.0, 20.0))
        assertEquals(CODE_OUT_OF_BOUNDS, (state as GuqinslabFormState.Failed).errorCode)
    }

    @Test
    fun `贴边界入参走降级态`() {
        val state = host.resolve(spec(60.0, 20.0, 6.0))
        assertTrue(state is GuqinslabFormState.Degraded)
        val measure = measureOf(state)!!
        assertTrue(measure.isOk)
    }

    @Test
    fun `三项全NaN走入空态`() {
        val state = host.resolve(spec(Double.NaN, Double.NaN, Double.NaN))
        assertTrue(state is GuqinslabFormState.Empty)
    }

    @Test
    fun `同规格两次推算结果一致幂等`() {
        val first = host.resolve(spec(120.0, 20.0, 6.0))
        val second = host.resolve(spec(120.0, 20.0, 6.0))
        assertEquals(measureOf(first), measureOf(second))
    }

    @Test
    fun `空批统计返回全零快照`() {
        val stats = GuqinslabFormStats()
        val snapshot = stats.snapshot()
        assertEquals(0, snapshot.totalCount)
        assertEquals(0.0, snapshot.okRatio, 1e-9)
        assertEquals(GuqinslabFormStats.Empty, snapshot)
    }

    @Test
    fun `统计按通过失败分流计数`() {
        val stats = GuqinslabFormStats()
        stats.add(measureOf(host.resolve(spec(120.0, 20.0, 6.0)))!!)
        stats.add(GuqinslabFormMeasure.Empty.copy(errorCode = CODE_OUT_OF_BOUNDS, message = "越界"))
        val snapshot = stats.snapshot()
        assertEquals(2, snapshot.totalCount)
        assertEquals(1, snapshot.readyCount)
        assertEquals(1, snapshot.failedCount)
        assertFalse(stats.isAllPass())
    }

    @Test
    fun `琴长为零肩宽比记零防除零`() {
        assertEquals(0.0, host.shoulderRatio(0.0, 20.0), 1e-9)
        assertEquals(0.16666666666666666, host.shoulderRatio(120.0, 20.0), 1e-9)
    }
}
