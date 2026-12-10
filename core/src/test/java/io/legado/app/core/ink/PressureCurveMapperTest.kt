package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PressureCurveMapper] 压感 → 笔宽曲线映射状态机单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：四档映射、单调性抽样、钳下限 / 上限显式标记、压感越界拒绝、倒挂拒绝、零宽拒绝、
 * NaN / ±Inf 拒绝、非法曲线参数拒绝、幂等重复映射、档切换重算、边界 0/1、同一档重复一致。
 * 每条用例标注「改坏哪条生产规则会让它红」；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 * 宽度断言带 delta，不只断类型。
 */
class PressureCurveMapperTest {

    /** 数值比对容差：Double 笔宽算术推导允许的误差带。 */
    private val delta = 1e-6

    /** 默认夹具：下限 2.4、上限 8.0，区间宽 5.6，线性档。 */
    private val defaultConfig = PressureCurveConfig.Default

    /** 按档与参数构造夹具配置；区间沿用默认 2.4 → 8.0。 */
    private fun config(
        tier: CurveTier,
        curveParam: Double = 1.0,
        minWidth: Double = PressureCurveConfig.DEFAULT_MIN_WIDTH,
        maxWidth: Double = PressureCurveConfig.DEFAULT_MAX_WIDTH,
    ): PressureCurveConfig = PressureCurveConfig(
        minWidth = minWidth,
        maxWidth = maxWidth,
        tier = tier,
        curveParam = curveParam,
    )

    /** 取已映射态；非 [PressureCurveState.Mapped] 时断言失败，避免空宽继续往下断。 */
    private fun requireMapped(state: PressureCurveState): PressureCurveState.Mapped {
        assertTrue("应为 Mapped 已映射态，实得 $state", state is PressureCurveState.Mapped)
        return state as PressureCurveState.Mapped
    }

    /** 取钳下限态；非 [PressureCurveState.ClampedLow] 时断言失败。 */
    private fun requireClampedLow(state: PressureCurveState): PressureCurveState.ClampedLow {
        assertTrue("应为 ClampedLow 钳下限态，实得 $state", state is PressureCurveState.ClampedLow)
        return state as PressureCurveState.ClampedLow
    }

    /** 取钳上限态；非 [PressureCurveState.ClampedHigh] 时断言失败。 */
    private fun requireClampedHigh(state: PressureCurveState): PressureCurveState.ClampedHigh {
        assertTrue("应为 ClampedHigh 钳上限态，实得 $state", state is PressureCurveState.ClampedHigh)
        return state as PressureCurveState.ClampedHigh
    }

    /** 取拒绝态；非 [PressureCurveState.Rejected] 时断言失败。 */
    private fun requireRejected(state: PressureCurveState): PressureCurveState.Rejected {
        assertTrue("应为 Rejected 拒绝态，实得 $state", state is PressureCurveState.Rejected)
        return state as PressureCurveState.Rejected
    }

    // ---- 四档映射 ----

    /**
     * 线性档中位压感：分数 0.5，笔宽 = 2.4 + 0.5×5.6 = 5.2。
     * 改坏线性恒等（分数偏离 x）会让中位宽偏出 5.2 而红。
     */
    @Test
    fun linear_midPressure_mapsMidWidth() {
        val state = PressureCurveMapper.map(0.5, defaultConfig)
        val mapped = requireMapped(state)
        assertEquals(0.5, mapped.fraction, delta)
        assertEquals(5.2, mapped.width, delta)
        assertEquals(CurveTier.LINEAR, mapped.tier)
    }

    /**
     * 轻压感档（指数 0.5）：x=0.25 分数 = √0.25 = 0.5，宽 5.2；同压感线性档宽 3.8，
     * 前段更陡即低压感宽于线性。改坏 SOFT 指数方向会让两档大小关系反转而红。
     */
    @Test
    fun soft_frontSteeper_widthAboveLinear() {
        val soft = requireMapped(PressureCurveMapper.map(0.25, config(CurveTier.SOFT, 0.5)))
        val linear = requireMapped(PressureCurveMapper.map(0.25, defaultConfig))
        assertEquals(5.2, soft.width, delta)
        assertEquals(3.8, linear.width, delta)
        assertTrue("轻压感前段应宽于线性：${soft.width} > ${linear.width}", soft.width > linear.width)
    }

    /**
     * 重压感档（指数 2.0）：x=0.25 分数 = 0.0625，宽 2.75；同压感线性档宽 3.8，
     * 后段更陡即低压感窄于线性。改坏 HEAVY 指数方向会让两档大小关系反转而红。
     */
    @Test
    fun heavy_backSteeper_widthBelowLinear() {
        val heavy = requireMapped(PressureCurveMapper.map(0.25, config(CurveTier.HEAVY, 2.0)))
        val linear = requireMapped(PressureCurveMapper.map(0.25, defaultConfig))
        assertEquals(2.75, heavy.width, delta)
        assertEquals(3.8, linear.width, delta)
        assertTrue("重压感前段应窄于线性：${heavy.width} < ${linear.width}", heavy.width < linear.width)
    }

    /**
     * 恒定档忽略压感：0.2 与 0.8 都取区间中宽 5.2，两次结论一致。
     * 改坏恒定分数（随压感变化）会让两压感宽不一致而红。
     */
    @Test
    fun constant_ignoresPressure_midWidth() {
        val low = requireMapped(PressureCurveMapper.map(0.2, config(CurveTier.CONSTANT)))
        val high = requireMapped(PressureCurveMapper.map(0.8, config(CurveTier.CONSTANT)))
        assertEquals(5.2, low.width, delta)
        assertEquals(5.2, high.width, delta)
        assertEquals(low.width, high.width, delta)
    }

    /**
     * 单调性抽样：四档在 0.1 → 0.9 抽样列上笔宽单调不减（恒定档持平）。
     * 改出非单调曲线（分数随压感回落）会在相邻抽样点上断减而红。
     */
    @Test
    fun monotonicity_nonDecreasing_allTiers() {
        val pressures = listOf(0.1, 0.25, 0.4, 0.55, 0.7, 0.9)
        val tiers = listOf(
            config(CurveTier.LINEAR),
            config(CurveTier.SOFT, 0.5),
            config(CurveTier.HEAVY, 2.0),
            config(CurveTier.CONSTANT),
        )
        for (cfg in tiers) {
            var prev = Double.NEGATIVE_INFINITY
            for (p in pressures) {
                val width = requireMapped(PressureCurveMapper.map(p, cfg)).width
                assertTrue("档 ${cfg.tier} 应单调不减：$prev → $width", width >= prev - delta)
                prev = width
            }
        }
    }

    // ---- 边界钳制 ----

    /**
     * 边界 0：显式落 ClampedLow，宽等于配置下限 2.4，状态可复核钳位来源。
     * 改坏边界标记（把 0 当内部 Mapped）会让类型断言失败而红。
     */
    @Test
    fun zeroPressure_clampedToLowerBound_explicitMark() {
        val state = PressureCurveMapper.map(0.0, defaultConfig)
        val low = requireClampedLow(state)
        assertEquals(0.0, low.pressure, delta)
        assertEquals(PressureCurveConfig.DEFAULT_MIN_WIDTH, low.width, delta)
    }

    /**
     * 边界 1：显式落 ClampedHigh，宽等于配置上限 8.0，状态可复核钳位来源。
     * 改坏边界标记（把 1 当内部 Mapped）会让类型断言失败而红。
     */
    @Test
    fun onePressure_clampedToUpperBound_explicitMark() {
        val state = PressureCurveMapper.map(1.0, defaultConfig)
        val high = requireClampedHigh(state)
        assertEquals(1.0, high.pressure, delta)
        assertEquals(PressureCurveConfig.DEFAULT_MAX_WIDTH, high.width, delta)
    }

    /** 恒定档边界同样钳制：0 取下限、1 取上限，恒定只作用于内部压感。 */
    @Test
    fun constantTier_boundaries_stillClamped() {
        val cfg = config(CurveTier.CONSTANT)
        requireClampedLow(PressureCurveMapper.map(0.0, cfg))
        requireClampedHigh(PressureCurveMapper.map(1.0, cfg))
    }

    /** 内部压感映射宽严格落在区间开区间内：既不等于下限也不等于上限。 */
    @Test
    fun interiorWidth_strictlyInsideRange() {
        val mapped = requireMapped(PressureCurveMapper.map(0.5, defaultConfig))
        assertTrue("内部宽应大于下限", mapped.width > PressureCurveConfig.DEFAULT_MIN_WIDTH)
        assertTrue("内部宽应小于上限", mapped.width < PressureCurveConfig.DEFAULT_MAX_WIDTH)
    }

    // ---- 拒绝分支 ----

    /** 压感为负：拒绝并标 PRESSURE_OUT_OF_RANGE，原值随详情回显。 */
    @Test
    fun reject_pressureBelowZero() {
        val rejected = requireRejected(PressureCurveMapper.map(-0.1, defaultConfig))
        assertEquals(PressureCurveFailureReason.PRESSURE_OUT_OF_RANGE, rejected.reason)
        assertEquals(-0.1, rejected.pressure!!, delta)
        assertTrue("详情应非空带定位说明", rejected.detail.isNotEmpty())
    }

    /** 压感大于 1：拒绝并标 PRESSURE_OUT_OF_RANGE，不静默钳到上限。 */
    @Test
    fun reject_pressureAboveOne() {
        val rejected = requireRejected(PressureCurveMapper.map(1.1, defaultConfig))
        assertEquals(PressureCurveFailureReason.PRESSURE_OUT_OF_RANGE, rejected.reason)
        assertEquals(1.1, rejected.pressure!!, delta)
    }

    /** 宽档倒挂（min > max）：拒绝并标 WIDTH_RANGE_INVERTED，区间为空无可落值。 */
    @Test
    fun reject_invertedWidthRange() {
        val rejected = requireRejected(
            PressureCurveMapper.map(0.5, config(CurveTier.LINEAR, minWidth = 8.0, maxWidth = 2.4)),
        )
        assertEquals(PressureCurveFailureReason.WIDTH_RANGE_INVERTED, rejected.reason)
    }

    /** 零宽（下限 0）：拒绝并标 CONFIG_INVALID，笔宽必须为正有限。 */
    @Test
    fun reject_zeroWidth() {
        val rejected = requireRejected(
            PressureCurveMapper.map(0.5, config(CurveTier.LINEAR, minWidth = 0.0, maxWidth = 8.0)),
        )
        assertEquals(PressureCurveFailureReason.CONFIG_INVALID, rejected.reason)
    }

    /** 负宽：拒绝并标 CONFIG_INVALID，与零宽同属非法正宽闸。 */
    @Test
    fun reject_negativeWidth() {
        val rejected = requireRejected(
            PressureCurveMapper.map(0.5, config(CurveTier.LINEAR, minWidth = -1.0, maxWidth = 8.0)),
        )
        assertEquals(PressureCurveFailureReason.CONFIG_INVALID, rejected.reason)
    }

    /** NaN 压感：拒绝并标 NON_FINITE_INPUT，不进入区间比较。 */
    @Test
    fun reject_nanPressure() {
        val rejected = requireRejected(PressureCurveMapper.map(Double.NaN, defaultConfig))
        assertEquals(PressureCurveFailureReason.NON_FINITE_INPUT, rejected.reason)
    }

    /** +Infinity 压感：拒绝并标 NON_FINITE_INPUT。 */
    @Test
    fun reject_positiveInfinityPressure() {
        val rejected = requireRejected(PressureCurveMapper.map(Double.POSITIVE_INFINITY, defaultConfig))
        assertEquals(PressureCurveFailureReason.NON_FINITE_INPUT, rejected.reason)
    }

    /** -Infinity 压感：拒绝并标 NON_FINITE_INPUT。 */
    @Test
    fun reject_negativeInfinityPressure() {
        val rejected = requireRejected(PressureCurveMapper.map(Double.NEGATIVE_INFINITY, defaultConfig))
        assertEquals(PressureCurveFailureReason.NON_FINITE_INPUT, rejected.reason)
    }

    /** 轻压感指数越档（≥ 1）：拒绝并标 CONFIG_INVALID，退化为线性或非单调。 */
    @Test
    fun reject_invalidSoftExponent() {
        val rejected = requireRejected(PressureCurveMapper.map(0.5, config(CurveTier.SOFT, 1.0)))
        assertEquals(PressureCurveFailureReason.CONFIG_INVALID, rejected.reason)
    }

    /** 重压感指数越档（≤ 1）：拒绝并标 CONFIG_INVALID，不满足后段更陡。 */
    @Test
    fun reject_invalidHeavyExponent() {
        val rejected = requireRejected(PressureCurveMapper.map(0.5, config(CurveTier.HEAVY, 1.0)))
        assertEquals(PressureCurveFailureReason.CONFIG_INVALID, rejected.reason)
    }

    // ---- 幂等与档切换 ----

    /** 同一压感同一配置重复映射两次：结论逐字段相等，纯函数幂等。 */
    @Test
    fun idempotent_repeatSameMapping_equal() {
        val first = PressureCurveMapper.map(0.66, config(CurveTier.SOFT, 0.5))
        val second = PressureCurveMapper.map(0.66, config(CurveTier.SOFT, 0.5))
        assertEquals(first, second)
    }

    /**
     * 档切换：同压感线性与轻压感结果不同；切回轻压感后重复映射结果复现。
     * 改坏纯函数确定性（混入可变成员 / 随机源）会让重复结论发散而红。
     */
    @Test
    fun tierSwitch_recompute_thenRepeatStable() {
        val linear = PressureCurveMapper.map(0.4, config(CurveTier.LINEAR))
        val softFirst = PressureCurveMapper.map(0.4, config(CurveTier.SOFT, 0.5))
        val softSecond = PressureCurveMapper.map(0.4, config(CurveTier.SOFT, 0.5))
        assertTrue("档切换应改变映射宽", requireMapped(linear).width != requireMapped(softFirst).width)
        assertEquals(softFirst, softSecond)
    }

    /** 同一档连续多次映射：压感与宽逐次一致，无累计漂移。 */
    @Test
    fun sameTier_repeatMapping_consistent() {
        val widths = (1..5).map {
            requireMapped(PressureCurveMapper.map(0.7, config(CurveTier.HEAVY, 2.0))).width
        }
        widths.forEach { assertEquals("重复映射应一致", widths.first(), it, delta) }
    }

    /** 拒绝态详情非空且原因码可分流；配置类非法时压感字段原样回显。 */
    @Test
    fun rejected_stateCarriesReasonAndDetail() {
        val rejected = requireRejected(PressureCurveMapper.map(0.5, config(CurveTier.LINEAR, minWidth = 3.0, maxWidth = 2.0)))
        assertTrue("原因码不得为空", rejected.reason.name.isNotEmpty())
        assertTrue("详情应带非法区间定位", rejected.detail.contains("minWidth"))
        assertEquals(0.5, rejected.pressure!!, delta)
    }
}
