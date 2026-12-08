package io.legado.app.core.host.hollowspotblank

/**
 * 六种兜底宿主（hollowspotblank）。
 * 原则：任何脏输入都转成有限、合法、确定的结果；不返回 null，不抛异常。
 * 兜底优先级：全空 → 全 NaN → 负粒度 → 零厚度 → 极巨 → 极微，
 * 一条输入只记一个主档位，避免同一结果被重复标记。
 */
object HollowspotblankHost {

    // 脏值判定：NaN 与无穷大都不能参与区间比较，按缺值处理。
    private fun isDirty(x: Double?): Boolean =
        x == null || x.isNaN() || x.isInfinite()

    // 单值安全截断：脏值回落默认值；合法区间内取值，越界截到边界。
    private fun clamp(value: Double?, min: Double, max: Double, default: Double): Double {
        if (isDirty(value)) return default
        return (value ?: default).coerceIn(min, max)
    }

    // 组装结果的公共出口：所有字段先过截断，再带档位与备注返回。
    private fun build(
        length: Double,
        width: Double,
        thickness: Double,
        grit: Double,
        case: BlankCase,
        note: String
    ): BlankSafeResult = BlankSafeResult(
        lengthMm = length,
        widthMm = width,
        thicknessMm = thickness,
        gritMesh = grit,
        case = case,
        recovered = case != BlankCase.NONE,
        note = note
    )

    /** 兜底一：空磨石——整段输入缺失，按基准形制补位。 */
    fun fromNull(): BlankSafeResult = build(
        length = BLANK_DEFAULT_LENGTH,
        width = BLANK_DEFAULT_WIDTH,
        thickness = BLANK_DEFAULT_THICK,
        grit = BLANK_DEFAULT_GRIT,
        case = BlankCase.EMPTY_STONE,
        note = "磨石记录为空，已按基准形制补位"
    )

    /** 兜底二：零厚度——厚度记 0，抬到基准厚度；其余字段照常截断。 */
    fun zeroThickness(
        length: Double?,
        width: Double?,
        grit: Double?
    ): BlankSafeResult = build(
        length = clamp(length, BLANK_LENGTH_MIN, BLANK_LENGTH_MAX, BLANK_DEFAULT_LENGTH),
        width = clamp(width, BLANK_WIDTH_MIN, BLANK_WIDTH_MAX, BLANK_DEFAULT_WIDTH),
        thickness = BLANK_DEFAULT_THICK,
        grit = clamp(grit, BLANK_GRIT_MIN, BLANK_GRIT_MAX, BLANK_DEFAULT_GRIT),
        case = BlankCase.ZERO_THICKNESS,
        note = "厚度为零，已抬到基准厚度"
    )

    /** 兜底三：负磨料粒度——目数为负，回落到基准中值目数；其余截断。 */
    fun negativeGrit(
        length: Double?,
        width: Double?,
        thickness: Double?,
        grit: Double?
    ): BlankSafeResult = build(
        length = clamp(length, BLANK_LENGTH_MIN, BLANK_LENGTH_MAX, BLANK_DEFAULT_LENGTH),
        width = clamp(width, BLANK_WIDTH_MIN, BLANK_WIDTH_MAX, BLANK_DEFAULT_WIDTH),
        thickness = clamp(thickness, BLANK_THICK_MIN, BLANK_THICK_MAX, BLANK_DEFAULT_THICK),
        grit = BLANK_DEFAULT_GRIT,
        case = BlankCase.NEGATIVE_GRIT,
        note = "磨料粒度为负，已取基准中值目数"
    )

    /** 兜底四：参数全 NaN——四项均非实数，全部回落到基准值。 */
    fun allNaN(): BlankSafeResult = build(
        length = BLANK_DEFAULT_LENGTH,
        width = BLANK_DEFAULT_WIDTH,
        thickness = BLANK_DEFAULT_THICK,
        grit = BLANK_DEFAULT_GRIT,
        case = BlankCase.ALL_NAN,
        note = "四项参数均为 NaN 或无穷大，已全部基准化"
    )

    /** 兜底五：极巨——任一项超上限，该项截断到上限，其余正常截断。 */
    fun huge(
        length: Double?,
        width: Double?,
        thickness: Double?,
        grit: Double?
    ): BlankSafeResult = build(
        length = clamp(length, BLANK_LENGTH_MIN, BLANK_LENGTH_MAX, BLANK_LENGTH_MAX),
        width = clamp(width, BLANK_WIDTH_MIN, BLANK_WIDTH_MAX, BLANK_WIDTH_MAX),
        thickness = clamp(thickness, BLANK_THICK_MIN, BLANK_THICK_MAX, BLANK_THICK_MAX),
        grit = clamp(grit, BLANK_GRIT_MIN, BLANK_GRIT_MAX, BLANK_GRIT_MAX),
        case = BlankCase.HUGE,
        note = "存在超上限的极巨输入，已截断到上限"
    )

    /** 兜底六：极微——任一项低于下限，该项抬到下限，其余正常截断。 */
    fun tiny(
        length: Double?,
        width: Double?,
        thickness: Double?,
        grit: Double?
    ): BlankSafeResult = build(
        length = clamp(length, BLANK_LENGTH_MIN, BLANK_LENGTH_MAX, BLANK_LENGTH_MIN),
        width = clamp(width, BLANK_WIDTH_MIN, BLANK_WIDTH_MAX, BLANK_WIDTH_MIN),
        thickness = clamp(thickness, BLANK_THICK_MIN, BLANK_THICK_MAX, BLANK_THICK_MIN),
        grit = clamp(grit, BLANK_GRIT_MIN, BLANK_GRIT_MAX, BLANK_GRIT_MIN),
        case = BlankCase.TINY,
        note = "存在低于下限的极微输入，已抬到下限"
    )

    // 判断四项是否全部缺值：用于识别空磨石场景。
    private fun allNull(
        length: Double?, width: Double?, thickness: Double?, grit: Double?
    ): Boolean = listOf(length, width, thickness, grit).all { it == null }

    // 判断四项是否全部脏值：用于识别全 NaN 场景。
    private fun allDirty(
        length: Double?, width: Double?, thickness: Double?, grit: Double?
    ): Boolean = listOf(length, width, thickness, grit).all { isDirty(it) }

    /**
     * 通用兜底分发：按优先级识别档位后落到对应工厂。
     * 适用条件：外部输入可能为 null、NaN、越界或合法；返回值永远确定。
     * 档位按固定优先级逐级收口，一条输入只记一个主档，避免同一脏结果在多个兜底情形里重复计数。
     */
    fun sanitize(
        length: Double?,
        width: Double?,
        thickness: Double?,
        grit: Double?
    ): BlankSafeResult {
        // 全空：空磨石兜底。
        if (allNull(length, width, thickness, grit)) return fromNull()
        // 全脏：全 NaN 兜底，优先级高于单项越界。
        if (allDirty(length, width, thickness, grit)) return allNaN()
        // 负目数：负粒度兜底；零目数一并归入，目数下限远高于零。
        if (grit != null && !grit.isNaN() && !grit.isInfinite() && grit < BLANK_GRIT_MIN) {
            return if (grit < 0.0) {
                negativeGrit(length, width, thickness, grit)
            } else {
                tiny(length, width, thickness, grit)
            }
        }
        // 厚度显式为零：零厚度兜底，区别于负厚度（归极微）。
        if (thickness != null && thickness == 0.0) {
            return zeroThickness(length, width, grit)
        }
        // 任一项超上限：极巨兜底。
        val tooHuge = listOf(
            length to BLANK_LENGTH_MAX, width to BLANK_WIDTH_MAX,
            thickness to BLANK_THICK_MAX, grit to BLANK_GRIT_MAX
        ).any { (v, max) -> v != null && !isDirty(v) && v > max }
        if (tooHuge) return huge(length, width, thickness, grit)
        // 任一项低于下限（负值或过小）：极微兜底。
        val tooTiny = listOf(
            length to BLANK_LENGTH_MIN, width to BLANK_WIDTH_MIN,
            thickness to BLANK_THICK_MIN, grit to BLANK_GRIT_MIN
        ).any { (v, min) -> v != null && !isDirty(v) && v < min }
        if (tooTiny) return tiny(length, width, thickness, grit)
        // 全部合法：原样截断后按正常档返回，不标记 recovered。
        return build(
            length = clamp(length, BLANK_LENGTH_MIN, BLANK_LENGTH_MAX, BLANK_DEFAULT_LENGTH),
            width = clamp(width, BLANK_WIDTH_MIN, BLANK_WIDTH_MAX, BLANK_DEFAULT_WIDTH),
            thickness = clamp(thickness, BLANK_THICK_MIN, BLANK_THICK_MAX, BLANK_DEFAULT_THICK),
            grit = clamp(grit, BLANK_GRIT_MIN, BLANK_GRIT_MAX, BLANK_DEFAULT_GRIT),
            case = BlankCase.NONE,
            note = "输入合法，未触发兜底"
        )
    }

    // 确定性校验：四个字段必须有限且落在各自区间内；
    // 适用条件：验收侧用它确认兜底结果没有漏网的脏值。
    fun isDeterminate(result: BlankSafeResult): Boolean {
        val lengthOk = result.lengthMm.isFinite() &&
            result.lengthMm in BLANK_LENGTH_MIN..BLANK_LENGTH_MAX
        val widthOk = result.widthMm.isFinite() &&
            result.widthMm in BLANK_WIDTH_MIN..BLANK_WIDTH_MAX
        val thickOk = result.thicknessMm.isFinite() &&
            result.thicknessMm in BLANK_THICK_MIN..BLANK_THICK_MAX
        val gritOk = result.gritMesh.isFinite() &&
            result.gritMesh in BLANK_GRIT_MIN..BLANK_GRIT_MAX
        return lengthOk && widthOk && thickOk && gritOk
    }

    // 长度安全截断公开入口：脏值回默认长度，越界截到区间边界。
    fun safeLength(value: Double?): Double =
        clamp(value, BLANK_LENGTH_MIN, BLANK_LENGTH_MAX, BLANK_DEFAULT_LENGTH)

    // 宽度安全截断公开入口：口径同长度。
    fun safeWidth(value: Double?): Double =
        clamp(value, BLANK_WIDTH_MIN, BLANK_WIDTH_MAX, BLANK_DEFAULT_WIDTH)

    // 厚度安全截断公开入口：零厚度由分发档单独识别，这里只做区间兜底。
    fun safeThickness(value: Double?): Double =
        clamp(value, BLANK_THICK_MIN, BLANK_THICK_MAX, BLANK_DEFAULT_THICK)

    // 目数安全截断公开入口：负值与脏值回基准目数。
    fun safeGrit(value: Double?): Double =
        clamp(value, BLANK_GRIT_MIN, BLANK_GRIT_MAX, BLANK_DEFAULT_GRIT)

    // 只判档位不落结果：供上层先分流再决定是否组装兜底对象。
    fun classify(
        length: Double?,
        width: Double?,
        thickness: Double?,
        grit: Double?
    ): BlankCase {
        if (allNull(length, width, thickness, grit)) return BlankCase.EMPTY_STONE
        if (allDirty(length, width, thickness, grit)) return BlankCase.ALL_NAN
        if (grit != null && !isDirty(grit) && grit < 0.0) return BlankCase.NEGATIVE_GRIT
        if (thickness != null && thickness == 0.0) return BlankCase.ZERO_THICKNESS
        val huge = listOf(
            length to BLANK_LENGTH_MAX, width to BLANK_WIDTH_MAX,
            thickness to BLANK_THICK_MAX, grit to BLANK_GRIT_MAX
        ).any { (v, max) -> v != null && !isDirty(v) && v > max }
        if (huge) return BlankCase.HUGE
        val tiny = listOf(
            length to BLANK_LENGTH_MIN, width to BLANK_WIDTH_MIN,
            thickness to BLANK_THICK_MIN, grit to BLANK_GRIT_MIN
        ).any { (v, min) -> v != null && !isDirty(v) && v < min }
        if (tiny) return BlankCase.TINY
        return BlankCase.NONE
    }

    // 档位说明文案：取枚举 label，附回落方式简述。
    fun describe(case: BlankCase): String = when (case) {
        BlankCase.NONE -> "输入合法"
        BlankCase.EMPTY_STONE -> "空记录，基准补位"
        BlankCase.ZERO_THICKNESS -> "零厚度，抬到保底厚度"
        BlankCase.NEGATIVE_GRIT -> "负粒度，取基准目数"
        BlankCase.ALL_NAN -> "全脏值，四项基准化"
        BlankCase.HUGE -> "超上限，截断到边界"
        BlankCase.TINY -> "低于下限，抬到边界"
    }

    // 回落来源标记：基准补位类记 baseline，边界截断类记 clamp。
    fun sourceOf(case: BlankCase): String = when (case) {
        BlankCase.EMPTY_STONE, BlankCase.ALL_NAN, BlankCase.NEGATIVE_GRIT -> BLANK_SOURCE_BASELINE
        BlankCase.HUGE, BlankCase.TINY, BlankCase.ZERO_THICKNESS -> BLANK_SOURCE_CLAMP
        BlankCase.NONE -> BLANK_SOURCE_BASELINE
    }
}
