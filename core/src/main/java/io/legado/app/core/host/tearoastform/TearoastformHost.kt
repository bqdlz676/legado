package io.legado.app.core.host.tearoastform

import kotlin.math.max

/**
 * 茶焙形制推算宿主。
 * 设计原则：越界一律返回带错误码的确定对象，不抛异常；
 * 所有除法先判分母，禁止除零；NaN/Infinity 在入口先挡下。
 */
class TearoastformHost {

    /** 三参重载入口，便于脚本与测试直接喂值，不必先拼 Input。 */
    fun compute(freshLeafWeightKg: Double, moistureRate: Double, leafThicknessCm: Double): TearoastformResult =
        compute(TearoastformInput(freshLeafWeightKg, moistureRate, leafThicknessCm))

    /** 主推算入口：先校验有限性与区间，再按工艺公式出量。 */
    fun compute(input: TearoastformInput): TearoastformResult {
        val finiteError = checkFinite(input)
        if (finiteError != TearoastformConst.OK) {
            return fail(input, finiteError)
        }
        val boundError = checkBounds(input)
        if (boundError != TearoastformConst.OK) {
            return fail(input, boundError)
        }
        // 失水率 = 鲜叶含水率 - 成茶目标含水率；鲜叶本身偏干时不允许出现负失水，
        // 故用 max 钳到 0，避免台账上出现倒挂的负失水率。
        val waterLossRate = max(0.0, input.moistureRate - TearoastformConst.TARGET_DRY_MOISTURE)
        // 干茶量：鲜叶扣除游离水后再折算到目标含水率；分母为目标含水率余量，
        // 常量恒为正，仍写显式守卫以防常量被后续改坏，杜绝除零。
        val denominator = 1.0 - TearoastformConst.TARGET_DRY_MOISTURE
        val roastableTeaKg = if (denominator > 0.0) {
            input.freshLeafWeightKg * (1.0 - input.moistureRate) / denominator
        } else {
            0.0
        }
        val thicknessFactor = thicknessFactor(input.leafThicknessCm)
        // 需炭量随干茶量与厚度因子同步放大；厚层穿透难、薄层散热快，都补炭。
        val charcoalKg = roastableTeaKg * TearoastformConst.CHARCOAL_BASE_RATIO * thicknessFactor
        // 得率 = 干茶量 / 鲜叶重；鲜叶重已在入口要求为正，分母守卫仍保留一层。
        val yieldRate = if (input.freshLeafWeightKg > 0.0) {
            roastableTeaKg / input.freshLeafWeightKg
        } else {
            0.0
        }
        // 炭耗比 = 需炭量 / 干茶量；干茶量为 0 时记 0，避免 0/0。
        val charcoalPerKgTea = if (roastableTeaKg > 0.0) {
            charcoalKg / roastableTeaKg
        } else {
            0.0
        }
        val batchClass = batchClassOf(input.freshLeafWeightKg)
        return TearoastformResult(
            input = input,
            roastableTeaKg = roastableTeaKg,
            waterLossRate = waterLossRate,
            charcoalKg = charcoalKg,
            yieldRate = yieldRate,
            batchClass = batchClass,
            charcoalPerKgTea = charcoalPerKgTea,
            errorCode = TearoastformConst.OK,
            errorMessage = "OK"
        )
    }

    /**
     * 生成可读工艺注记一行：档级、干茶量、失水率、炭量与炭耗比。
     * 适用条件：errorCode 为正常；失败记录直接取错误说明。
     */
    fun note(result: TearoastformResult): String {
        if (result.errorCode != TearoastformConst.OK) return result.errorMessage
        return "${result.batchClass}｜干茶 ${formatKg(result.roastableTeaKg)} kg｜" +
            "失水率 ${pct(result.waterLossRate)}｜需炭 ${formatKg(result.charcoalKg)} kg｜" +
            "炭耗比 ${"%.3f".format(result.charcoalPerKgTea)}"
    }

    /** 判断炭耗比是否落在参考区间内；越界提示复核炉型与炭种。 */
    fun isCharcoalReasonable(result: TearoastformResult): Boolean {
        if (result.errorCode != TearoastformConst.OK) return false
        return result.charcoalPerKgTea >= TearoastformConst.CHARCOAL_RATIO_MIN &&
            result.charcoalPerKgTea <= TearoastformConst.CHARCOAL_RATIO_MAX
    }

    /** 判断得率是否落在参考区间内；区间外提示含水率或投料记录有误。 */
    fun isYieldReasonable(result: TearoastformResult): Boolean {
        if (result.errorCode != TearoastformConst.OK) return false
        return result.yieldRate >= TearoastformConst.YIELD_MIN &&
            result.yieldRate <= TearoastformConst.YIELD_MAX
    }

    /**
     * 预校验入口：只返回错误码、不出量值，供录入表单失焦时即时提示。
     * 适用条件：调用方只需知道能否投料，不需要干茶量与炭量。
     */
    fun precheck(input: TearoastformInput): Int {
        val finite = checkFinite(input)
        if (finite != TearoastformConst.OK) return finite
        return checkBounds(input)
    }

    /**
     * 有限性校验：NaN 或 Infinity 一律先挡。
     * 为什么放在区间校验之前：非有限数与任何边界比较结果都不可靠，
     * 若先判区间会误判成越界，掩盖真正的脏数据来源。
     */
    private fun checkFinite(input: TearoastformInput): Int {
        if (!input.freshLeafWeightKg.isFinite() ||
            !input.moistureRate.isFinite() ||
            !input.leafThicknessCm.isFinite()
        ) {
            return TearoastformConst.ERR_NOT_FINITE
        }
        return TearoastformConst.OK
    }

    /**
     * 区间校验：按鲜叶重、含水率、厚度依次判定。
     * 顺序即错误优先级：投料量错先于含水率错，便于排料时先查秤。
     */
    private fun checkBounds(input: TearoastformInput): Int {
        // 鲜叶重必须为正：零投料不成一焙，与负数一并拦在投料环节。
        if (input.freshLeafWeightKg <= TearoastformConst.FRESH_WEIGHT_MIN_KG ||
            input.freshLeafWeightKg > TearoastformConst.FRESH_WEIGHT_MAX_KG
        ) {
            return TearoastformConst.ERR_WEIGHT_OUT
        }
        if (input.moistureRate < TearoastformConst.MOISTURE_MIN ||
            input.moistureRate > TearoastformConst.MOISTURE_MAX
        ) {
            return TearoastformConst.ERR_MOISTURE_OUT
        }
        if (input.leafThicknessCm < TearoastformConst.THICKNESS_MIN_CM ||
            input.leafThicknessCm > TearoastformConst.THICKNESS_MAX_CM
        ) {
            return TearoastformConst.ERR_THICKNESS_OUT
        }
        return TearoastformConst.OK
    }

    /**
     * 厚度因子：以参考厚度为 1.0，每偏离 1cm 上浮惩罚比例，最后钳到合法区间。
     * 适用条件：摊层厚度在合法区间内；越界记录不会走到这里（已被入口拦下）。
     */
    private fun thicknessFactor(thicknessCm: Double): Double {
        val deviation = kotlin.math.abs(thicknessCm - TearoastformConst.THICKNESS_REFERENCE_CM)
        val raw = 1.0 + deviation * TearoastformConst.THICKNESS_PENALTY_PER_CM
        return raw.coerceIn(TearoastformConst.THICKNESS_FACTOR_MIN, TearoastformConst.THICKNESS_FACTOR_MAX)
    }

    /** 档级划分：按鲜叶重落小焙 / 中焙 / 大焙；仅作注记口径。 */
    private fun batchClassOf(weightKg: Double): String = when {
        weightKg <= TearoastformConst.BATCH_SMALL_MAX_KG -> TearoastformConst.CLASS_SMALL
        weightKg <= TearoastformConst.BATCH_MID_MAX_KG -> TearoastformConst.CLASS_MID
        else -> TearoastformConst.CLASS_LARGE
    }

    /** 失败出口：量值归零，带错误码与可读说明，调用方无需 try/catch。 */
    private fun fail(input: TearoastformInput, errorCode: Int): TearoastformResult {
        val message = when (errorCode) {
            TearoastformConst.ERR_NOT_FINITE -> "含 NaN 或 Infinity，无法推算"
            TearoastformConst.ERR_WEIGHT_OUT -> "鲜叶重越界"
            TearoastformConst.ERR_MOISTURE_OUT -> "含水率越界"
            TearoastformConst.ERR_THICKNESS_OUT -> "摊叶厚度越界"
            else -> "未知错误"
        }
        return TearoastformResult(
            input = input,
            roastableTeaKg = 0.0,
            waterLossRate = 0.0,
            charcoalKg = 0.0,
            yieldRate = 0.0,
            batchClass = "",
            charcoalPerKgTea = 0.0,
            errorCode = errorCode,
            errorMessage = message
        )
    }

    /** 重量格式化：保留两位小数，供注记行使用。 */
    private fun formatKg(value: Double): String = "%.2f".format(value)

    /** 比率转百分比字符串，保留一位小数。 */
    private fun pct(rate: Double): String = "%.1f".format(rate * 100) + "%"
}
