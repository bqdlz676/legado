package io.legado.app.core.render.glow2

/**
 * 卷积结果：展开后的一维亮度 + 能量保比（输出能量 / 输入能量）。
 *
 * @param values 卷积后亮度数组，长度与源数组一致
 * @param energyRatio 能量保比；输入能量为 0 时记 1.0，不除零
 */
data class Spread2Result(
    val values: DoubleArray,
    val energyRatio: Double,
)

/**
 * 核应用器：把一维高斯核滑到亮度数组上。
 *
 * 口径：边缘越界时钳位取最近样本（不做镜像、不补零），让辉光在页边
 * 自然衰减而不是被裁出硬边。兜底理由：空数组 / 全零源直接短路，
 * 不进卷积、不抛异常。
 *
 * @param recorder 可选画像累加器；不传只卷积不计数
 */
class Spread2(private val recorder: GlowStats2Recorder? = null) {

    /**
     * @param source 一维亮度数组；空数组返空结果、保比 1.0
     * @param kernel 归一化高斯核
     */
    fun spread(source: DoubleArray, kernel: Kernel2): Spread2Result {
        if (source.isEmpty()) {
            recorder?.record(capped = kernel.capped, degenerate = kernel.degenerate, energyRatio = 1.0)
            return Spread2Result(DoubleArray(0), 1.0)
        }

        val n = source.size
        val out = DoubleArray(n)
        val offsets = -kernel.radius..kernel.radius
        for (i in 0 until n) {
            var acc = 0.0
            var k = 0
            for (off in offsets) {
                // 边缘钳位：越界下标压到最近端点，避免越界取值。
                val idx = (i + off).coerceIn(0, n - 1)
                acc += source[idx] * kernel.weights[k]
                k++
            }
            out[i] = acc
        }

        val inEnergy = source.sumOf { it * it }
        val outEnergy = out.sumOf { it * it }
        // 全零源无能量可比：记 1.0 视为无损，不把 0/0 算成 NaN。
        val ratio = if (inEnergy <= 0.0) 1.0 else outEnergy / inEnergy
        recorder?.record(kernel.capped, kernel.degenerate, ratio)
        return Spread2Result(out, ratio)
    }
}
