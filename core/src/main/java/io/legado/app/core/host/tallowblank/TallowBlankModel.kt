package io.legado.app.core.host.tallowblank

/**
 * 六种空态标签 + 正常态；每种 case 对应一条确定兜底路径，不允许落到未分类分支。
 * 为什么标签用枚举而不是字符串：分支收口靠类型穷尽，新增 case 时编译器会逼着补兜底。
 */
enum class BlankCase(val tag: String) {
    /** 空尺寸：任一入参为 null。 */
    EMPTY("空尺寸"),

    /** 零径：口径为零，半径分母不可用。 */
    ZERO_DIAMETER("零径"),

    /** 负孔：开孔为负，钳到零。 */
    NEGATIVE_APERTURE("负孔"),

    /** 全 NaN：三项均非数值，按默认灯罩兜底。 */
    ALL_NAN("全 NaN"),

    /** 极巨：超量程，逐项封顶。 */
    HUGE("极巨"),

    /** 极微：低于下限，逐项封底。 */
    TINY("极微"),

    /** 正常：原样收口，未做修复。 */
    OK("正常");

    companion object {
        /** 按标签找 case；找不到回落到正常态，保证外部探测不抛异常。 */
        fun byTag(tag: String): BlankCase = entries.firstOrNull { it.tag == tag } ?: OK
    }
}

/**
 * 空态兜底快照：原始可空值 + 修复后确定值 + case 标签 + 修复标志 + 错误码。
 * 为什么修复后值也进模型：调用方拿快照即可渲染，不必再判断空态分支重算一遍。
 */
data class TallowBlankModel(
    val rawHeight: Double?,
    val rawDiameter: Double?,
    val rawAperture: Double?,
    val heightMm: Double,
    val diameterMm: Double,
    val apertureMm: Double,
    val caseTag: BlankCase,
    val recovered: Boolean,
    val errorCode: Int,
    val errorMessage: String
) {

    /** 成功判读：errorCode 为 0 即正常态；兜底态 errorCode 非零但字段全部确定。 */
    val isValid: Boolean
        get() = errorCode == 0

    /** 修复后三项是否全为有限值：兜底契约的硬指标，测试按此断言不崩不 null。 */
    val recoveredFinite: Boolean
        get() = heightMm.isFinite() && diameterMm.isFinite() && apertureMm.isFinite()

    /** 是否被兜底修复的异常态：修复标志为真且不是正常态。 */
    val isRecoveredCase: Boolean
        get() = recovered && caseTag != BlankCase.OK

    /** 原始入参是否齐全：三项非 null，供空态回填前判断原始数据完整度。 */
    val rawPresent: Boolean
        get() = rawHeight != null && rawDiameter != null && rawAperture != null

    /** 错误码是否对应六种已知兜底态：0 为正常，非 0 均可回源到 case 标签。 */
    val knownErrorCode: Boolean
        get() = errorCode == 0 || errorCode in 1..6

    companion object {
        /** 空尺寸：存在 null 入参。 */
        const val ERR_EMPTY = 1

        /** 零径：口径为零。 */
        const val ERR_ZERO_DIAMETER = 2

        /** 负孔：开孔为负。 */
        const val ERR_NEGATIVE_APERTURE = 3

        /** 全 NaN：三项均非数值。 */
        const val ERR_ALL_NAN = 4

        /** 极巨：超量程。 */
        const val ERR_HUGE = 5

        /** 极微：低于下限。 */
        const val ERR_TINY = 6

        /** 量程上限：毫米计，超过封顶到该值。 */
        const val MAX_DIM_MM = 1.0e6

        /** 量程下限：毫米计，低于封底到该值。 */
        const val MIN_DIM_MM = 1.0e-9

        /** 默认兜底高度：空尺寸与全 NaN 共用，保证空态可复现。 */
        const val FALLBACK_HEIGHT = 100.0

        /** 默认兜底口径：零径与空态共用。 */
        const val FALLBACK_DIAMETER = 60.0

        /** 默认兜底开孔：空态与全 NaN 共用。 */
        const val FALLBACK_APERTURE = 30.0

        /** 六种异常态加正常态的完整清单：供遍历与测试核对分支穷尽。 */
        val ALL_CASES: List<BlankCase> = BlankCase.entries
    }
}
