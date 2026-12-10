package io.legado.app.core.host.footringblank

/**
 * 六种兜底主机（footringblank）。
 * 对空盆身、零口径、负底径、全 NaN、极巨、极微六类输入各自返回确定对象；
 * 全程不抛异常、不返 null，坏样被夹到安全默认值后交上层降级。
 */
object FootringBlankHost {

    /** 可容纳的尺寸上限（cm），超此值判极巨。 */
    const val MAX_DIM = 1000.0

    /** 可容纳的尺寸下限（cm），低于此值判极微。 */
    const val MIN_DIM = 1.0

    /** 兜底一：空盆身。坯体未成，三向值归零，标记不可直接重试。 */
    private fun fallbackEmptyBody(): FootringBlankOutcome = FootringBlankOutcome(
        reason = BlankReason.EMPTY_BODY,
        clampedMouth = 0.0,
        clampedBase = 0.0,
        clampedHeight = 0.0,
        recoverable = false,
        note = "空盆身：坯体尚未成型"
    )

    /** 兜底二：零口径。其余尺寸原样保留，口径夹到下限，可重试修坯。 */
    private fun fallbackZeroMouth(input: FootringBlankInput): FootringBlankOutcome = FootringBlankOutcome(
        reason = BlankReason.ZERO_MOUTH,
        clampedMouth = MIN_DIM,
        clampedBase = input.baseDia,
        clampedHeight = input.height,
        recoverable = true,
        note = "零口径：口沿缺失，按下限夹取"
    )

    /** 兜底三：负底径。底径夹零，其余保留，可重试校足。 */
    private fun fallbackNegativeBase(input: FootringBlankInput): FootringBlankOutcome = FootringBlankOutcome(
        reason = BlankReason.NEGATIVE_BASE,
        clampedMouth = input.mouthDia,
        clampedBase = 0.0,
        clampedHeight = input.height,
        recoverable = true,
        note = "负底径：着地尺寸非法，夹为零"
    )

    /** 兜底四：参数全 NaN。三向归零，标记不可直接重试。 */
    private fun fallbackAllNaN(): FootringBlankOutcome = FootringBlankOutcome(
        reason = BlankReason.ALL_NAN,
        clampedMouth = 0.0,
        clampedBase = 0.0,
        clampedHeight = 0.0,
        recoverable = false,
        note = "全 NaN：尺寸不可解"
    )

    /** 兜底五：极巨。超上限尺寸夹到上限，其余保留，可重试缩样。 */
    private fun fallbackOversize(input: FootringBlankInput): FootringBlankOutcome = FootringBlankOutcome(
        reason = BlankReason.OVERSIZE,
        clampedMouth = input.mouthDia.coerceAtMost(MAX_DIM),
        clampedBase = input.baseDia.coerceAtMost(MAX_DIM),
        clampedHeight = input.height.coerceAtMost(MAX_DIM),
        recoverable = true,
        note = "极巨：超工艺上限，按上限夹取"
    )

    /** 兜底六：极微。低于下限尺寸夹到下限，其余保留，可重试放大。 */
    private fun fallbackUndersize(input: FootringBlankInput): FootringBlankOutcome = FootringBlankOutcome(
        reason = BlankReason.UNDERSIZE,
        clampedMouth = input.mouthDia.coerceAtLeast(MIN_DIM),
        clampedBase = input.baseDia.coerceAtLeast(MIN_DIM),
        clampedHeight = input.height.coerceAtLeast(MIN_DIM),
        recoverable = true,
        note = "极微：低于工艺下限，按下限夹取"
    )

    /**
     * 主入口：按固定顺序分流到六种兜底或正常透传。
     * 顺序写死：先空身标记，再全 NaN，再零口径、负底径，最后极巨、极微；
     * 前置分支命中即返回，避免一类坏样被多个标签重复认领。
     */
    fun guard(input: FootringBlankInput): FootringBlankOutcome = when {
        input.isEmptyBody -> fallbackEmptyBody()
        input.mouthDia.isNaN() && input.baseDia.isNaN() && input.height.isNaN() -> fallbackAllNaN()
        input.mouthDia == 0.0 -> fallbackZeroMouth(input)
        input.baseDia < 0.0 -> fallbackNegativeBase(input)
        input.mouthDia > MAX_DIM || input.baseDia > MAX_DIM || input.height > MAX_DIM -> fallbackOversize(input)
        input.mouthDia < MIN_DIM || input.baseDia < MIN_DIM || input.height < MIN_DIM -> fallbackUndersize(input)
        else -> FootringBlankOutcome.ok(input)
    }

    /** 批量兜底：逐条独立，坏样不拖累其余。 */
    fun guardAll(inputs: List<FootringBlankInput>): List<FootringBlankOutcome> =
        inputs.map { guard(it) }

    /** 原因描述表：把每种兜底映射到严重度与处置提示。 */
    fun descriptor(reason: BlankReason): BlankReasonDescriptor = when (reason) {
        BlankReason.OK -> BlankReasonDescriptor(reason, BlankSeverity.SOFT, "正常盆样，直接入流程")
        BlankReason.EMPTY_BODY -> BlankReasonDescriptor(reason, BlankSeverity.HARD, "坯体未成，需重新成型")
        BlankReason.ZERO_MOUTH -> BlankReasonDescriptor(reason, BlankSeverity.SOFT, "补测口径后可复算")
        BlankReason.NEGATIVE_BASE -> BlankReasonDescriptor(reason, BlankSeverity.SOFT, "校正底径后可复算")
        BlankReason.ALL_NAN -> BlankReasonDescriptor(reason, BlankSeverity.HARD, "尺寸不可解，需重新采集")
        BlankReason.OVERSIZE -> BlankReasonDescriptor(reason, BlankSeverity.SOFT, "缩样后可复算")
        BlankReason.UNDERSIZE -> BlankReasonDescriptor(reason, BlankSeverity.SOFT, "放大后可复算")
    }

    /** 口径安全夹值：非有限归零，超出区间夹到上下限。 */
    fun safeMouth(value: Double): Double = safeClamp(value)

    /** 底径安全夹值：与口径走同一安全夹值，避免底径单独漏判非有限值。 */
    fun safeBase(value: Double): Double = safeClamp(value)

    /** 盆高安全夹值：与口径走同一安全夹值，避免盆高单独漏判非有限值。 */
    fun safeHeight(value: Double): Double = safeClamp(value)

    /** 通用夹值：NaN 归零，再按工艺上下限收窄。 */
    private fun safeClamp(value: Double): Double = when {
        !value.isFinite() -> 0.0
        value < MIN_DIM -> MIN_DIM
        value > MAX_DIM -> MAX_DIM
        else -> value
    }

    /** 只判原因标签，不造出参；供预检阶段快速分流。 */
    fun reasonOf(input: FootringBlankInput): BlankReason = guard(input).reason

    /** 单条兜底结果的文字说明：原因标签加夹值情况。 */
    fun describe(outcome: FootringBlankOutcome): String =
        "${outcome.reason}: ${outcome.note}"

    /** 按原因取处置提示。 */
    fun repairHint(reason: BlankReason): String = descriptor(reason).hint

    /** 是否硬兜底：需重新采集，不能靠夹值继续。 */
    fun isHardFallback(outcome: FootringBlankOutcome): Boolean =
        descriptor(outcome.reason).severity == BlankSeverity.HARD

    /** 把兜底出参回填为安全输入，供下游复用夹后尺寸。 */
    fun toSafeInput(outcome: FootringBlankOutcome): FootringBlankInput =
        FootringBlankInput(
            mouthDia = outcome.clampedMouth,
            baseDia = outcome.clampedBase,
            height = outcome.clampedHeight,
            isEmptyBody = outcome.reason == BlankReason.EMPTY_BODY
        )

    /** 原因严重度标签：软兜底或硬兜底。 */
    fun severityLabel(reason: BlankReason): BlankSeverity =
        descriptor(reason).severity

    /** 按原因取默认安全尺寸三元组，供无原始值时兜底取用。 */
    fun defaultDimensions(reason: BlankReason): Triple<Double, Double, Double> = when (reason) {
        BlankReason.OK -> Triple(MIN_DIM, MIN_DIM, MIN_DIM)
        BlankReason.EMPTY_BODY -> Triple(0.0, 0.0, 0.0)
        BlankReason.ZERO_MOUTH -> Triple(MIN_DIM, MIN_DIM, MIN_DIM)
        BlankReason.NEGATIVE_BASE -> Triple(MIN_DIM, 0.0, MIN_DIM)
        BlankReason.ALL_NAN -> Triple(0.0, 0.0, 0.0)
        BlankReason.OVERSIZE -> Triple(MAX_DIM, MAX_DIM, MAX_DIM)
        BlankReason.UNDERSIZE -> Triple(MIN_DIM, MIN_DIM, MIN_DIM)
    }

    /** 该原因是否可修复重试。 */
    fun isRecoverable(reason: BlankReason): Boolean =
        descriptor(reason).severity == BlankSeverity.SOFT

    /** 原始输入的三向尺寸是否全部有限；NaN 与无穷都算不通过。 */
    fun dimensionsFinite(input: FootringBlankInput): Boolean =
        input.mouthDia.isFinite() && input.baseDia.isFinite() && input.height.isFinite()

    /** 批量预检：返回每条原因标签列表，不造出参。 */
    fun routeAll(inputs: List<FootringBlankInput>): List<BlankReason> =
        inputs.map { reasonOf(it) }

    /** 兜底原因标签总数；新增原因时自动跟随枚举。 */
    fun reasonCount(): Int = BlankReason.values().size

    /** 出参三向夹值打包为三元组，便于批量复核。 */
    fun clampedTriple(outcome: FootringBlankOutcome): Triple<Double, Double, Double> =
        Triple(outcome.clampedMouth, outcome.clampedBase, outcome.clampedHeight)

    /** 正常样是否可直接进入后续放样；非 OK 一律 false。 */
    fun passThrough(input: FootringBlankInput): Boolean = reasonOf(input) == BlankReason.OK

    /** 口径是否缺失：为零即缺口沿。 */
    fun mouthMissing(input: FootringBlankInput): Boolean = input.mouthDia == 0.0

    /** 底径是否非法：负值才算着地尺寸失效。 */
    fun baseInvalid(input: FootringBlankInput): Boolean = input.baseDia < 0.0
}
