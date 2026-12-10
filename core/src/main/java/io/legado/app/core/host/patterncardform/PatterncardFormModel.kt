package io.legado.app.core.host.patterncardform

// 花板形制层：只承载形制参数、派生指标与计算结果，不做任何平台 IO，保证纯函数可被单测直接回归。

/** 错误码口径：0 表示形制可计算；其余为越界后的确定状态，调用方按码分流而不是 try-catch。 */
const val FORM_OK = 0
/** 孔数为负：物理上不存在负孔位，直接判非法，不做绝对值兜底。 */
const val FORM_ERR_HOLES = 1
/** 板长非正、NaN 或无穷：长度是刚度与耗时的分母之一，必须先拦截。 */
const val FORM_ERR_LENGTH = 2
/** 板厚非正、NaN 或无穷：厚度参与刚度与重量，非法时不得参与运算。 */
const val FORM_ERR_THICKNESS = 3
/** 任一参数超过形制上限：留待外层兜底钳制，本层只报告越界事实。 */
const val FORM_ERR_OVERSIZE = 4

/**
 * 形制输入：孔数（枚）、板长（寸）、板厚（分）。
 * 单位沿用传统织机花板惯例，层内只做相对换算，不换算成公制，避免引入外部单位表。
 */
data class PatterncardFormInput(
    val holes: Int,
    val length: Double,
    val thickness: Double
)

/**
 * 形制结果：单板纹样数、孔位密度、估算板重、板链刚度、刚度档位、换板耗时、耗时档位。
 * 非法输入也返回确定对象，数值字段回退到安全默认值，禁止返回 null 或抛异常。
 */
data class PatterncardFormResult(
    val patternCount: Int,
    val holeDensity: Double,
    val boardWeight: Double,
    val stiffness: Double,
    val stiffnessGrade: String,
    val swapSeconds: Double,
    val swapGrade: String,
    val errorCode: Int,
    val message: String
)

/**
 * 形制边界常量。
 * 上下限与兜底包保持同一口径，避免两包各自拍脑袋导致同一份输入在两包结论相反。
 */
object PatterncardFormLimits {
    /** 单板孔数上限：超过即视为花板规格越界。 */
    const val MAX_HOLES = 10000
    /** 板长上限（寸）：超过说明形制输入不可信。 */
    const val MAX_LENGTH = 5000.0
    /** 板厚上限（分）：厚板超过此值按越界处理。 */
    const val MAX_THICKNESS = 100.0
    /** 板长下限（寸）：低于此值视为极微输入。 */
    const val MIN_LENGTH = 1.0
    /** 板厚下限（分）：低于此值视为极微输入。 */
    const val MIN_THICKNESS = 0.1
    /** 单位体积板重系数：用于把厚长换算成相对板重，只做层内比较。 */
    const val UNIT_WEIGHT = 0.02
}

/** 刚度档位阈值：低于下阈记软，中段记中，高段记刚，上阈以上记极刚。 */
object StiffnessGrade {
    const val SOFT = "软"
    const val MEDIUM = "中"
    const val RIGID = "刚"
    const val VERY_RIGID = "极刚"
    /** 软/中分界。 */
    const val BOUND_MEDIUM = 5.0
    /** 中/刚分界。 */
    const val BOUND_RIGID = 15.0
    /** 刚/极刚分界。 */
    const val BOUND_VERY = 30.0
}

/** 耗时档位阈值：按单板换板秒数分快、中、慢、极慢四档。 */
object SwapGrade {
    const val FAST = "快"
    const val NORMAL = "中"
    const val SLOW = "慢"
    const val VERY_SLOW = "极慢"
    /** 快/中分界（秒）。 */
    const val BOUND_NORMAL = 2.0
    /** 中/慢分界（秒）。 */
    const val BOUND_SLOW = 5.0
    /** 慢/极慢分界（秒）。 */
    const val BOUND_VERY = 15.0
}
