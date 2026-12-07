package io.legado.app.core.host.pipebowlform

import kotlin.math.PI
import kotlin.math.pow

/**
 * 斗身形制口径模型：仅做木石雕刻与气路工艺注记，不涉及任何使用说明。
 * 为什么把几何假设写死在模型层：Host 只负责校验与编排，公式与常数集中在 Model，
 * 便于后续按坯料实测口径统一调整，避免系数散落在流程代码里。
 */

/** 斗钵内径合法区间（mm）：下限取可握持小钵，上限取大型钵，越界由 Host 判错误码。 */
const val FORM_BOWL_DIAMETER_MIN_MM = 8.0
const val FORM_BOWL_DIAMETER_MAX_MM = 40.0

/** 钵深合法区间（mm）：与内径成比例但单独设限，防止深钵裂坯。 */
const val FORM_BOWL_DEPTH_MIN_MM = 12.0
const val FORM_BOWL_DEPTH_MAX_MM = 70.0

/** 柄长合法区间（mm）：零柄与负柄在兜底模块处理，本模块按越界返回错误码。 */
const val FORM_STEM_LENGTH_MIN_MM = 20.0
const val FORM_STEM_LENGTH_MAX_MM = 180.0

/** 钵深/内径比例区间：雕刻常例深径比落在 1.2–2.6，超出视为比例失调，单列错误码。 */
const val FORM_DEPTH_RATIO_MIN = 1.2
const val FORM_DEPTH_RATIO_MAX = 2.6

/** 钵底内径相对开口内径的收底比：雕刻常例为圆台收底，0.70 为保守注记值。 */
const val BOTTOM_TAPER_RATIO = 0.70

/** 柄内孔孔径相对斗钵内径的比例：气路工艺常例，仅作注记。 */
const val STEM_BORE_RATIO = 0.18

/** 钵腔松散装填系数：丝料在钵内占腔体的体积比，用于折算单斗口径。 */
const val FILL_FACTOR = 0.55

/** 干丝松散堆积密度口径（g/cm³）：仅作工艺折算注记，不代表实测配方。 */
const val TOBACCO_BULK_DENSITY_G_PER_CM3 = 0.18

/** mm³ 换算 cm³（mL）的除数：1 cm³ = 1000 mm³，集中在此避免魔法数。 */
const val MM3_PER_CM3 = 1000.0

/** 面积换算除数：1 cm² = 100 mm²，用于把截面口径折成 cm² 注记。 */
const val MM2_PER_CM2 = 100.0

/**
 * 形制输入：三项尺寸均以毫米计。
 * 为什么用 Double：雕刻量取允许小数；非法值由 Host 拦截，Model 不抛异常。
 */
data class FormInput(
    val bowlInnerDiameterMm: Double,
    val bowlDepthMm: Double,
    val stemLengthMm: Double,
)

/**
 * 形制结果：错误码 0 为成功，非零为越界/非数值；数值字段在失败时回退为 0.0。
 * 为什么失败也返回对象而不是抛异常：调用方需按错误码分流，避免上层 try/catch 散落。
 */
data class FormResult(
    val ok: Boolean,
    val errorCode: Int,
    val bowlVolumeMl: Double,
    val stemBoreVolumeMl: Double,
    val tobaccoGrams: Double,
    val mouthAreaCm2: Double,
    val boreAreaCm2: Double,
    val depthRatio: Double,
    val message: String,
)

/** 单字段校验记录：字段名、是否通过、说明，供 Host 逐项留痕。 */
data class FormFieldCheck(
    val field: String,
    val valid: Boolean,
    val message: String,
)

/** 错误码表：逐项列出便于测试等值断言，注释说明触发条件。 */
const val FORM_CODE_OK = 0
const val FORM_CODE_NON_FINITE = 1 // 任一参数为 NaN 或无穷大
const val FORM_CODE_DIAMETER_OUT = 2 // 内径越界
const val FORM_CODE_DEPTH_OUT = 3 // 钵深越界
const val FORM_CODE_STEM_OUT = 4 // 柄长越界
const val FORM_CODE_GUARD_ZERO = 5 // 除零防御触发（理论不可达）
const val FORM_CODE_RATIO_OUT = 6 // 深径比超出雕刻常例区间

/** 错误码说明表：码 → 文案，统计层与提示层统一引用，避免文案散落。 */
val FORM_CODE_MESSAGES: Map<Int, String> = mapOf(
    FORM_CODE_OK to "形制口径成立",
    FORM_CODE_NON_FINITE to "参数含非有限值",
    FORM_CODE_DIAMETER_OUT to "斗钵内径越界",
    FORM_CODE_DEPTH_OUT to "钵深越界",
    FORM_CODE_STEM_OUT to "柄长越界",
    FORM_CODE_GUARD_ZERO to "口径下限异常",
    FORM_CODE_RATIO_OUT to "深径比失调",
)

/**
 * 钵容积：圆台体积 V = πh/12 · (D² + D·d + d²)，d = 收底比 · D。
 * 适用条件：开口内径与钵深均已通过区间校验；h 为正时公式单调可算。
 */
fun bowlVolumeMl(diameterMm: Double, depthMm: Double): Double {
    val bottom = diameterMm * BOTTOM_TAPER_RATIO
    val top2 = diameterMm.pow(2)
    val cross = diameterMm * bottom
    val bottom2 = bottom.pow(2)
    val mm3 = PI * depthMm / 12.0 * (top2 + cross + bottom2)
    return mm3 / MM3_PER_CM3
}

/**
 * 柄内孔容：等径直孔 V = π/4 · 孔径² · 柄长。
 * 适用条件：柄长为正；孔径由内径比例导出，不另设输入，保证口径一致。
 */
fun stemBoreVolumeMl(diameterMm: Double, stemLengthMm: Double): Double {
    val boreMm = diameterMm * STEM_BORE_RATIO
    val mm3 = PI / 4.0 * boreMm.pow(2) * stemLengthMm
    return mm3 / MM3_PER_CM3
}

/**
 * 单斗耗丝量口径：钵容积 × 装填系数 × 堆积密度。
 * 适用条件：钵容积为正；密度为注记常数，失败场景由 Host 回退 0.0。
 */
fun tobaccoGrams(bowlVolumeMl: Double): Double {
    return bowlVolumeMl * FILL_FACTOR * TOBACCO_BULK_DENSITY_G_PER_CM3
}

/** 钵口截面积（cm²）：π/4 · D²，用于对照柄孔截面判断气路收放比例。 */
fun mouthAreaCm2(diameterMm: Double): Double {
    val mm2 = PI / 4.0 * diameterMm.pow(2)
    return mm2 / MM2_PER_CM2
}

/** 柄孔截面积（cm²）：π/4 · 孔径²，与钵口面积同口径便于比值注记。 */
fun boreAreaCm2(diameterMm: Double): Double {
    val boreMm = diameterMm * STEM_BORE_RATIO
    val mm2 = PI / 4.0 * boreMm.pow(2)
    return mm2 / MM2_PER_CM2
}

/** 深径比：钵深 / 内径；内径为零时回退 0.0，避免除零。 */
fun depthRatio(diameterMm: Double, depthMm: Double): Double {
    if (diameterMm <= 0.0) return 0.0
    return depthMm / diameterMm
}
