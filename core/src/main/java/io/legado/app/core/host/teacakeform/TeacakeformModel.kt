package io.legado.app.core.host.teacakeform

/**
 * 茶形规格模型：输入茶饼/散茶的直径、厚度、投茶量，推导茶水比、展开面积、耐泡次与紧密度档。
 *
 * 为什么模型只装数据与归因码：Host 负责校验顺序与计算，Stats 负责汇总；三者拆开后
 * 单测可以直接构造 Model 断言归因，不必走完整状态机。纯 JVM，不碰 IO 与系统时钟。
 */

/** 茶形类别：CAKE 紧压饼茶；LOOSE 散茶。两类的展开面积口径与基准茶水比不同。 */
enum class FormKind {
    CAKE,
    LOOSE,
}

/** 紧密度档：按生茶密度落档，供前端选注水量与出汤节奏；UNKNOWN 用于非法回落。 */
enum class CompactTier {
    LOOSE,
    MEDIUM,
    COMPACT,
    UNKNOWN,
}

/**
 * 归因错误码：OK 为合法；其余逐项对应一类非法入参。
 * 为什么用枚举码而不是抛异常：越界输入属于业务可预期分支，调用方需要按码分支提示，
 * 抛异常会把可预期的规格错误变成崩溃路径，与本单“越界返回确定对象”的口径冲突。
 */
enum class FormReason {
    OK,
    DIAMETER_NAN,
    DIAMETER_INVALID,
    THICKNESS_NAN,
    THICKNESS_INVALID,
    TEA_NAN,
    TEA_ZERO,
    TEA_INVALID,
    OUT_OF_RANGE,
}

/** 规格输入：直径 mm、厚度 mm、投茶量 g、茶形类别。全部用 Double 以便承接 NaN 探测。 */
data class FormInput(
    val diameterMm: Double,
    val thicknessMm: Double,
    val teaGrams: Double,
    val kind: FormKind,
)

/**
 * 推导结果：合法时 ratio 为每克茶配水毫升数，areaMm2 为展开面积，brewCount 为耐泡次；
 * waterMl 为按投茶量折算的总注水量，tier 为紧密度档。
 * 非法时这些量回落为安全零值，tier=UNKNOWN，valid=false，reason 给出错误码，note 为人读说明。
 * 为什么字段不允许 null：调用方直接解构取值，null 会把非法分支再变成空指针风险。
 */
data class FormResult(
    val reason: FormReason,
    val ratio: Double,
    val areaMm2: Double,
    val brewCount: Int,
    val density: Double,
    val waterMl: Double,
    val tier: CompactTier,
    val valid: Boolean,
    val note: String,
) {
    companion object {
        /** 初始空态：尚未 resolve 时的确定对象，零值与未决归因，禁止返回 null。 */
        fun initial(): FormResult = FormResult(
            reason = FormReason.OUT_OF_RANGE,
            ratio = 0.0,
            areaMm2 = 0.0,
            brewCount = 0,
            density = 0.0,
            waterMl = 0.0,
            tier = CompactTier.UNKNOWN,
            valid = false,
            note = "尚未解析",
        )
    }
}

/** 规格上下界（mm / g）。软界用于常规茶饼范围，硬界用于物理不可能值，超出硬界落 OUT_OF_RANGE。 */
object FormBounds {
    const val DIAMETER_MIN: Double = 20.0
    const val DIAMETER_MAX: Double = 500.0
    const val THICKNESS_MIN: Double = 1.0
    const val THICKNESS_MAX: Double = 100.0
    const val TEA_MIN: Double = 1.0
    const val TEA_MAX: Double = 500.0
    const val DIAMETER_HARD: Double = 100000.0
    const val THICKNESS_HARD: Double = 10000.0
    const val TEA_HARD: Double = 100000.0

    /** 茶水比合理区间：低于 12 味浓苦涩，高于 30 味薄水淡。 */
    const val RATIO_MIN: Double = 12.0
    const val RATIO_MAX: Double = 30.0

    /** 耐泡次物理区间：3 泡以下不耐饮，15 泡以上紧密度不现实。 */
    const val BREW_MIN: Int = 3
    const val BREW_MAX: Int = 15

    /** 紧密度密度分界（g/cm³）：0.8 以下偏松，1.2 以上偏紧。 */
    const val DENSITY_LOOSE: Double = 0.8
    const val DENSITY_COMPACT: Double = 1.2
}
