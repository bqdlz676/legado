package io.legado.app.core.host.pressmoldblank

/**
 * PressmoldHost —— 兜底分发宿主。
 * 六条坏输入路径各自落到确定情形，归一重量取截断/托底/归零值；不抛异常、不留 null。
 *
 * 收口取舍：分发优先级全 NaN 最先、空豆料其次，再零倍数 / 负含水率 / 极巨 / 极微；干豆重闭区间 [DRY_MIN, DRY_MAX]，端点等号原样直通，超上限截到上限、低下限托到下限；null 与 NaN 归零不留脏值；归一重量在各路径定死，永不留 NaN；不抛异常、不留 null。
 */
class PressmoldHost {

    /**
     * 主入口：按情形优先级分发。
     * 优先级为什么这样排：全 NaN 先判（它同时沾坏多项，归一类最干净）；
     * 再判空豆料（null 不能参与大小比较）；之后才是零倍数、负含水率、极巨、极微。
     */
    fun resolve(input: PressmoldInput): PressmoldFallback {
        if (isAllNan(input)) {
            return fallback(PressmoldCase.ALL_NAN, 0.0)
        }
        val dry = input.dryKg
        if (dry == null) {
            return fallback(PressmoldCase.EMPTY_BEAN, 0.0)
        }
        if (input.soakRatio <= 0.0 || input.soakRatio.isNaN()) {
            return fallback(PressmoldCase.ZERO_SOAK, 0.0)
        }
        if (input.moistureRate < 0.0 || input.moistureRate.isNaN()) {
            val safeDry = if (dry < 0.0) 0.0 else dry
            return fallback(PressmoldCase.NEG_MOISTURE, safeDry)
        }
        if (dry > PressmoldConst.DRY_MAX) {
            return fallback(PressmoldCase.HUGE, PressmoldConst.DRY_MAX)
        }
        if (dry < PressmoldConst.DRY_MIN) {
            return fallback(PressmoldCase.TINY, PressmoldConst.DRY_MIN)
        }
        return fallback(PressmoldCase.OK, dry)
    }

    /** 便捷重载：散装入参直接进宿主，null 表示空豆料。 */
    fun resolve(dryKg: Double?, soakRatio: Double, moistureRate: Double): PressmoldFallback =
        resolve(PressmoldInput(dryKg, soakRatio, moistureRate))

    /**
     * 是否三项全 NaN：干豆为 null 不算全 NaN，那是空豆料情形。
     * NaN 判断用 isNaN，不能用 == NaN（恒为 false）。
     */
    private fun isAllNan(input: PressmoldInput): Boolean {
        val dry = input.dryKg ?: return false
        return dry.isNaN() && input.soakRatio.isNaN() && input.moistureRate.isNaN()
    }

    /** 兜底构造：归一重量已在上层定死，备注按编号取，recovered 恒为真表示被接住。 */
    private fun fallback(code: Int, normalizedDryKg: Double): PressmoldFallback =
        PressmoldFallback(
            caseCode = code,
            normalizedDryKg = normalizedDryKg,
            recovered = true,
            note = PressmoldNote.of(code),
        )

    /** 情形编号速判：供统计层只取编号不造完整结果。 */
    fun codeOf(input: PressmoldInput): Int = resolve(input).caseCode

    /** 复核入口：与 resolve 同一套规则，供幂等对账。 */
    fun recheck(input: PressmoldInput): PressmoldFallback = resolve(input)

    /** 取情形严重度：截断类可继续，阻断类待补录。 */
    fun severityOf(caseCode: Int): Int = PressmoldPolicy.severityOf(caseCode)

    /** 取处置动作：直接对应排产单上的一句处理意见。 */
    fun actionOf(caseCode: Int): String = PressmoldPolicy.actionOf(caseCode)

    /** 是否阻断情形：阻断批次不得直接投产，必须先补录或复测。 */
    fun isBlocked(caseCode: Int): Boolean =
        PressmoldPolicy.severityOf(caseCode) == PressmoldSeverity.BLOCK

    /**
     * 干豆重截断托底：超上限归上限，低下限归下限，负值与 null 归 0。
     * 为什么单独抽成函数：截断口径在兜底结果与统计分布里都要用，抽一处避免两处漂移。
     */
    fun clampDry(dry: Double?): Double {
        if (dry == null || dry.isNaN()) return 0.0
        if (dry > PressmoldConst.DRY_MAX) return PressmoldConst.DRY_MAX
        if (dry < PressmoldConst.DRY_MIN) return PressmoldConst.DRY_MIN
        if (dry < 0.0) return 0.0
        return dry
    }

    /** 单行摘要：情形名 + 归一重量 + 处置动作，供日志与清单直接打印。 */
    fun describe(result: PressmoldFallback): String =
        "${PressmoldNote.of(result.caseCode)}｜归一干豆 ${result.normalizedDryKg} 公斤｜${actionOf(result.caseCode)}"

    /** 六条兜底情形编号一览：供台账与测试逐一对号。 */
    fun knownCases(): List<Int> = listOf(
        PressmoldCase.EMPTY_BEAN,
        PressmoldCase.ZERO_SOAK,
        PressmoldCase.NEG_MOISTURE,
        PressmoldCase.ALL_NAN,
        PressmoldCase.HUGE,
        PressmoldCase.TINY,
    )
}
