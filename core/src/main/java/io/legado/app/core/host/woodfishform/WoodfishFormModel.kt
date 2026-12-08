package io.legado.app.core.host.woodfishform

/**
 * 木鱼雕制工艺注记——鱼身形制（woodfishform）数据模型。
 *
 * 本包只做木鱼雕制工艺的形制注记，与古琴、乐悬、竹笛、陶哨四套工艺包互不引用。
 * 模型层只承载原始入参、校验结论与归一化后的安全数值，不做任何平台 IO 与渲染。
 */

/** 形制校验错误码约定：成功用 0，负数区分失败原因，便于上层按码分流而不必捕获异常。 */
object WoodfishFormCode {
    /** 入参齐全且落在允许区间，可参与形制计算。 */
    const val OK = 0

    /** 任一尺寸为负：木雕尺寸不可能为负，负号通常来自上游换算错位。 */
    const val ERR_NEGATIVE = -1

    /** 任一尺寸为 NaN：多来自空值被强转浮点，必须在除零前拦掉。 */
    const val ERR_NAN = -2

    /** 尺寸超出上下限：超出的料既无法开料也无法按常规共鸣腔建模。 */
    const val ERR_OUT_OF_RANGE = -3

    /** 内部除零保护触发：分母被压到非正数，返回该码而不是抛出 ArithmeticException。 */
    const val ERR_DIV_GUARD = -4
}

/** 形制允许区间（单位：毫米）。区间取自常规掌心木鱼到案头木鱼的料径范围，超出即判越界。 */
object WoodfishFormBounds {
    /** 鱼长下限：短于此尺寸雕不出可持握的鱼形。 */
    const val LENGTH_MIN = 60.0

    /** 鱼长上限：长于此尺寸已属大鼓状木鱼，不纳入本注记。 */
    const val LENGTH_MAX = 600.0

    /** 鱼腹径下限：腹径太薄无法掏膛。 */
    const val BELLY_MIN = 30.0

    /** 鱼腹径上限：腹径过粗会偏离鱼身比例。 */
    const val BELLY_MAX = 200.0

    /** 膛深下限：膛深不允许为负；零膛深视为未挖膛，validate 放行，几何量由计算层归零，不判越界。 */
    const val DEPTH_MIN = 0.0

    /** 膛深上限：膛深不得超过腹径，否则腔壁被掏穿。 */
    const val DEPTH_MAX = 150.0
}

/**
 * 鱼身形制原始入参与校验结果。
 *
 * @param length 鱼长（毫米）
 * @param bellyDiameter 鱼腹径（毫米）
 * @param cavityDepth 膛深（毫米，沿腹径方向入膛深度）
 * @param statusCode 校验码，取 [WoodfishFormCode] 中的常量
 * @param statusMessage 人类可读的校验说明，成功时为空串
 */
data class WoodfishFormModel(
    val length: Double,
    val bellyDiameter: Double,
    val cavityDepth: Double,
    val statusCode: Int,
    val statusMessage: String
) {
    /** 是否可参与后续体积与壁厚计算；只有成功码才允许进入 Host 计算分支。 */
    val isValid: Boolean
        get() = statusCode == WoodfishFormCode.OK

    /** 取一份全零的空模型：用于空态兜底，保证调用方拿到确定对象而不是 null。 */
    companion object {
        /** 空模型工厂：状态固定为越界错误，数值全部归零，避免任何除零分母。 */
        fun empty(): WoodfishFormModel =
            WoodfishFormModel(
                length = 0.0,
                bellyDiameter = 0.0,
                cavityDepth = 0.0,
                statusCode = WoodfishFormCode.ERR_OUT_OF_RANGE,
                statusMessage = "空鱼身，未提供形制尺寸"
            )
    }
}

/**
 * 形制计算结果：在校验通过后填充内腔体积、壁厚、均匀度与共鸣腔体积。
 *
 * @param model 原始入参与校验结论
 * @param cavityVolume 内腔体积（立方毫米），按椭球腔近似
 * @param sideWallThickness 腹侧单边壁厚（毫米）
 * @param wallUniformity 壁厚均匀度代理值：壁厚占腹径比，落在 0..1
 * @param resonanceRatio 共鸣充盈比：膛深占腹径比，落在 0..1
 * @param resonanceVolume 可参与敲击共鸣的腔体积（立方毫米）
 */
data class WoodfishFormResult(
    val model: WoodfishFormModel,
    val cavityVolume: Double,
    val sideWallThickness: Double,
    val wallUniformity: Double,
    val resonanceRatio: Double,
    val resonanceVolume: Double
)
