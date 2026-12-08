package io.legado.app.core.host.rodcaseblank

/**
 * 兜底主机：六种异常输入各走固定分支，返回确定对象；
 * 分支顺序写死：空筹 → 全 NaN → 零筹径 → 负位数 → 极巨 → 极微。
 * 顺序理由：先判与数值无关的空清单，再判非有限值，最后才按大小分档，
 * 避免 NaN 参与大小比较误落到极巨或极微分支。
 *
 * 收口取舍：各数值字段夹到闭区间、端点等号归正常而不是兜底，是为了贴线合法口径不被误收；兜底分支只取固定常数并保留清单条数，不抛异常不留 null，保证台账归类确定可复测；夹档折算只作用于展示取值，不改动入参本身。
 */
class RodcaseblankHost {

    /** 分支一：空筹——清单为空，用筹数记零，其余字段取下限默认值。 */
    fun emptyRods(): BlankResult = BlankResult(
        kind = BlankKind.EMPTY_RODS,
        code = BlankKind.EMPTY_RODS.code,
        diameterMm = BlankLimits.MIN_DIAMETER_MM,
        digits = BlankLimits.MIN_DIGITS,
        lengthMm = BlankLimits.MIN_LENGTH_MM,
        rodCount = 0,
        fallbackNote = "空筹兜底：清单为空，用筹数记零，数值取下限",
        deterministic = true
    )

    /** 分支二：零筹径——筹径夹到下限，不除零、不保留零径。 */
    fun zeroDiameter(): BlankResult = BlankResult(
        kind = BlankKind.ZERO_DIAMETER,
        code = BlankKind.ZERO_DIAMETER.code,
        diameterMm = BlankLimits.MIN_DIAMETER_MM,
        digits = BlankLimits.MIN_DIGITS,
        lengthMm = BlankLimits.MIN_LENGTH_MM,
        rodCount = 0,
        fallbackNote = "零筹径兜底：筹径夹到下限，避免束径推算除零",
        deterministic = true
    )

    /** 分支三：负位数——位数夹到最小正整数一位。 */
    fun negativeDigits(): BlankResult = BlankResult(
        kind = BlankKind.NEG_DIGITS,
        code = BlankKind.NEG_DIGITS.code,
        diameterMm = BlankLimits.MIN_DIAMETER_MM,
        digits = BlankLimits.MIN_DIGITS,
        lengthMm = BlankLimits.MIN_LENGTH_MM,
        rodCount = 0,
        fallbackNote = "负位数兜底：位数夹到一位，不保留负值",
        deterministic = true
    )

    /** 分支四：参数全 NaN——三项数值全部回下限默认值，不传播 NaN。 */
    fun allNaN(): BlankResult = BlankResult(
        kind = BlankKind.ALL_NAN,
        code = BlankKind.ALL_NAN.code,
        diameterMm = BlankLimits.MIN_DIAMETER_MM,
        digits = BlankLimits.MIN_DIGITS,
        lengthMm = BlankLimits.MIN_LENGTH_MM,
        rodCount = 0,
        fallbackNote = "全 NaN 兜底：数值不可有限，全部回下限默认值",
        deterministic = true
    )

    /** 分支五：极巨——各字段夹到上限，保留入参用筹清单条数。 */
    fun overflow(rodCount: Int): BlankResult = BlankResult(
        kind = BlankKind.OVERFLOW,
        code = BlankKind.OVERFLOW.code,
        diameterMm = BlankLimits.MAX_DIAMETER_MM,
        digits = BlankLimits.MAX_DIGITS,
        lengthMm = BlankLimits.MAX_LENGTH_MM,
        rodCount = rodCount,
        fallbackNote = "极巨兜底：超上限字段夹到上限值",
        deterministic = true
    )

    /** 分支六：极微——各字段夹到下限，保留入参用筹清单条数。 */
    fun underflow(rodCount: Int): BlankResult = BlankResult(
        kind = BlankKind.UNDERFLOW,
        code = BlankKind.UNDERFLOW.code,
        diameterMm = BlankLimits.MIN_DIAMETER_MM,
        digits = BlankLimits.MIN_DIGITS,
        lengthMm = BlankLimits.MIN_LENGTH_MM,
        rodCount = rodCount,
        fallbackNote = "极微兜底：低于下限字段夹到下限值",
        deterministic = true
    )

    /** 主入口：按写死顺序归分支，正常入参原样折算为确定对象。 */
    fun resolve(input: BlankInput): BlankResult {
        val kind = classifyKind(input)
        val rodCount = safeRodCount(input.rods)
        return when (kind) {
            BlankKind.EMPTY_RODS -> emptyRods()
            BlankKind.ZERO_DIAMETER -> zeroDiameter()
            BlankKind.NEG_DIGITS -> negativeDigits()
            BlankKind.ALL_NAN -> allNaN()
            BlankKind.OVERFLOW -> overflow(rodCount)
            BlankKind.UNDERFLOW -> underflow(rodCount)
            BlankKind.NORMAL -> BlankResult(
                kind = BlankKind.NORMAL,
                code = BlankKind.NORMAL.code,
                diameterMm = input.diameterMm,
                digits = input.digits,
                lengthMm = input.lengthMm,
                rodCount = rodCount,
                fallbackNote = "入参合法，未触发兜底",
                deterministic = true
            )
        }
    }

    /** 类别判定：顺序与主入口一致，先空清单、再非有限、再零径、负位、大小分档。 */
    fun classifyKind(input: BlankInput): BlankKind {
        if (isEmptyRods(input)) return BlankKind.EMPTY_RODS
        if (isAllNaN(input)) return BlankKind.ALL_NAN
        if (isZeroDiameter(input)) return BlankKind.ZERO_DIAMETER
        if (isNegativeDigits(input)) return BlankKind.NEG_DIGITS
        if (isOverflowInput(input)) return BlankKind.OVERFLOW
        if (isUnderflowInput(input)) return BlankKind.UNDERFLOW
        return BlankKind.NORMAL
    }

    /** 空筹判定：清单长度为零即归空筹，与数值字段无关。 */
    fun isEmptyRods(input: BlankInput): Boolean = input.rods.isEmpty()

    /** 全 NaN 判定：筹径或筹长任一非有限即归全 NaN；位数为整数不参与有限性判断。 */
    fun isAllNaN(input: BlankInput): Boolean =
        !input.diameterMm.isFinite() || !input.lengthMm.isFinite()

    /** 零筹径判定：筹径恰为零；NaN 已在前面分支拦截。 */
    fun isZeroDiameter(input: BlankInput): Boolean = input.diameterMm == 0.0

    /** 负位数判定：位数小于零即归负位数。 */
    fun isNegativeDigits(input: BlankInput): Boolean = input.digits < 0

    /** 极巨判定：任一数值字段越过对应上限即归极巨。 */
    fun isOverflowInput(input: BlankInput): Boolean =
        input.diameterMm > BlankLimits.MAX_DIAMETER_MM ||
            input.lengthMm > BlankLimits.MAX_LENGTH_MM ||
            input.digits > BlankLimits.MAX_DIGITS

    /** 极微判定：任一数值字段低于对应下限即归极微；零径已在前面分支拦截。 */
    fun isUnderflowInput(input: BlankInput): Boolean =
        input.diameterMm < BlankLimits.MIN_DIAMETER_MM ||
            input.lengthMm < BlankLimits.MIN_LENGTH_MM ||
            input.digits < BlankLimits.MIN_DIGITS

    /** 用筹清单条数：清单为空记零，避免对外暴露非法计数。 */
    private fun safeRodCount(rods: List<Double>): Int = rods.size.coerceAtLeast(0)

    /** 筹长夹档：供兜底视图复用，下限到上限之间。 */
    fun clampLength(lengthMm: Double): Double =
        lengthMm.coerceIn(BlankLimits.MIN_LENGTH_MM, BlankLimits.MAX_LENGTH_MM)

    /** 筹径夹档：供兜底视图复用，下限到上限之间。 */
    fun clampDiameter(diameterMm: Double): Double =
        diameterMm.coerceIn(BlankLimits.MIN_DIAMETER_MM, BlankLimits.MAX_DIAMETER_MM)

    /** 位数夹档：供兜底视图复用，一位到三十六位之间。 */
    fun clampDigits(digits: Int): Int =
        digits.coerceIn(BlankLimits.MIN_DIGITS, BlankLimits.MAX_DIGITS)

    /** 类别说明：把兜底类别落成可读注记，供界面与验收对照。 */
    fun describeKind(kind: BlankKind): String = "${kind.label}（码 ${kind.code}）"

    /** 默认值快照：下限口径常数，供空态视图与全 NaN 分支对照。 */
    fun defaults(): BlankDefaults = BlankDefaults(
        diameterMm = BlankLimits.MIN_DIAMETER_MM,
        digits = BlankLimits.MIN_DIGITS,
        lengthMm = BlankLimits.MIN_LENGTH_MM
    )

    /** 类别码反查标签：未知码回正常名，保证确定字符串。 */
    fun kindLabelByCode(code: Int): String = BlankKind.byCode(code).label

    /** 公开用筹条数：清单非负计数，供汇总台账直接取用。 */
    fun rodCountOf(input: BlankInput): Int = input.rods.size.coerceAtLeast(0)

    /** 默认筹长：下限口径常数，供空态视图占位展示。 */
    fun defaultLength(): Double = BlankLimits.MIN_LENGTH_MM

    /** 上限筹长：极巨分支夹档参照常数，供兜底视图对照。 */
    fun maxLength(): Double = BlankLimits.MAX_LENGTH_MM

    /** 上限筹径：极巨分支夹档参照常数，供兜底视图对照。 */
    fun maxDiameter(): Double = BlankLimits.MAX_DIAMETER_MM

    /**
     * 全字段夹档：把筹长、筹径、位数分别夹到合法档，清单条数原样保留；
     * 用于兜底视图展示折算后的安全取值，不改变入参本身。
     */
    fun clampAll(input: BlankInput): BlankResult {
        val kind = classifyKind(input)
        return BlankResult(
            kind = kind,
            code = kind.code,
            diameterMm = clampDiameter(input.diameterMm),
            digits = clampDigits(input.digits),
            lengthMm = clampLength(input.lengthMm),
            rodCount = input.rods.size.coerceAtLeast(0),
            fallbackNote = "全字段夹档折算",
            deterministic = true
        )
    }
}
