package io.legado.app.core.host.woodfishform

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * 鱼身形制计算入口（woodfishform Host）。
 *
 * 设计约束：所有越界与非法入参都以错误码返回确定对象，不抛异常；
 * 每一处除法先判分母，杜绝除零；NaN 在第一步就被拦截，不进入任何几何公式。
 */
class WoodfishFormHost {

    /**
     * 校验三项尺寸并返回带状态码的模型。
     *
     * 判定顺序刻意固定：先查 NaN，再查负值，最后查区间。
     * 为什么是这个顺序：NaN 参与大小比较结果恒为 false，若先查区间会把 NaN 误判成越界，
     * 错误码就对不上；负值必须在区间检查之前识别，便于区分“上游给了负号”与“尺寸超界”。
     */
    fun validate(
        length: Double,
        bellyDiameter: Double,
        cavityDepth: Double
    ): WoodfishFormModel {
        if (length.isNaN() || bellyDiameter.isNaN() || cavityDepth.isNaN()) {
            return WoodfishFormModel(
                length = length,
                bellyDiameter = bellyDiameter,
                cavityDepth = cavityDepth,
                statusCode = WoodfishFormCode.ERR_NAN,
                statusMessage = "形制尺寸含 NaN，无法计算"
            )
        }
        if (length < 0.0 || bellyDiameter < 0.0 || cavityDepth < 0.0) {
            return WoodfishFormModel(
                length = length,
                bellyDiameter = bellyDiameter,
                cavityDepth = cavityDepth,
                statusCode = WoodfishFormCode.ERR_NEGATIVE,
                statusMessage = "形制尺寸不允许为负"
            )
        }
        val lengthOk = length >= WoodfishFormBounds.LENGTH_MIN &&
            length <= WoodfishFormBounds.LENGTH_MAX
        val bellyOk = bellyDiameter >= WoodfishFormBounds.BELLY_MIN &&
            bellyDiameter <= WoodfishFormBounds.BELLY_MAX
        val depthOk = cavityDepth >= WoodfishFormBounds.DEPTH_MIN &&
            cavityDepth <= WoodfishFormBounds.DEPTH_MAX
        if (!lengthOk || !bellyOk || !depthOk) {
            return WoodfishFormModel(
                length = length,
                bellyDiameter = bellyDiameter,
                cavityDepth = cavityDepth,
                statusCode = WoodfishFormCode.ERR_OUT_OF_RANGE,
                statusMessage = "形制尺寸超出允许区间"
            )
        }
        return WoodfishFormModel(
            length = length,
            bellyDiameter = bellyDiameter,
            cavityDepth = cavityDepth,
            statusCode = WoodfishFormCode.OK,
            statusMessage = ""
        )
    }

    /**
     * 计算内腔体积。
     *
     * 为什么按椭球算而不是圆柱：木鱼内腔沿鱼腹弧面收束，两头顶壁空间很小；
     * 正圆柱会把两端也算成直筒，高估腔体积。椭球公式 V = π/6 · D² · h，
     * 其中 D 取腹径、h 取膛深，沿深度方向自然收腰，更贴近掏膛后的实际腔形。
     * 适用条件：腹径与膛深均为正数；任一非正返回 0 并由上层按错误码解释。
     */
    fun cavityVolume(bellyDiameter: Double, cavityDepth: Double): Double {
        if (bellyDiameter <= 0.0 || cavityDepth <= 0.0) {
            return 0.0
        }
        val bellySquared = bellyDiameter * bellyDiameter
        return PI / 6.0 * bellySquared * cavityDepth
    }

    /**
     * 估算腹侧单边壁厚。
     *
     * 横截面近似对称：腹径减去沿腹径方向的膛深，剩余料厚在两侧平分。
     * 为什么不按鱼长推算：壁厚是腹向的料层，鱼长只决定首尾方向，与腹侧厚薄无关。
     * 膛深大于腹径时差值为负，说明掏穿，这里压到 0 并交状态层判越界。
     */
    fun sideWallThickness(bellyDiameter: Double, cavityDepth: Double): Double {
        if (bellyDiameter <= 0.0) {
            return 0.0
        }
        val raw = (bellyDiameter - cavityDepth) / 2.0
        return max(0.0, raw)
    }

    /**
     * 壁厚均匀度代理值：单边壁厚占腹径的比例，裁剪到 0..1。
     *
     * 为什么用比例而不是绝对厚度：不同尺寸的木鱼料厚基准不同，比例才能跨规格比较；
     * 比值越接近 0.5 腹壁越厚，越接近 0 腹壁越薄。分母腹径非正直接返回 0，防除零。
     */
    fun wallUniformity(bellyDiameter: Double, cavityDepth: Double): Double {
        if (bellyDiameter <= 0.0) {
            return 0.0
        }
        val thickness = sideWallThickness(bellyDiameter, cavityDepth)
        val ratio = thickness / bellyDiameter
        return clampUnit(ratio)
    }

    /**
     * 共鸣充盈比：膛深占腹径的比例，裁剪到 0..1。
     *
     * 为什么用膛深/腹径：膛越深腔室越张开，敲击后腔壁反射充分、共鸣饱满；
     * 膛越浅腔室扁小，共鸣发闷。该比值只描述腔室张开程度，不替代材料音色判断。
     */
    fun resonanceRatio(bellyDiameter: Double, cavityDepth: Double): Double {
        if (bellyDiameter <= 0.0) {
            return 0.0
        }
        val ratio = cavityDepth / bellyDiameter
        return clampUnit(ratio)
    }

    /**
     * 鱼长与腹径之比，用于判断鱼身修长还是粗短。
     *
     * 为什么用长径比而不是单看长度：同长度下腹径越大越显粗短，比值才反映外形轮廓。
     * 腹径非正返回 0，防除零；非法形制的比值不参与判语。
     */
    fun lengthBellyRatio(length: Double, bellyDiameter: Double): Double {
        if (bellyDiameter <= 0.0) {
            return 0.0
        }
        return length / bellyDiameter
    }

    /**
     * 膛深是否超过腹径：越界即掏穿风险。
     *
     * 判定式：膛深 ≥ 腹径时腹向料层被吃尽。为什么用 ≥ 而不是 >：
     * 恰等于腹径时单边壁厚已为零，同样属于掏穿临界，必须一并标记。
     */
    fun isDepthThroughBelly(bellyDiameter: Double, cavityDepth: Double): Boolean {
        if (bellyDiameter <= 0.0) {
            return false
        }
        return cavityDepth >= bellyDiameter
    }

    /**
     * 共鸣腔可发声体积：内腔体积乘共鸣充盈比。
     *
     * 为什么要打折：内腔体积里贴着壁的一层参与反射有限，按充盈比折减后，
     * 剩余部分才是真正形成驻波的腔室；打折后仍保留量级，便于横向比较形制优劣。
     */
    fun resonanceVolume(bellyDiameter: Double, cavityDepth: Double): Double {
        val volume = cavityVolume(bellyDiameter, cavityDepth)
        val ratio = resonanceRatio(bellyDiameter, cavityDepth)
        return volume * ratio
    }

    /**
     * 形制总入口：校验通过才计算几何量，非法入参返回全零结果对象，绝不抛异常。
     *
     * 二阶影响提示：调用方应先看 [WoodfishFormModel.isValid]，
     * 非法入参下各几何量归零，避免把零体积当成真实小腔参与排序。
     */
    fun compute(
        length: Double,
        bellyDiameter: Double,
        cavityDepth: Double
    ): WoodfishFormResult {
        val model = validate(length, bellyDiameter, cavityDepth)
        if (!model.isValid) {
            return WoodfishFormResult(
                model = model,
                cavityVolume = 0.0,
                sideWallThickness = 0.0,
                wallUniformity = 0.0,
                resonanceRatio = 0.0,
                resonanceVolume = 0.0
            )
        }
        val volume = cavityVolume(model.bellyDiameter, model.cavityDepth)
        val thickness = sideWallThickness(model.bellyDiameter, model.cavityDepth)
        val uniformity = wallUniformity(model.bellyDiameter, model.cavityDepth)
        val ratio = resonanceRatio(model.bellyDiameter, model.cavityDepth)
        val resonant = volume * ratio
        return WoodfishFormResult(
            model = model,
            cavityVolume = volume,
            sideWallThickness = thickness,
            wallUniformity = uniformity,
            resonanceRatio = ratio,
            resonanceVolume = resonant
        )
    }

    /** 把任意数值裁剪到 0..1 闭区间；越界几何比值统一收口，避免出现负占比。 */
    private fun clampUnit(value: Double): Double {
        if (value.isNaN()) {
            return 0.0
        }
        return min(1.0, max(0.0, value))
    }
}
