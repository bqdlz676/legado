package io.legado.app.core.host.tofublockform

/**
 * TofublockHost —— 形制推算宿主。
 * 职责：校验入参、套用工艺常数、产出确定结果。纯函数式实现，同入参必同结果。
 */
class TofublockHost {

    /**
     * 主入口：校验通过后再套公式；任何越界都返回带错误码的确定对象，不抛异常。
     * 校验顺序为什么这样排：先拦 NaN（NaN 比较恒为 false，后判会漏），
     * 再拦负值与区间；浸泡倍数先拦非正，从根上杜绝除零与变负。
     */
    fun resolve(input: TofublockInput): TofublockResult {
        val dryCheck = checkDry(input.dryBeanKg)
        if (dryCheck != TofublockCode.OK) return fail(dryCheck)

        val ratioCheck = checkRatio(input.soakRatio)
        if (ratioCheck != TofublockCode.OK) return fail(ratioCheck)

        val moistureCheck = checkMoisture(input.moistureRate)
        if (moistureCheck != TofublockCode.OK) return fail(moistureCheck)

        // 湿豆重 = 干豆重 × 浸泡倍数：吸胀后重量按倍数放大，是本包最基础的折算。
        val wetBeanKg = input.dryBeanKg * input.soakRatio
        // 豆浆量 = 湿豆重 × 每公斤湿豆出浆倍数：磨浆加水后浆量整体放大。
        val soyMilkKg = wetBeanKg * TofublockConst.MILK_PER_WET
        // 豆渣量 = 湿豆重 × 豆渣占比：滤渣分出的固体副产物。
        val okaraKg = wetBeanKg * TofublockConst.OKARA_RATIO

        return TofublockResult(
            dryBeanKg = input.dryBeanKg,
            wetBeanKg = wetBeanKg,
            soyMilkKg = soyMilkKg,
            okaraKg = okaraKg,
            errorCode = TofublockCode.OK,
            message = TofublockMessage.describe(TofublockCode.OK),
        )
    }

    /** 便捷重载：散装入参直接进宿主，省掉调用方先造 Input 的一步。 */
    fun resolve(dryBeanKg: Double, soakRatio: Double, moistureRate: Double): TofublockResult =
        resolve(TofublockInput(dryBeanKg, soakRatio, moistureRate))

    /** 干豆重校验：先 NaN 后负值；0 公斤视为空批，交统计层剔除，这里不拦。 */
    private fun checkDry(dryBeanKg: Double): Int = when {
        !dryBeanKg.isFinite() -> TofublockCode.DRY_NAN
        dryBeanKg < 0.0 -> TofublockCode.DRY_NEG
        else -> TofublockCode.OK
    }

    /** 浸泡倍数校验：NaN 归入非正错误码；非正先于区间判断，避免乘出负湿豆。 */
    private fun checkRatio(soakRatio: Double): Int = when {
        soakRatio.isNaN() -> TofublockCode.RATIO_NONPOS
        soakRatio <= 0.0 -> TofublockCode.RATIO_NONPOS
        soakRatio < TofublockConst.RATIO_MIN || soakRatio > TofublockConst.RATIO_MAX ->
            TofublockCode.RATIO_OUT
        else -> TofublockCode.OK
    }

    /** 含水率校验：NaN 与区间分开报，便于上游区分“数据坏了”和“填错了”。 */
    private fun checkMoisture(moistureRate: Double): Int = when {
        moistureRate.isNaN() -> TofublockCode.MOISTURE_NAN
        moistureRate < TofublockConst.MOISTURE_MIN || moistureRate > TofublockConst.MOISTURE_MAX ->
            TofublockCode.MOISTURE_RANGE
        else -> TofublockCode.OK
    }

    /** 兜底构造：推算量全部归零，说明文案按错误码取，保证返回对象字段齐全。 */
    private fun fail(code: Int): TofublockResult = TofublockResult(
        dryBeanKg = 0.0,
        wetBeanKg = 0.0,
        soyMilkKg = 0.0,
        okaraKg = 0.0,
        errorCode = code,
        message = TofublockMessage.describe(code),
    )

    /**
     * 单条复核：用同一套规则再算一遍，供测试与对账口径做幂等校验。
     * 适用条件：需要确认两次推算结果完全一致时调用；不产生新的副作用。
     */
    fun recheck(input: TofublockInput): TofublockResult = resolve(input)

    /**
     * 等级判定：按含水率落三档。
     * 为什么以含水率为准：浸泡倍数只反映增重，含水率才说明豆芯是否泡透；
     * 高倍数低含水率可能是表面吸水、芯子还干，所以等级看水分不看倍数。
     * 非法输入回退“未定档”，不抛出等级异常。
     */
    fun classifyGrade(input: TofublockInput): TofublockGradeResult {
        if (input.moistureRate.isNaN() || input.moistureRate < 0.0 || input.moistureRate > 1.0) {
            return TofublockGradeResult(-1, TofublockGradeName.of(-1), "含水率非法，未定档")
        }
        val code = when {
            input.moistureRate >= TofublockGrade.FULL_MIN -> TofublockGrade.FULL
            input.moistureRate < TofublockGrade.DRY_MAX -> TofublockGrade.DRY
            else -> TofublockGrade.NORMAL
        }
        val reason = when (code) {
            TofublockGrade.FULL -> "含水率 ${input.moistureRate} ≥ ${TofublockGrade.FULL_MIN}，吸胀充分"
            TofublockGrade.DRY -> "含水率 ${input.moistureRate} < ${TofublockGrade.DRY_MAX}，疑似没泡透"
            else -> "含水率居中，工艺表现平稳"
        }
        return TofublockGradeResult(code, TofublockGradeName.of(code), reason)
    }

    /**
     * 湿干比复核：湿豆重 / 干豆重，应与浸泡倍数一致。
     * 干豆为零时记 0，防止除零；供台账核对称重与录入倍数是否对得上。
     */
    fun wetDryRatio(input: TofublockInput): Double {
        if (!input.dryBeanKg.isFinite() || input.dryBeanKg <= 0.0 ||
            !input.soakRatio.isFinite() || input.soakRatio <= 0.0
        ) return 0.0
        return (input.dryBeanKg * input.soakRatio) / input.dryBeanKg
    }

    /**
     * 一致性提示：浸泡倍数高但含水率低，提示吸水不匀。
     * 适用条件：两项都合法时才给提示；坏数据直接返回空串，不叠加告警噪音。
     */
    fun consistencyNote(input: TofublockInput): String {
        val ratioOk = !input.soakRatio.isNaN() && input.soakRatio > 0.0
        val moistOk = !input.moistureRate.isNaN() && input.moistureRate in 0.0..1.0
        if (!ratioOk || !moistOk) return ""
        if (input.soakRatio >= 2.5 && input.moistureRate < TofublockGrade.DRY_MAX) {
            return "倍数 ${input.soakRatio} 偏高但含水率偏低，检查吸水是否均匀"
        }
        return ""
    }

    /** 干豆重折算湿豆的快速估算：只做倍数乘法，不校验区间，供展示层预览用。 */
    fun previewWet(dryBeanKg: Double, soakRatio: Double): Double =
        if (dryBeanKg.isNaN() || soakRatio.isNaN() || soakRatio <= 0.0) 0.0
        else dryBeanKg * soakRatio
}
