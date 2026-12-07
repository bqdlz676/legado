package io.legado.app.core.host.sackbagblank

/**
 * 空态兜底 Host：识别六种退化场景并产出截断后的确定结果。
 * 任何分支都返回 BlankOutcome，不返回 null、不抛异常；同输入重复解析结果一致。
 */
class SackbagBlankHost {

    /** 极巨量级线：绝对值超过它视为测量失真，截断到业务上限。 */
    private val hugeBound = 1.0e15

    /** 极微量级线：正值低于它在业务上等同 0，归并到零值口径。 */
    private val tinyBound = 1.0e-12

    /** 业务上限：与场圃包口径一致，防止截断后数值再次越界。 */
    private val areaMax = 10000.0
    private val thickMax = 300.0
    private val windMax = 25.0
    private val pctMax = 100.0

    /** 非有限值替换：NaN/Inf 先按 0 参与后续比较，避免比较运算抛异常。 */
    private fun finiteOrZero(v: Double): Double {
        return if (v.isNaN() || v.isInfinite()) 0.0 else v
    }

    /** 全 NaN 判定：五个参数全部为 NaN 才算全缺；单个 NaN 走对应截断分支。 */
    private fun isAllNaN(input: BlankInput): Boolean {
        return input.areaM2.isNaN() && input.thicknessMm.isNaN() &&
            input.windMs.isNaN() && input.purityPct.isNaN() && input.lossRatePct.isNaN()
    }

    /**
     * 场景识别优先级：全 NaN 最先判（无法比较大小）；其次极巨、极微量级；
     * 再判零面积、零厚度、负风量；其余归正常。
     * 为什么量级先于零值：极巨/极微是失真量级，必须先于业务零值被挑出来，避免被面积为 0 等分支抢判。
     */
    fun classify(input: BlankInput): BlankScenario {
        if (isAllNaN(input)) return BlankScenario.ALL_NAN
        val area = finiteOrZero(input.areaM2)
        val thick = finiteOrZero(input.thicknessMm)
        val wind = finiteOrZero(input.windMs)
        val purity = finiteOrZero(input.purityPct)
        val loss = finiteOrZero(input.lossRatePct)
        val values = listOf(area, thick, wind, purity, loss)
        if (values.any { kotlin.math.abs(it) > hugeBound }) return BlankScenario.HUGE
        if (values.any { it > 0.0 && kotlin.math.abs(it) < tinyBound }) return BlankScenario.TINY
        if (area == 0.0) return BlankScenario.EMPTY_YARD
        if (thick == 0.0) return BlankScenario.ZERO_THICK
        if (wind < 0.0) return BlankScenario.NEG_WIND
        return BlankScenario.NORMAL
    }

    /** 截断工具：下限 0、上限给定；非有限值先归零再截断。 */
    private fun clamp(v: Double, max: Double): Double {
        return finiteOrZero(v).coerceIn(0.0, max)
    }

    /** 回退码映射：正常为 0，其余场景从 1 起编号，便于日志与测试逐一对账。 */
    private fun fallbackCode(scenario: BlankScenario): Int {
        return when (scenario) {
            BlankScenario.EMPTY_YARD -> 1
            BlankScenario.ZERO_THICK -> 2
            BlankScenario.NEG_WIND -> 3
            BlankScenario.ALL_NAN -> 4
            BlankScenario.HUGE -> 5
            BlankScenario.TINY -> 6
            BlankScenario.NORMAL -> 0
        }
    }

    /** 场景说明：写清兜底动作，直接呈现给排障人员，不做含糊笼统的失败提示。 */
    private fun messageOf(scenario: BlankScenario): String {
        return when (scenario) {
            BlankScenario.EMPTY_YARD -> "场地面积为 0，可摊谷量按 0 归档"
            BlankScenario.ZERO_THICK -> "铺层厚度为 0，可摊谷量按 0 归档"
            BlankScenario.NEG_WIND -> "风速为负，按无风 0 米每秒兜底"
            BlankScenario.ALL_NAN -> "参数全部缺失，五项按 0 兜底并标记待补录"
            BlankScenario.HUGE -> "数值超出极巨量级，已截断到业务上限"
            BlankScenario.TINY -> "数值低于极微量级，已按 0 归并"
            BlankScenario.NORMAL -> "参数在正常口径内"
        }
    }

    /**
     * 解析主入口：识别场景后逐项截断到安全区间，产出确定结果。
     * 截断只压数值、不改场景标签；场景由原始输入判定，避免截断后互相掩盖。
     */
    fun resolve(input: BlankInput): BlankOutcome {
        val scenario = classify(input)
        return BlankOutcome(
            scenario = scenario,
            areaM2 = clamp(input.areaM2, areaMax),
            thicknessMm = clamp(input.thicknessMm, thickMax),
            windMs = clamp(input.windMs, windMax),
            purityPct = clamp(input.purityPct, pctMax),
            lossRatePct = clamp(input.lossRatePct, pctMax),
            fallbackCode = fallbackCode(scenario),
            message = messageOf(scenario)
        )
    }

    /** 批量解析：逐条独立兜底，单条退化不影响其余条目；纯函数，可重复调用。 */
    fun resolveAll(inputs: List<BlankInput>): List<BlankOutcome> {
        return inputs.map { resolve(it) }
    }

    /** 场景反查：按 code 取枚举，查不到归正常，保证外部字符串接入不崩。 */
    fun scenarioOfCode(code: String): BlankScenario {
        return BlankScenario.values().firstOrNull { it.code == code } ?: BlankScenario.NORMAL
    }

    /** 安全区间表：五个字段的下限与上限，截断口径与界面标注共用本表。 */
    fun safeRanges(): List<SafeRange> {
        return listOf(
            SafeRange("areaM2", 0.0, areaMax),
            SafeRange("thicknessMm", 0.0, thickMax),
            SafeRange("windMs", 0.0, windMax),
            SafeRange("purityPct", 0.0, pctMax),
            SafeRange("lossRatePct", 0.0, pctMax)
        )
    }

    /** 按字段名截断：字段名查不到区间时按 0 兜底，避免外部接入抛异常。 */
    fun clampNamed(field: String, value: Double): Double {
        val range = safeRanges().firstOrNull { it.field == field } ?: return 0.0
        return clamp(value, range.max)
    }

    /** NaN 字段计数：统计五个参数里缺失几个，供补录提示区分全缺与半缺。 */
    fun nanFieldCount(input: BlankInput): Int {
        return listOf(input.areaM2, input.thicknessMm, input.windMs, input.purityPct, input.lossRatePct)
            .count { it.isNaN() }
    }

    /**
     * 可恢复判定：测量失真类（全 NaN、极巨、极微）可复测补录；
     * 结构性零值与负风向属于现场状态，需重新布置场地，不计入可复测恢复。
     */
    fun isRecoverable(scenario: BlankScenario): Boolean {
        return scenario == BlankScenario.ALL_NAN ||
            scenario == BlankScenario.HUGE ||
            scenario == BlankScenario.TINY
    }

    /** 回退码外露：供 Stats 按码聚合，映射与 fallbackCode 保持同一出处。 */
    fun codeOf(scenario: BlankScenario): Int {
        return fallbackCode(scenario)
    }

    /** 场景样例：每种退化场景给一个规范输入，测试与演示可直接取用，不必各自造边界值。 */
    fun canonical(scenario: BlankScenario): BlankInput {
        return when (scenario) {
            BlankScenario.EMPTY_YARD -> BlankInput(0.0, 30.0, 3.0, 90.0, 5.0)
            BlankScenario.ZERO_THICK -> BlankInput(100.0, 0.0, 3.0, 90.0, 5.0)
            BlankScenario.NEG_WIND -> BlankInput(100.0, 30.0, -2.0, 90.0, 5.0)
            BlankScenario.ALL_NAN -> BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
            BlankScenario.HUGE -> BlankInput(1.0e18, 30.0, 3.0, 90.0, 5.0)
            BlankScenario.TINY -> BlankInput(1.0e-13, 30.0, 3.0, 90.0, 5.0)
            BlankScenario.NORMAL -> BlankInput(100.0, 30.0, 3.0, 90.0, 5.0)
        }
    }

    /** 全零判定：截断后五项均为 0，说明兜底结果没有可用业务信息，需整条补录。 */
    fun isAllZero(outcome: BlankOutcome): Boolean {
        return outcome.areaM2 == 0.0 && outcome.thicknessMm == 0.0 &&
            outcome.windMs == 0.0 && outcome.purityPct == 0.0 && outcome.lossRatePct == 0.0
    }

    /** 场景码列表：按枚举顺序输出 code，供外部协议与筛表选项对齐。 */
    fun scenarioCodeList(): List<String> {
        return BlankScenario.values().map { it.code }
    }

    /** 默认输入：正常场景的规范样例，外部初始化表单与空态演示直接取用。 */
    fun defaultInput(): BlankInput {
        return canonical(BlankScenario.NORMAL)
    }
}
