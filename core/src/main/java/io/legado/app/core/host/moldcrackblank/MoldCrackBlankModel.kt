package io.legado.app.core.host.moldcrackblank

/**
 * 兜底输入模型：承载一笔形制录入的长、宽、厚原始值。
 *
 * 适用条件：本包专做六种异常输入的确定性兜底，不与形制核算包互相调用；
 * 原始值可能为零、负值、NaN、无穷大、超上限或低下限，Host 逐类落档。
 */
data class BlankStickInput(
    /** 锭长（cm），可能非法 */
    val length: Double,
    /** 锭宽（cm），可能非法 */
    val width: Double,
    /** 锭厚（cm），可能非法 */
    val thickness: Double
) {

    /** 三边是否全为零：空墨锭的判定依据 */
    fun isAllZero(): Boolean = length == 0.0 && width == 0.0 && thickness == 0.0

    /** 三边是否均非有限数：全 NaN/无穷大的判定依据 */
    fun isAllNonFinite(): Boolean =
        !length.isFinite() && !width.isFinite() && !thickness.isFinite()

    /** 锭长是否为负：负锭长的判定依据 */
    fun isNegativeLength(): Boolean = length < 0.0

    /** 锭宽是否为零：零锭宽的判定依据（其余两边非零） */
    fun isZeroWidth(): Boolean = width == 0.0

    /** 三边是否含单值非有限数：残余非法量，归入极微档 */
    fun hasNonFinite(): Boolean =
        !length.isFinite() || !width.isFinite() || !thickness.isFinite()

    /** 三边数值清单：长、宽、厚依次排列，供逐边扫描复用 */
    fun sideValues(): List<Double> = listOf(length, width, thickness)

    /** 一行紧凑标签：三边数值并列，便于异常批次留痕 */
    fun compactLabel(): String = "长${length}·宽${width}·厚${thickness}"

    /** 非零边数：全零时为 0，用于区分空锭与缺一边的残锭 */
    fun nonZeroSideCount(): Int = sideValues().count { it != 0.0 }

    /** 零边数：全零时为 3，零宽残锭为 1，供区分空锭与单边缺失 */
    fun zeroSideCount(): Int = sideValues().count { it == 0.0 }
}

/**
 * 兜底状态枚举：合法一档，六种异常各占一档。
 * 状态顺序即判定优先级参考，Host 按枚举注释中的先后落档。
 */
enum class BlankStatus(
    /** 状态中文名，用于注记文案 */
    val label: String,
    /** 是否为合法档；异常档均为 false */
    val legal: Boolean
) {
    /** 合法锭体：三个尺寸均为有限正数且落在区间内 */
    VALID("合法", true),

    /** 空墨锭：长宽厚全为零，相当于没有录入锭体 */
    EMPTY("空墨锭", false),

    /** 零锭宽：宽度为零，锭体压不成形 */
    ZERO_WIDTH("零锭宽", false),

    /** 负锭长：长度为负，属录入笔误 */
    NEGATIVE_LENGTH("负锭长", false),

    /** 参数全 NaN：三个尺寸均不是有限数，无法折算 */
    ALL_NAN("参数全 NaN", false),

    /** 极巨：任一单边超过上限，按录入串档兜底 */
    OVERSIZE("极巨", false),

    /** 极微：任一单边低于下限，含单值 NaN、负宽负厚等残余非法量 */
    UNDERSIZE("极微", false);

    /** 是否为异常档：与 [legal] 相反，供统计分支直接判断 */
    fun isIllegal(): Boolean = !legal
}

/**
 * 兜底结果对象：状态、体积与中文注记齐全，禁止 null、禁止抛异常。
 * [volumeCm3] 非法档一律为 0.0，合法档为实际体积，保证上层取到确定值。
 */
data class BlankOutcome(
    /** 落定状态 */
    val status: BlankStatus,
    /** 折算体积（cm³）；非法档为 0.0 */
    val volumeCm3: Double,
    /** 中文注记：说明落档理由，可直接留档 */
    val note: String
) {
    /** 是否合法锭体；上层按此分流到核算链路 */
    fun isValid(): Boolean = status.legal

    /** 是否异常兜底档；与 [isValid] 相反 */
    fun isIllegal(): Boolean = status.isIllegal()

    /** 状态中文名直取，避免上层自行拼枚举文案 */
    fun label(): String = status.label
}
