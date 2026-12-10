package io.legado.app.core.host.furrowblank

/**
 * 兜底 Host：识别六种异常入参并回落到安全默认值。
 *
 * 识别优先级固定：空磨盘 → 全 NaN → 负直径 → 零齿深 → 极巨 → 极微 → 正常。
 * 每一项缺失、非有限或非正时，在结果数值层替换为默认值；识别出的案例只作标记，
 * 不影响下游拿到的数值有效性。本类不抛异常、不返回 null。
 */
class FurrowBlankHost {

    /**
     * 解析一组兜底入参。
     *
     * @return 恒为 BlankOutcome，字段全部非空、数值有限。
     */
    fun resolve(spec: BlankSpec): BlankOutcome {
        val case = detectCase(spec)
        val fallbackFields = detectFallbackFields(spec)
        val safeDiameter = safePositive(spec.diameterCm, BlankDefaults.DIAMETER_CM)
        val safeDepth = safePositive(spec.toothDepthMm, BlankDefaults.DEPTH_MM)
        val safeRpm = safePositive(spec.rpm, BlankDefaults.RPM)
        val message = BlankRuleBook.ruleOf(case)?.detection ?: "入参正常"
        return BlankOutcome(
            case = case,
            diameterCm = safeDiameter,
            toothDepthMm = safeDepth,
            rpm = safeRpm,
            resolved = case == BlankCase.NORMAL,
            message = message,
            fallbackFields = fallbackFields
        )
    }

    /** 批量解析：逐条识别，保留原始顺序；单条异常不影响其余条目。 */
    fun resolveBatch(specs: List<BlankSpec>): List<BlankOutcome> =
        specs.map { resolve(it) }

    /**
     * 识别案例：按固定优先级判定，返回最匹配的一类。
     * 优先级写死在此方法内，调整顺序需同步更新 BlankRuleBook 规则清单。
     */
    fun detectCase(spec: BlankSpec): BlankCase {
        val diameter = spec.diameterCm
        val depth = spec.toothDepthMm
        val rpm = spec.rpm

        if (diameter == null) return BlankCase.BLANK_DISK

        val allNonFinite = !diameter.isFinite() &&
            (depth == null || !depth.isFinite()) &&
            (rpm == null || !rpm.isFinite())
        if (allNonFinite) return BlankCase.ALL_NAN

        if (diameter < 0.0) return BlankCase.NEG_DIAMETER

        if (depth != null && depth == 0.0) return BlankCase.ZERO_DEPTH

        val oversize = diameter > BlankBounds.DIAMETER_MAX_CM ||
            (depth != null && depth.isFinite() && depth > BlankBounds.DEPTH_MAX_MM) ||
            (rpm != null && rpm.isFinite() && rpm > BlankBounds.RPM_MAX)
        if (oversize) return BlankCase.OVERSIZE

        val undersize = diameter < BlankBounds.DIAMETER_MIN_CM ||
            (depth != null && depth.isFinite() && depth < BlankBounds.DEPTH_MIN_MM) ||
            (rpm != null && rpm.isFinite() && rpm < BlankBounds.RPM_MIN)
        if (undersize) return BlankCase.UNDERSIZE

        val hasNonFinite = (depth != null && !depth.isFinite()) ||
            (rpm != null && !rpm.isFinite())
        if (hasNonFinite) return BlankCase.ALL_NAN

        return BlankCase.NORMAL
    }

    /**
     * 逐字段判断是否被兜底：缺失、非有限、非正均记为回落字段。
     * 字段顺序固定为直径、齿深、转速，保证结果可复现。
     */
    private fun detectFallbackFields(spec: BlankSpec): List<BlankField> {
        val fields = mutableListOf<BlankField>()
        if (!isUsable(spec.diameterCm)) fields.add(BlankField.DIAMETER)
        if (!isUsable(spec.toothDepthMm)) fields.add(BlankField.DEPTH)
        if (!isUsable(spec.rpm)) fields.add(BlankField.RPM)
        return fields
    }

    /** 字段可用判定：非 null、有限且为正。 */
    private fun isUsable(value: Double?): Boolean =
        value != null && value.isFinite() && value > 0.0

    /** 取值兜底：非 null、有限且为正才采用原值，否则回落默认值。 */
    private fun safePositive(value: Double?, fallback: Double): Double {
        if (!isUsable(value)) return fallback
        val x = value ?: return fallback
        return x
    }

    /** 指定字段的默认值透出，供测试核对回落口径。 */
    fun defaultValue(field: BlankField): Double = when (field) {
        BlankField.DIAMETER -> BlankDefaults.DIAMETER_CM
        BlankField.DEPTH -> BlankDefaults.DEPTH_MM
        BlankField.RPM -> BlankDefaults.RPM
    }

    /**
     * 逐字段生成状态报告：缺失/非有限/非正/越界/正常分别标记，并给出回落值。
     * 字段顺序固定，便于对照展示与逐字段测试。
     */
    fun fieldReports(spec: BlankSpec): List<FieldReport> {
        return listOf(
            report(BlankField.DIAMETER, spec.diameterCm, BlankDefaults.DIAMETER_CM),
            report(BlankField.DEPTH, spec.toothDepthMm, BlankDefaults.DEPTH_MM),
            report(BlankField.RPM, spec.rpm, BlankDefaults.RPM)
        )
    }

    /** 单字段状态判定：按缺失 → 非有限 → 非正 → 越界 → 正常的顺序归类。 */
    private fun report(field: BlankField, raw: Double?, fallback: Double): FieldReport {
        val state = when {
            raw == null -> FieldState.MISSING
            !raw.isFinite() -> FieldState.NON_FINITE
            raw <= 0.0 -> FieldState.NON_POSITIVE
            !inRange(field, raw) -> FieldState.OUT_OF_RANGE
            else -> FieldState.NORMAL
        }
        return FieldReport(field = field, raw = raw, state = state, fallback = fallback)
    }

    /** 判断字段值是否落在登记区间内；未登记区间按正常处理。 */
    private fun inRange(field: BlankField, value: Double): Boolean {
        val min = BlankFieldBounds.minOf(field) ?: return true
        val max = BlankFieldBounds.maxOf(field) ?: return true
        return value >= min && value <= max
    }

    /** 结果可读说明：案例标签、回落字段与安全数值并列展示。 */
    fun describe(outcome: BlankOutcome): String {
        val fields = outcome.fallbackFields.joinToString("、") { it.label }
        val suffix = if (outcome.fallbackFields.isEmpty()) "无回落" else "回落字段：$fields"
        return "${outcome.case.label}：盘径 ${outcome.diameterCm} cm，齿深 ${outcome.toothDepthMm} mm，" +
            "转速 ${outcome.rpm} 转/分（$suffix）"
    }

    /** 批次是否全部为正常入参；空批次视为无异常，返回 true。 */
    fun allResolved(outcomes: List<BlankOutcome>): Boolean =
        outcomes.all { it.resolved }

    /** 批次中命中的兜底案例去重清单，按案例码升序。 */
    fun fallbackCasesHit(outcomes: List<BlankOutcome>): List<BlankCase> =
        outcomes.filter { !it.resolved }.map { it.case }.distinct().sortedBy { it.code }

    /** 单条结果被回落的字段个数；正常入参为 0。 */
    fun fallbackFieldCount(outcome: BlankOutcome): Int =
        outcome.fallbackFields.size

    /** 批次回落字段总次数：跨条目累计，用于评估兜底压力。 */
    fun totalFallbackFields(outcomes: List<BlankOutcome>): Int =
        outcomes.sumOf { fallbackFieldCount(it) }

    /** 兜底案例总数（不含正常），供清单对照。 */
    fun fallbackCaseCount(): Int = BlankCase.fallbackCases().size
}
