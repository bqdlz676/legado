package io.legado.app.core.a2.warp2

/**
 * warp2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么边界处置必须标态：裁剪丢弃、越界钳回、非法域框三类回执下游消费方式不同；
 * 类型化标记防止上层把「被裁掉的点」混进正式落点集合。
 */
enum class Mark2 {
    /** 正常变换 / 正常落点，无推定、钳制、非法情形。 */
    PLAIN,

    /** 兜底推定态：退化矩阵求逆回单位阵时保留的占位标记。 */
    ASSUMED,

    /** 越界钳制态：落点越出边界框，钳回边界内最近点。 */
    CLAMPED,

    /** 非法输入态：空点列、非法域框；回执占位且不进正式落点集合。 */
    INVALID,
}

/** 出界边界策略：回绕取模、钳制回边、裁剪丢弃。 */
enum class Boundary2 {
    /** 周期回绕：超出宽度 / 高度按模折叠回边界内。 */
    WRAP,

    /** 钳制：越界坐标夹回边界边。 */
    CLAMP,

    /** 裁剪：越界点保留原值但标记 inBounds=false，由上层丢弃。 */
    CROP,
}

/** 二维点。 */
data class Pt2(val x: Double, val y: Double)

/**
 * 2D 仿射变换矩阵：x' = m00·x + m01·y + tx；y' = m10·x + m11·y + ty。
 *
 * @param singular 行列式为 0、平面被压成线或点，不可逆；逆变换兜底回单位阵
 */
data class WarpMatrix2(
    val m00: Double,
    val m01: Double,
    val m10: Double,
    val m11: Double,
    val tx: Double,
    val ty: Double,
    val singular: Boolean,
)

/** 轴对齐边界框。 */
data class Rect2(val xmin: Double, val ymin: Double, val xmax: Double, val ymax: Double)

/**
 * 单点变换回执。
 *
 * @param point 变换后落点；CROP 丢弃时保留变换前坐标
 * @param inBounds 是否落在边界框内；CROP 越界为 false
 * @param mark 三态标记
 */
data class WarpPoint2(val point: Pt2, val inBounds: Boolean, val mark: Mark2)

/**
 * 点列变换回执。
 *
 * @param points 各点回执，顺序与入参对齐
 * @param mark 整批汇总态
 */
data class WarpField2(val points: List<WarpPoint2>, val mark: Mark2)
