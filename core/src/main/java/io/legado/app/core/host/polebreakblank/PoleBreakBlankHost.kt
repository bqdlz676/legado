package io.legado.app.core.host.polebreakblank

/**
 * 六种兜底 Host（polebreakblank）。
 *
 * 职责：识别六类异常输入，把非法读数回收到边界内的确定料形；
 * 所有出口都是结果对象，不返回 null、不抛异常，数值不残留 NaN。
 */
object PoleBreakBlankHost {

    /**
     * 数值回收：NaN 取默认料形；有限数夹到 [min, max] 区间内。
     * 为什么 NaN 直接取默认而不是夹边界：NaN 与任何边界比较都为 false，夹取会原样流出，
     * 下游再做乘除就会把 NaN 扩散到整批汇总，必须在入口换掉。
     */
    private fun clamp(value: Double, min: Double, max: Double, default: Double): Double {
        if (value.isNaN() || !value.isFinite()) return default
        return when {
            value < min -> min
            value > max -> max
            else -> value
        }
    }

    /**
     * 判型：按优先级识别六类情形。
     *
     * 优先级说明：先拦 NaN（比较运算会失真），再拦负值与零值，最后判越上下限；
     * 同一输入只归一类，错误码就近对应最先命中的异常，便于注记回溯。
     */
    fun classify(input: PoleBreakBlankInput): BlankKind {
        if (input.lengthM.isNaN() || input.widthM.isNaN() || input.diameterCm.isNaN()) {
            return BlankKind.ALL_NAN
        }
        if (input.lengthM < 0.0) return BlankKind.NEGATIVE_LENGTH
        if (input.lengthM == 0.0 || input.widthM == 0.0) return BlankKind.EMPTY_HULL
        if (input.diameterCm == 0.0) return BlankKind.ZERO_DIAMETER
        if (input.lengthM > PoleBreakBlankResult.LENGTH_MAX ||
            input.widthM > PoleBreakBlankResult.WIDTH_MAX ||
            input.diameterCm > PoleBreakBlankResult.DIAMETER_MAX
        ) {
            return BlankKind.OVERSIZED
        }
        if (input.lengthM < PoleBreakBlankResult.LENGTH_MIN ||
            input.widthM < PoleBreakBlankResult.WIDTH_MIN ||
            input.diameterCm < PoleBreakBlankResult.DIAMETER_MIN
        ) {
            return BlankKind.UNDERSIZED
        }
        return BlankKind.NORMAL
    }

    /** 各类情形的工艺说明；新增情形在此补文案。 */
    private fun messageFor(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_HULL -> "筏身长宽为零，按默认料形兜底"
        BlankKind.ZERO_DIAMETER -> "竹径为零，按默认竹径兜底"
        BlankKind.NEGATIVE_LENGTH -> "排长为负，按默认料长兜底"
        BlankKind.ALL_NAN -> "参数含 NaN，按默认料形兜底"
        BlankKind.OVERSIZED -> "尺寸超上限，夹回上限内"
        BlankKind.UNDERSIZED -> "尺寸低于下限，抬到下限"
        BlankKind.NORMAL -> "参数在边界内"
    }

    /**
     * 主入口：判型并回收兜底。
     *
     * 流程：classify 定情形 → 三项分别夹取回收 → 组装确定结果。
     * NORMAL 时 recovered 为 false，兜底值即原始读数；其余情形 recovered 为 true。
     */
    fun resolve(input: PoleBreakBlankInput): PoleBreakBlankResult {
        val kind = classify(input)
        val fallbackLength = when {
            kind == BlankKind.NEGATIVE_LENGTH || kind == BlankKind.ALL_NAN -> PoleBreakBlankResult.DEFAULT_LENGTH
            kind == BlankKind.EMPTY_HULL && input.lengthM == 0.0 -> PoleBreakBlankResult.DEFAULT_LENGTH
            else -> clamp(input.lengthM, PoleBreakBlankResult.LENGTH_MIN, PoleBreakBlankResult.LENGTH_MAX, PoleBreakBlankResult.DEFAULT_LENGTH)
        }
        val fallbackWidth = when {
            kind == BlankKind.ALL_NAN -> PoleBreakBlankResult.DEFAULT_WIDTH
            kind == BlankKind.EMPTY_HULL && input.widthM == 0.0 -> PoleBreakBlankResult.DEFAULT_WIDTH
            else -> clamp(input.widthM, PoleBreakBlankResult.WIDTH_MIN, PoleBreakBlankResult.WIDTH_MAX, PoleBreakBlankResult.DEFAULT_WIDTH)
        }
        val fallbackDiameter = when {
            kind == BlankKind.ALL_NAN -> PoleBreakBlankResult.DEFAULT_DIAMETER
            kind == BlankKind.ZERO_DIAMETER -> PoleBreakBlankResult.DEFAULT_DIAMETER
            else -> clamp(input.diameterCm, PoleBreakBlankResult.DIAMETER_MIN, PoleBreakBlankResult.DIAMETER_MAX, PoleBreakBlankResult.DEFAULT_DIAMETER)
        }
        return PoleBreakBlankResult(
            kind = kind,
            recovered = kind != BlankKind.NORMAL,
            fallbackLengthM = fallbackLength,
            fallbackWidthM = fallbackWidth,
            fallbackDiameterCm = fallbackDiameter,
            errorCode = kind.errorCode,
            message = messageFor(kind),
        )
    }

    /** 兜底一：空筏身（长宽为零）。 */
    fun emptyHull(): PoleBreakBlankResult =
        resolve(PoleBreakBlankInput(0.0, 0.0, PoleBreakBlankResult.DEFAULT_DIAMETER))

    /** 兜底二：零竹径。 */
    fun zeroDiameter(): PoleBreakBlankResult =
        resolve(PoleBreakBlankInput(PoleBreakBlankResult.DEFAULT_LENGTH, PoleBreakBlankResult.DEFAULT_WIDTH, 0.0))

    /** 兜底三：负排长。 */
    fun negativeLength(): PoleBreakBlankResult =
        resolve(PoleBreakBlankInput(-3.0, PoleBreakBlankResult.DEFAULT_WIDTH, PoleBreakBlankResult.DEFAULT_DIAMETER))

    /** 兜底四：参数全 NaN。 */
    fun allNaN(): PoleBreakBlankResult =
        resolve(PoleBreakBlankInput(Double.NaN, Double.NaN, Double.NaN))

    /** 兜底五：极巨（三项均超上限）。 */
    fun oversized(): PoleBreakBlankResult =
        resolve(PoleBreakBlankInput(99999.0, 999.0, 999.0))

    /** 兜底六：极微（三项均低于下限）。 */
    fun undersized(): PoleBreakBlankResult =
        resolve(PoleBreakBlankInput(0.0001, 0.0001, 0.01))

    /**
     * 单字段回收：返回动作与回收后数值。
     * 口径：NaN/无穷取默认；低于下限抬到下限；高于上限夹回上限；区间内保留原值。
     * 动作随数值一并返回，便于注记说明每一项是被替换还是被夹取。
     */
    private fun repairField(value: Double, min: Double, max: Double, default: Double): Pair<RepairAction, Double> {
        if (value.isNaN() || !value.isFinite()) return RepairAction.USE_DEFAULT to default
        if (value < min) return RepairAction.CLAMP_MIN to min
        if (value > max) return RepairAction.CLAMP_MAX to max
        return RepairAction.KEEP to value
    }

    /** 逐字段修复计划：排长、排宽、竹径三项各自的动作与回收值。 */
    fun repairPlan(input: PoleBreakBlankInput): List<FieldRepair> {
        val length = repairField(input.lengthM,
            PoleBreakBlankResult.LENGTH_MIN, PoleBreakBlankResult.LENGTH_MAX, PoleBreakBlankResult.DEFAULT_LENGTH)
        val width = repairField(input.widthM,
            PoleBreakBlankResult.WIDTH_MIN, PoleBreakBlankResult.WIDTH_MAX, PoleBreakBlankResult.DEFAULT_WIDTH)
        val diameter = repairField(input.diameterCm,
            PoleBreakBlankResult.DIAMETER_MIN, PoleBreakBlankResult.DIAMETER_MAX, PoleBreakBlankResult.DEFAULT_DIAMETER)
        return listOf(
            FieldRepair("排长", input.lengthM, length.first, length.second),
            FieldRepair("排宽", input.widthM, width.first, width.second),
            FieldRepair("竹径", input.diameterCm, diameter.first, diameter.second),
        )
    }

    /** 批量回收：逐条 resolve，单条异常不中断整批；出口仍是确定结果列表。 */
    fun repairAll(inputs: List<PoleBreakBlankInput>): List<PoleBreakBlankResult> =
        inputs.map { resolve(it) }

    /**
     * 情形是否可回收：六类兜底均回收到边界内料形，记为可回收；
     * NORMAL 无需回收。不可回收情形留待后续扩展，当前不出现 null 出口。
     */
    fun isRecoverable(kind: BlankKind): Boolean = kind != BlankKind.NORMAL

    /** 按错误码取情形别名；与模型层 byCode 对齐，供 Host 侧直接调用。 */
    fun kindByCode(code: Int): BlankKind = BlankKind.byCode(code)

    /** 单字段回收排长；供只补料长、不动其余参数的工序调用。 */
    fun repairLength(lengthM: Double): Double =
        repairField(lengthM, PoleBreakBlankResult.LENGTH_MIN, PoleBreakBlankResult.LENGTH_MAX, PoleBreakBlankResult.DEFAULT_LENGTH).second

    /** 单字段回收排宽。 */
    fun repairWidth(widthM: Double): Double =
        repairField(widthM, PoleBreakBlankResult.WIDTH_MIN, PoleBreakBlankResult.WIDTH_MAX, PoleBreakBlankResult.DEFAULT_WIDTH).second

    /** 单字段回收竹径。 */
    fun repairDiameter(diameterCm: Double): Double =
        repairField(diameterCm, PoleBreakBlankResult.DIAMETER_MIN, PoleBreakBlankResult.DIAMETER_MAX, PoleBreakBlankResult.DEFAULT_DIAMETER).second

    /** 三参数直放入口：免去调用方先拼 Input 对象；出口仍是确定结果。 */
    fun resolveDoubles(lengthM: Double, widthM: Double, diameterCm: Double): PoleBreakBlankResult =
        resolve(PoleBreakBlankInput(lengthM, widthM, diameterCm))

    /** 默认料形输入：用于空白态占位与测试对照。 */
    fun defaultInput(): PoleBreakBlankInput =
        PoleBreakBlankInput(PoleBreakBlankResult.DEFAULT_LENGTH, PoleBreakBlankResult.DEFAULT_WIDTH, PoleBreakBlankResult.DEFAULT_DIAMETER)

    /** 是否空筏身：排长或排宽为零。 */
    fun isEmptyHull(input: PoleBreakBlankInput): Boolean =
        input.lengthM == 0.0 || input.widthM == 0.0

    /** 是否零竹径：竹径恰为零。 */
    fun isZeroDiameter(input: PoleBreakBlankInput): Boolean = input.diameterCm == 0.0

    /** 是否负排长：排长小于零。 */
    fun isNegativeLength(input: PoleBreakBlankInput): Boolean = input.lengthM < 0.0

    /** 是否含 NaN：任一字段为 NaN 即视为参数全 NaN 兜底分支。 */
    fun hasNaN(input: PoleBreakBlankInput): Boolean =
        input.lengthM.isNaN() || input.widthM.isNaN() || input.diameterCm.isNaN()

    /** 默认兜底结果：以默认料形回收，供空白态直接占位。 */
    fun defaultFallback(): PoleBreakBlankResult = resolve(defaultInput())

    /** 默认料长（米）。 */
    fun defaultLength(): Double = PoleBreakBlankResult.DEFAULT_LENGTH

    /** 默认料宽（米）。 */
    fun defaultWidth(): Double = PoleBreakBlankResult.DEFAULT_WIDTH

    /** 默认竹径（厘米）。 */
    fun defaultDiameter(): Double = PoleBreakBlankResult.DEFAULT_DIAMETER

    /** 是否极巨：任一字段高于对应上限（NaN 已由 hasNaN 先行分支）。 */
    fun isOversized(input: PoleBreakBlankInput): Boolean =
        input.lengthM > PoleBreakBlankResult.LENGTH_MAX ||
            input.widthM > PoleBreakBlankResult.WIDTH_MAX ||
            input.diameterCm > PoleBreakBlankResult.DIAMETER_MAX

    /** 是否极微：任一字段为正且低于对应下限。 */
    fun isUndersized(input: PoleBreakBlankInput): Boolean =
        input.lengthM in 0.0..PoleBreakBlankResult.LENGTH_MIN ||
            input.widthM in 0.0..PoleBreakBlankResult.WIDTH_MIN ||
            input.diameterCm in 0.0..PoleBreakBlankResult.DIAMETER_MIN
}
