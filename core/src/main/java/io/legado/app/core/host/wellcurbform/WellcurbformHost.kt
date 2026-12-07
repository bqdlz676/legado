package io.legado.app.core.host.wellcurbform

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.isFinite
import kotlin.math.min

/**
 * 井具折算宿主：只做纯函数折算，出 State 不出副作用。
 * 适用条件：入参为有限数值；任何越界都归到 Failed 归因码，不在调用链上抛异常。
 */
object WellcurbformHost {

    /** 正阈值：井径/井深/桶容/时间窗低于此值按非法处理，避开浮点零附近的噪声 */
    private const val POSITIVE_EPS = 1e-9

    /** 高径比深井分界：大于此值归深井 */
    private const val DEEP_RATIO = 2.0

    /** 高径比浅阔分界：小于此值归浅阔，二者之间为常规 */
    private const val WIDE_RATIO = 0.5

    /** 绳余紧张分界：余量小于此值归紧张 */
    private const val TIGHT_MARGIN = 2.0

    /**
     * 主入口：先总检有限性，再按字段顺序校验，最后折算。
     * 为什么先总检：NaN 参与比较恒为 false，若分段校验会漏网并感染后续算术。
     */
    fun dispatch(spec: WellcurbformSpec): WellcurbformState {
        if (!spec.diameterM.isFinite() || !spec.depthM.isFinite() ||
            !spec.bucketCapacityL.isFinite() || !spec.ropeLengthM.isFinite() ||
            !spec.workWindowMin.isFinite() || !spec.secondsPerDraw.isFinite()
        ) {
            return WellcurbformState.Failed(WellcurbformCode.NaNInput, "入参含 NaN 或无穷")
        }

        // 井径校验：必须为正；井径为零意味着井筒不存在，圆柱折算面积为零无意义
        if (spec.diameterM <= POSITIVE_EPS) {
            return WellcurbformState.Failed(WellcurbformCode.DiameterInvalid, "井径须为正有限值")
        }

        // 井深校验：必须为正；井深决定绳长余量与井容，零深即空井，归 DepthInvalid
        if (spec.depthM <= POSITIVE_EPS) {
            return WellcurbformState.Failed(WellcurbformCode.DepthInvalid, "井深须为正有限值")
        }

        // 桶容校验：必须为正；负桶容在物理上不存在，会拉低单次提水体积
        if (spec.bucketCapacityL <= POSITIVE_EPS) {
            return WellcurbformState.Failed(WellcurbformCode.CapacityInvalid, "桶容须为正有限值")
        }

        // 时间侧校验：作业窗与单吊耗时都必须为正；单吊耗时为零会使次数趋向无穷
        if (spec.workWindowMin <= POSITIVE_EPS || spec.secondsPerDraw <= POSITIVE_EPS) {
            return WellcurbformState.Failed(WellcurbformCode.TimeInvalid, "作业窗与单吊耗时须为正")
        }

        // 绳长校验：绳长须覆盖井深；余量为负意味着桶到不了水面，归 RopeShort
        if (spec.ropeLengthM < spec.depthM - POSITIVE_EPS) {
            return WellcurbformState.Failed(WellcurbformCode.RopeShort, "绳长不足井深")
        }

        // 井体容积：正圆柱折算 V=π(d/2)²h（立方米），乘 1000 转升。
        // 适用条件：井筒按圆柱近似；不规则井壁的偏差在本域不展开，留给上层校正。
        val radiusM = spec.diameterM / 2.0
        val wellVolumeL = PI * radiusM * radiusM * spec.depthM * 1000.0

        // 单次提水体积：桶容不能超过井内现存可提水量（此处以满井容积封顶）。
        // 为什么封顶：桶比井还大时，照抄桶容会得出一桶抽不干的虚高体积。
        val singleDrawL = min(spec.bucketCapacityL, wellVolumeL)

        // 绳索余量：绳长减井深；负值已在前置拦截，此处只做数值落账。
        val ropeMarginM = spec.ropeLengthM - spec.depthM

        // 日可提次分两路：时间路按作业窗折秒除以单吊耗时；水量路按井容积除以单次体积。
        // 两路取小：只看时间会在枯井里算出虚高次数，只看水量会忽略人力节奏。
        val windowSec = spec.workWindowMin * 60.0
        val byTime = floor(windowSec / spec.secondsPerDraw).toInt()
        val byWater = floor(wellVolumeL / singleDrawL).toInt()
        val dailyDrawCount = min(byTime, byWater).coerceAtLeast(0)

        // 填充率：桶容对井容积占比；井容积为正已由前置校验保证，不会除零。
        val fillRatio = spec.bucketCapacityL / wellVolumeL

        // 井壁周长：π·d，供上层估算桶与井壁的径向间隙，不参与体积折算。
        val circumferenceM = PI * spec.diameterM

        // 高径比：井深/井径；井径为正已保，除零安全。
        val aspectRatio = spec.depthM / spec.diameterM

        // 装满一井桶数：井容积/桶容向上取整；桶容为正已保，除零安全。
        val bucketsToFillWell = ceil(wellVolumeL / spec.bucketCapacityL).toInt()

        // 日提水总量：单次体积乘日次数；次数为零（枯井或窗过短）时总量自然落零。
        val dailyWaterL = singleDrawL * dailyDrawCount

        // 每米水深水量：井容积/井深；井深为正已保，除零安全。
        val waterPerMeterL = wellVolumeL / spec.depthM

        // 桶容折合水深：桶容（升转立方米）除以井筒截面积；截面积为正已保。
        val areaM2 = PI * radiusM * radiusM
        val bucketFillDepthM = (spec.bucketCapacityL / 1000.0) / areaM2

        val shape = shapeOf(aspectRatio)
        val marginGrade = marginOf(ropeMarginM)
        val feasibility = feasibilityOf(fillRatio, marginGrade)

        val result = WellcurbformResult(
            wellVolumeL = wellVolumeL,
            singleDrawL = singleDrawL,
            ropeMarginM = ropeMarginM,
            dailyDrawCount = dailyDrawCount,
            fillRatio = fillRatio,
            circumferenceM = circumferenceM,
            aspectRatio = aspectRatio,
            bucketsToFillWell = bucketsToFillWell,
            dailyWaterL = dailyWaterL,
            shape = shape,
            marginGrade = marginGrade,
            waterPerMeterL = waterPerMeterL,
            bucketFillDepthM = bucketFillDepthM,
            feasibility = feasibility,
            diameterM = spec.diameterM,
            depthM = spec.depthM
        )
        return WellcurbformState.Ready(result, WellcurbformCode.Ok)
    }

    /**
     * 井形归类：高径比自上而下匹配；分界点归属按 Deep/Standard/Wide 顺序写死。
     */
    private fun shapeOf(aspectRatio: Double): WellcurbformShape {
        return when {
            aspectRatio > DEEP_RATIO -> WellcurbformShape.Deep
            aspectRatio < WIDE_RATIO -> WellcurbformShape.Wide
            else -> WellcurbformShape.Standard
        }
    }

    /**
     * 绳余分级：余量为负已被前置校验拦截，这里只判宽裕与紧张两档。
     */
    private fun marginOf(ropeMarginM: Double): WellcurbformMargin {
        return if (ropeMarginM >= TIGHT_MARGIN) WellcurbformMargin.Ample else WellcurbformMargin.Tight
    }

    /**
     * 可行性建议：桶容占比过半先判桶大；桶适配但绳紧判绳紧；其余可行。
     * 为什么桶优先于绳：桶过大直接抽干井水，影响的是水量口径，优先级高于操作节奏。
     */
    private fun feasibilityOf(fillRatio: Double, marginGrade: WellcurbformMargin): WellcurbformFeasibility {
        if (fillRatio > 0.5) {
            return WellcurbformFeasibility.BucketWide
        }
        if (marginGrade == WellcurbformMargin.Tight) {
            return WellcurbformFeasibility.RopeTight
        }
        return WellcurbformFeasibility.Feasible
    }

    /**
     * 批量汇总：逐条走同一校验链路，只累计成功条目；失败条目不计入均值，避免脏值拉偏。
     * 适用条件：调用方需要一次试算多组井具；空列表返回零档汇总。
     */
    fun summarize(specs: List<WellcurbformSpec>): WellcurbformSummary {
        var totalWaterL = 0.0
        var totalDrawL = 0.0
        var entries = 0
        var feasible = 0
        for (spec in specs) {
            val state = dispatch(spec)
            if (state is WellcurbformState.Ready) {
                val result = state.result
                totalWaterL += result.dailyWaterL
                totalDrawL += result.singleDrawL
                entries += 1
                if (result.feasibility == WellcurbformFeasibility.Feasible) {
                    feasible += 1
                }
            }
        }
        val averageDrawL = if (entries == 0) 0.0 else totalDrawL / entries
        return WellcurbformSummary(
            totalWaterL = totalWaterL,
            averageDrawL = averageDrawL,
            entries = entries,
            feasible = feasible
        )
    }

    /**
     * 便捷重载：单个 double 包成 spec，便于上层快速试算；内部仍走同一校验链路。
     */
    fun dispatch(
        diameterM: Double,
        depthM: Double,
        bucketCapacityL: Double,
        ropeLengthM: Double
    ): WellcurbformState = dispatch(
        WellcurbformSpec(
            diameterM = diameterM,
            depthM = depthM,
            bucketCapacityL = bucketCapacityL,
            ropeLengthM = ropeLengthM
        )
    )

    /**
     * 纯折算视图：对已校验通过的入参复算日提水总量，供统计件汇总。
     * 适用条件：调用方已确认入参在界内；本函数不重复校验，避免双份归因。
     */
    fun estimateDailyWater(
        diameterM: Double,
        depthM: Double,
        bucketCapacityL: Double,
        workWindowMin: Double,
        secondsPerDraw: Double
    ): Double {
        val radiusM = diameterM / 2.0
        val wellVolumeL = PI * radiusM * radiusM * depthM * 1000.0
        val singleDrawL = min(bucketCapacityL, wellVolumeL)
        val byTime = floor(workWindowMin * 60.0 / secondsPerDraw).toInt()
        val byWater = floor(wellVolumeL / singleDrawL).toInt()
        val count = min(byTime, byWater).coerceAtLeast(0)
        return singleDrawL * count
    }
}
