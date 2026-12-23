package io.legado.app.core.readingmap.hotblur

/**
 * 横向三抽头扩散核：左 / 中 / 右三个加权系数，落格强度向邻格摊薄。
 *
 * 〔为什么三抽头〕书页阅读热图沿横向铺排，先做一维邻域扩散；二维模糊由上层把本核
 * 纵向再扫一遍，本层不做多维卷积，核参数保持最小可验。
 * 〔归一化〕系数须非负；构建时按系数和归一到 1.0，调用方传原始配比即可；
 * 全零系数非法（归一化除零无意义）。
 *
 * @property weights 归一化后的三系数，次序 左 / 中 / 右；和为 1.0（浮点容差内）
 */
class BlurKernel(
    left: Double,
    center: Double,
    right: Double,
) {
    val weights: List<Double>

    init {
        require(left >= 0.0 && center >= 0.0 && right >= 0.0) { "扩散系数须非负" }
        val sum = left + center + right
        require(sum > 0.0) { "扩散系数不能全为 0" }
        weights = listOf(left / sum, center / sum, right / sum)
    }

    companion object {
        /** 默认核：中抽头占半，左右各占四分之一，边缘平滑不过冲。 */
        val DEFAULT: BlurKernel = BlurKernel(0.25, 0.5, 0.25)
    }
}
