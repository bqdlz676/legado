package io.legado.app.core.host.charcoalkilnform

/**
 * 炭窑窑体形制注记：输入窑径、窑高、装柴量，推算装窑容积、封土量与单窑出炭量。
 * 本包只做木炭烧制工艺的数值注记，不涉及窑器、窑具、窑变与铁釜诸类。
 */

/** 判定状态码：全部以整数返回，越界走错误码而不是抛异常，便于上层按码分流。 */
object FormCode {
    /** 入参合法，推算完成。 */
    const val OK = 0

    /** 窑径非法：缺省、非数、非正或超出口径上下限。 */
    const val ERR_DIAMETER = 1

    /** 窑高非法：缺省、非数、非正或超出高度上下限。 */
    const val ERR_HEIGHT = 2

    /** 装柴量非法：非数或为负。 */
    const val ERR_WOOD = 3

    /** 装柴量超出窑体容积可承载的柴捆上限。 */
    const val ERR_OVERLOAD = 4

    /** 关键参数出现 NaN，无法参与数值推算。 */
    const val ERR_NAN = 5
}

/** 窑体形制推算所用的工艺常量，集中在此便于按窑口实测口径复核。 */
object FormConstant {
    /** 窑径下限（米）：小于此值不足以成窑，按越界处理。 */
    const val DIAMETER_MIN = 0.1

    /** 窑径上限（米）：民间炭窑常见口径 0.3–3 米，留余量到 6 米。 */
    const val DIAMETER_MAX = 6.0

    /** 窑高下限（米）：低于此值无法形成焖烧腔。 */
    const val HEIGHT_MIN = 0.1

    /** 窑高上限（米）：直筒窑过高会导致中部焖烧不透，取 5 米为界。 */
    const val HEIGHT_MAX = 5.0

    /** 装柴量下限（千克）：空窑记 0，再小即视为负装柴。 */
    const val WOOD_MIN = 0.0

    /** 装柴量上限（千克）：与 6 米口径窑的承载量级匹配，超出按极巨越界。 */
    const val WOOD_MAX = 50000.0

    /** 柴捆架空堆放密度（千克每立方米）：柴与柴之间留火道，密度低于实木。 */
    const val STACK_DENSITY = 350.0

    /** 封土层厚度（米）：侧封土与顶盖封土共用的经验厚度。 */
    const val EARTH_THICKNESS = 0.35

    /** 封土压实密度（千克每立方米）：取夯土常见区间中值。 */
    const val EARTH_DENSITY = 1600.0

    /** 干柴成炭率：木炭烧制经验区间 25%–30%，取中值 0.28 作默认推算。 */
    const val CARBON_RATE = 0.28
}

/**
 * 窑体形制入参。
 * @param diameterM 窑膛内径（米）
 * @param heightM 窑膛直筒高度（米）
 * @param woodLoadKg 计划装入柴捆总重（千克）
 */
data class FormInput(
    val diameterM: Double,
    val heightM: Double,
    val woodLoadKg: Double,
)

/**
 * 窑体形制推算结果。
 * @param status 见 [FormCode]，非 0 时其余数值按钳制后的兜底值给出，不返回 null。
 * @param volumeM3 装窑有效容积（立方米），按直筒圆柱近似。
 * @param sealingEarthKg 封土用量（千克），含侧封土与顶盖封土。
 * @param charcoalKg 单窑出炭量（千克），按成炭率折算装柴量。
 * @param fillRatio 装填比：实装柴重占窑容可承载柴重的比例，越接近 1 越满窑。
 * @param valid 本次推算是否可直接采用。
 * @param message 判定说明，供工艺注记留痕。
 */
data class FormResult(
    val status: Int,
    val volumeM3: Double,
    val sealingEarthKg: Double,
    val charcoalKg: Double,
    val fillRatio: Double,
    val valid: Boolean,
    val message: String,
)
