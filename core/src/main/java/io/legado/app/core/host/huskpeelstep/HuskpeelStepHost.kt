package io.legado.app.core.host.huskpeelstep

/**
 * 碾米分阶宿主：按流水顺序逐道闸门判定落阶，再按白度定精度档位。
 * 为什么边界归高阶：临界达标即放行，避免同一批粮在相邻两道工序间反复回阶；
 * 同参数重复判定必须得到同一结果（幂等），这一边界归属在测试里逐条断言。
 */
class HuskpeelStepHost {

    private var resolvedCount: Int = 0
    private var failedCount: Int = 0
    private var lastOutcome: HuskpeelStepOutcome = emptyOutcome()

    // 各工序落阶条数与各档位条数，供统计快照读取；长度与枚举 order 一一对应。
    private var stageCounts: Array<Int> = Array(5) { 0 }
    private var tierCounts: Array<Int> = Array(4) { 0 }

    /**
     * 入口：判定一批粮的工序与档位；非法入参收敛到 Failed，不抛异常。
     * 校验先于闸门落阶，非法指标在进入工序比较前被拦下，避免越界水分/比率误判成可放行的工序阶段。
     */
    fun resolve(spec: HuskpeelStepSpec): HuskpeelStepState {
        val err = validate(spec)
        if (err != HuskpeelStepErr.OK) {
            resolvedCount += 1
            failedCount += 1
            return HuskpeelStepState.Failed(err.code, err.label)
        }
        val stage = resolveStage(spec)
        val tierPair = resolveTier(spec.whitenessPct)
        val gateReport = buildGateReport(spec)
        val gatesPassed = countPassed(gateReport)
        val outcome = HuskpeelStepOutcome(
            errCode = HuskpeelStepErr.OK.code,
            errLabel = HuskpeelStepErr.OK.label,
            stage = stage,
            tier = tierPair.first,
            stageOrder = stage.order,
            tierOrder = tierPair.first.order,
            boundaryHit = tierPair.second,
            gatesPassed = gatesPassed,
            nextStageLabel = nextStageLabel(stage)
        )
        resolvedCount += 1
        stageCounts[stage.order] += 1
        tierCounts[tierPair.first.order] += 1
        lastOutcome = outcome
        return if (tierPair.second) {
            HuskpeelStepState.Degraded(outcome)
        } else {
            HuskpeelStepState.Ready(outcome)
        }
    }

    /** 校验：先拦 NaN（NaN 比较恒 false，后置会漏），再按指标区间逐项判码。 */
    private fun validate(spec: HuskpeelStepSpec): HuskpeelStepErr {
        if (spec.moisturePct.isNaN() || spec.hullingRate.isNaN() ||
            spec.branResiduePct.isNaN() || spec.whitenessPct.isNaN() ||
            spec.uniformityPct.isNaN()
        ) {
            return HuskpeelStepErr.ERR_NAN
        }
        if (spec.moisturePct < MOISTURE_MIN || spec.moisturePct > MOISTURE_MAX) {
            return HuskpeelStepErr.ERR_MOISTURE
        }
        if (spec.hullingRate < RATE_MIN || spec.hullingRate > RATE_MAX) {
            return HuskpeelStepErr.ERR_HULLING
        }
        if (spec.branResiduePct < RATE_MIN || spec.branResiduePct > RATE_MAX) {
            return HuskpeelStepErr.ERR_BRAN
        }
        if (spec.whitenessPct < RATE_MIN || spec.whitenessPct > RATE_MAX) {
            return HuskpeelStepErr.ERR_WHITENESS
        }
        if (spec.uniformityPct < RATE_MIN || spec.uniformityPct > RATE_MAX) {
            return HuskpeelStepErr.ERR_UNIFORMITY
        }
        return HuskpeelStepErr.OK
    }

    /**
     * 工序闸门：沿晒谷→砻谷→筛糠→碾白→分级顺序，第一道不达标闸门即为落阶。
     * 边界归属写死：水分 == 14.5 不回晒；脱壳率 == 80 不回砻；糠残留 == 6 不回筛；
     * 白度 == 85 不回碾。理由：达标即进入下一道，临界件不在两阶间横跳。
     */
    private fun resolveStage(spec: HuskpeelStepSpec): HuskpeelStage {
        if (spec.moisturePct > MOISTURE_BOUND) {
            return HuskpeelStage.SUNDRYING
        }
        if (spec.hullingRate < HULLING_BOUND) {
            return HuskpeelStage.HULLING
        }
        if (spec.branResiduePct > BRAN_BOUND) {
            return HuskpeelStage.BRAN_SIEVING
        }
        if (spec.whitenessPct < WHITENESS_BOUND) {
            return HuskpeelStage.WHITENING
        }
        return HuskpeelStage.GRADING
    }

    /**
     * 精度档位：白度低于 10 未脱壳，[10,40) 糙米，[40,75) 碾白，[75,100] 精米。
     * 边界值 10/40/75 一律归入高阶档；hit 标记恰好压界，供宿主降 Degraded 提示。
     */
    private fun resolveTier(whiteness: Double): Pair<HuskpeelTier, Boolean> {
        val hit = whiteness == TIER_BROWN_LOW ||
            whiteness == TIER_WHITE_LOW ||
            whiteness == TIER_POLISHED_LOW
        return when {
            whiteness < TIER_BROWN_LOW -> HuskpeelTier.TIER_UNHULLED to hit
            whiteness < TIER_WHITE_LOW -> HuskpeelTier.TIER_BROWN to hit
            whiteness < TIER_POLISHED_LOW -> HuskpeelTier.TIER_WHITE to hit
            else -> HuskpeelTier.TIER_POLISHED to hit
        }
    }

    /** 五道闸门逐项判定：与工序闸门同一套边界，边界值按达标处理。 */
    private fun buildGateReport(spec: HuskpeelStepSpec): HuskpeelGateReport {
        return HuskpeelGateReport(
            moistureOk = spec.moisturePct <= MOISTURE_BOUND,
            hullingOk = spec.hullingRate >= HULLING_BOUND,
            branOk = spec.branResiduePct <= BRAN_BOUND,
            whiteningOk = spec.whitenessPct >= WHITENESS_BOUND,
            uniformityOk = spec.uniformityPct >= UNIFORMITY_BOUND
        )
    }

    /** 通过闸门计数：五道里达标的道数，便于一眼看出粮卡在哪一道之前。 */
    private fun countPassed(report: HuskpeelGateReport): Int {
        var passed = 0
        if (report.moistureOk) passed += 1
        if (report.hullingOk) passed += 1
        if (report.branOk) passed += 1
        if (report.whiteningOk) passed += 1
        if (report.uniformityOk) passed += 1
        return passed
    }

    /** 下一道工序提示：已到分级则提示成品入库；次序与工序枚举一致，不做跨阶跳转。 */
    private fun nextStageLabel(stage: HuskpeelStage): String {
        return when (stage) {
            HuskpeelStage.SUNDRYING -> HuskpeelStage.HULLING.label
            HuskpeelStage.HULLING -> HuskpeelStage.BRAN_SIEVING.label
            HuskpeelStage.BRAN_SIEVING -> HuskpeelStage.WHITENING.label
            HuskpeelStage.WHITENING -> HuskpeelStage.GRADING.label
            HuskpeelStage.GRADING -> "成品入库"
        }
    }

    /** 最近一次判定结果；未判定时返回确定空结果，对外不出现 null。 */
    fun latest(): HuskpeelStepOutcome = lastOutcome

    /** 累计判定条数。 */
    fun sampleCount(): Int = resolvedCount

    /** 生成统计快照；各工序/档位条数一次性读入纯 data class。 */
    fun stats(): HuskpeelStepStats = HuskpeelStepStats(
        samples = resolvedCount,
        failedSamples = failedCount,
        sundryingCount = stageCounts[HuskpeelStage.SUNDRYING.order],
        hullingCount = stageCounts[HuskpeelStage.HULLING.order],
        sievingCount = stageCounts[HuskpeelStage.BRAN_SIEVING.order],
        whiteningCount = stageCounts[HuskpeelStage.WHITENING.order],
        gradingCount = stageCounts[HuskpeelStage.GRADING.order],
        tierUnhulled = tierCounts[HuskpeelTier.TIER_UNHULLED.order],
        tierBrown = tierCounts[HuskpeelTier.TIER_BROWN.order],
        tierWhite = tierCounts[HuskpeelTier.TIER_WHITE.order],
        tierPolished = tierCounts[HuskpeelTier.TIER_POLISHED.order]
    )

    /** 复位：计数清零，最近结果退回确定空结果；重复调用结果一致。 */
    fun reset() {
        resolvedCount = 0
        failedCount = 0
        stageCounts = Array(5) { 0 }
        tierCounts = Array(4) { 0 }
        lastOutcome = emptyOutcome()
    }

    private fun emptyOutcome(): HuskpeelStepOutcome = HuskpeelStepOutcome(
        errCode = HuskpeelStepErr.OK.code,
        errLabel = HuskpeelStepErr.OK.label,
        stage = HuskpeelStage.GRADING,
        tier = HuskpeelTier.TIER_UNHULLED,
        stageOrder = HuskpeelStage.GRADING.order,
        tierOrder = HuskpeelTier.TIER_UNHULLED.order,
        boundaryHit = false,
        gatesPassed = 0,
        nextStageLabel = ""
    )
}
