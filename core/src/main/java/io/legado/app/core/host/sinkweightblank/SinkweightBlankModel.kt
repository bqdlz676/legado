package io.legado.app.core.host.sinkweightblank

/**
 * 六种兜底模块的数据契约。
 * 空网身、零网高、负网目、全 NaN、极巨、极微六类异常输入，
 * 一律判定为确定对象并回填安全值，禁止返回 null、禁止抛异常。
 */

/** 兜底输入规格：长、高、网目尺寸，单位毫米，允许出现非法值交由宿主兜底。 */
data class BlankSpec(
    val lengthMm: Double,
    val heightMm: Double,
    val meshMm: Double
)

/** 兜底类别：六类异常加一类正常，分类顺序在宿主判定链中写死。 */
enum class BlankCase(val label: String) {
    /** 空网身：三维皆零，网身不成立。 */
    EMPTY_BODY("空网身"),

    /** 零网高：高为零，长与目径尚可辨识。 */
    ZERO_HEIGHT("零网高"),

    /** 负网目尺寸：目径为负，无法成目。 */
    NEGATIVE_MESH("负网目"),

    /** 参数全 NaN：三维皆非数值，量纲整体失真。 */
    ALL_NAN("全 NaN"),

    /** 极巨：任一维超上限，按超巨网身兜底。 */
    OVERSIZE("极巨"),

    /** 极微：任一维低于下限，按过细用料兜底。 */
    UNDERSIZE("极微"),

    /** 正常输入：未触发任何兜底分支。 */
    NORMAL("正常")
}

/** 兜底结果：类别 + 回填后的安全值 + 注记；字段全为基本量纲，不持有空引用。 */
data class BlankResult(
    val case: BlankCase,
    val recoveredLengthMm: Double,
    val recoveredHeightMm: Double,
    val recoveredMeshMm: Double,
    val note: String
)

/** 兜底口径常量：安全回填值与上下限集中在此。 */
object BlankLimits {
    /** 维度安全回填值：非法长宽先补到最小可制尺寸。 */
    const val DEFAULT_DIM_MM: Double = 0.1

    /** 目径安全回填值：非法目径先补到细目下限。 */
    const val DEFAULT_MESH_MM: Double = 0.1

    /** 维度上限：超出判极巨。 */
    const val MAX_DIM_MM: Double = 1_000_000.0

    /** 目径上限。 */
    const val MAX_MESH_MM: Double = 500.0

    /** 维度下限：低于判极微。 */
    const val MIN_DIM_MM: Double = 0.1

    /** 目径下限。 */
    const val MIN_MESH_MM: Double = 0.1
}
