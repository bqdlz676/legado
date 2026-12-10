package io.legado.app.core.host.bamboowareform

/**
 * 器形输入模型：口径、底径、高、篾距。
 * 只做竹编工艺注记的几何估算，单位统一为厘米；不接平台 IO，不依赖 Android。
 */
data class FormInput(
    /** 口径：器物上口外沿直径，厘米；圆台顶面直径。 */
    val topDiameter: Double,
    /** 底径：器物下底外沿直径，厘米；圆台底面直径。 */
    val bottomDiameter: Double,
    /** 器高：口沿到底足的垂直高度，厘米。 */
    val height: Double,
    /** 篾距：横向缠绕篾圈之间的净间距，厘米；越小则圈数越多、用料越长。 */
    val stripSpacing: Double
)

/**
 * 器形结果模型：几何量与工艺量一次落盘。
 * 失败时 valid 为 false、errorCode 标记原因，其余数值字段给确定零值，
 * 上层按错误码兜底即可，不需要判空、也不需要接住异常。
 */
data class FormResult(
    /** 是否通过本包全部校验；false 时下列工艺量均为安全零值。 */
    val valid: Boolean,
    /** 错误码，取值见 FormErrorCode；通过时为 F000。 */
    val errorCode: String,
    /** 上口半径，厘米；由口径折半得到。 */
    val topRadius: Double,
    /** 下底半径，厘米；由底径折半得到。 */
    val bottomRadius: Double,
    /** 母线（斜边）长度，厘米；圆台侧面展开的腰长。 */
    val slantLength: Double,
    /** 侧面积，平方厘米；圆台壁所用篾料覆盖的壁面大小。 */
    val lateralArea: Double,
    /** 篾条总长，厘米；按水平走圈估算的全部横篾累加长度。 */
    val stripTotalLength: Double,
    /** 收口曲率：径向收缩率，每升高一厘米半径收进多少；直筒记零。 */
    val rimCurvature: Double,
    /** 缠绕圈数：器高除以篾距得到的横篾圈数。 */
    val wrapCount: Double,
    /** 容积估算，立方厘米；圆台容积公式，兜底态记零。 */
    val volume: Double = 0.0,
    /** 收分比：口径除以底径；底径不可信时记零。 */
    val taperRatio: Double = 0.0,
    /** 圈足稳定性注记：底径相对口径过小时提示易倾侧。 */
    val stabilityNote: String = ""
)

/**
 * 错误码字典：所有越界、非有限值一律返回码，不在计算路径上抛异常。
 * 理由：工艺注记可能拿到脏数据，上层要按码分流兜底，抛异常会打断批量统计。
 */
enum class FormErrorCode(val code: String, val reason: String) {
    /** 参数全部落在允许区间。 */
    OK("F000", "形制参数在允许区间内"),

    /** 口径为 NaN 或 ±∞，无法参与几何计算。 */
    NON_FINITE_TOP("F101", "口径不是有限数值"),

    /** 底径为 NaN 或 ±∞。 */
    NON_FINITE_BOTTOM("F102", "底径不是有限数值"),

    /** 高为 NaN 或 ±∞。 */
    NON_FINITE_HEIGHT("F103", "高不是有限数值"),

    /** 篾距为 NaN 或 ±∞；篾距要参与除法，非有限值必须先拦下。 */
    NON_FINITE_SPACING("F104", "篾距不是有限数值"),

    /** 口径小于下限或超过上限。 */
    TOP_OUT_OF_RANGE("F105", "口径超出上下限"),

    /** 底径小于下限或超过上限。 */
    BOTTOM_OUT_OF_RANGE("F106", "底径超出上下限"),

    /** 高小于下限或超过上限。 */
    HEIGHT_OUT_OF_RANGE("F107", "高超出上下限"),

    /** 篾距小于下限或超过上限；篾距为零会触发除零，必须挡在校验阶段。 */
    SPACING_OUT_OF_RANGE("F108", "篾距超出上下限");

    companion object {
        /** 按码反查枚举；查不到时回退 OK，避免字典缺项导致空指针。 */
        fun fromCode(code: String): FormErrorCode =
            entries.firstOrNull { it.code == code } ?: OK
    }
}
