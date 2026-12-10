package io.legado.app.core.a2.frost2

import kotlin.math.abs

/**
 * 一维模糊核结果。
 *
 * @param weights 归一化后的核权重，长度 = 2×有效半径 + 1；invalid 时为空
 * @param radius 实际生效半径；被钳制后记上限值
 * @param identity 半径 0 返恒等核（权重 1 居中）
 * @param capped 原半径超过上限被钳到 [MAX_RADIUS]
 * @param invalid 半径 <0 判非法，不产出核
 */
data class BlurKernel(
    val weights: List<Double>,
    val radius: Int,
    val identity: Boolean,
    val capped: Boolean,
    val invalid: Boolean,
)

/**
 * 磨砂毛玻璃一维模糊核：盒式核与三角核按各半混合后归一化。
 *
 * 为什么混两种核：纯盒式核边缘方硬，糊出来有块状边界；纯三角核中心
 * 过度集中、两侧压得太扁。各半混合后中段平缓、两端收得住，贴在毛玻璃
 * 底色上不会出现明显的圈状纹。
 */
object Blur {

    /** 半径硬上限：再大的核宽既吃遍历成本又视觉上无差别，钳到这里。 */
    const val MAX_RADIUS = 64

    /**
     * 按半径生成核权重。
     *
     * @param radius 模糊半径；0 恒等，>64 钳制，<0 非法
     */
    fun kernel(radius: Int): BlurKernel {
        if (radius < 0) {
            return BlurKernel(emptyList(), radius, identity = false, capped = false, invalid = true)
        }
        if (radius == 0) {
            return BlurKernel(listOf(1.0), 0, identity = true, capped = false, invalid = false)
        }

        val capped = radius > MAX_RADIUS
        val effective = if (capped) MAX_RADIUS else radius
        val boxWeight = 1.0 / (2 * effective + 1)

        val raw = ArrayList<Double>(2 * effective + 1)
        var sum = 0.0
        for (offset in -effective..effective) {
            // 三角核：中心权重最高，向两端线性衰减到 0
            val triangle = 1.0 - abs(offset).toDouble() / (effective + 1)
            val w = 0.5 * boxWeight + 0.5 * triangle
            raw.add(w)
            sum += w
        }
        // 归一化保证核权重合计为 1，叠加后亮度不被核宽放大或压暗
        val weights = raw.map { it / sum }
        return BlurKernel(weights, effective, identity = false, capped = capped, invalid = false)
    }
}
