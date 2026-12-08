package io.legado.app.core.nightdim.auto

/**
 * 依据最近环境光样本规划目标亮度；纯数值映射，不读系统亮度或光线传感器。
 */
object AutoDimPlanner {

    /** 参考照度：lux 达到该值即给满档亮度，低于该值按比例线性下压。 */
    private const val REF_LUX = 1000f

    /** 每次参与决策的最近样本数；3 个取中位数，抗单条跳变。 */
    private const val WINDOW = 3

    /**
     * @param samples 历史采样；按 atMs 倒序取最近 WINDOW 条。
     * @param nowMs 当前毫秒，由上层传入；晚于 nowMs 的样本视为时钟错乱脏数据丢弃。
     * @return 0..100 目标亮度；无有效样本回 100（默认最亮，避免一进页面就黑屏）。
     */
    fun plan(samples: List<AmbientSample>, nowMs: Long): Int {
        val valid = samples.filter { it.atMs <= nowMs }
        if (valid.isEmpty()) return 100

        val recent = valid.sortedByDescending { it.atMs }.take(WINDOW)
        val luxes = recent.map { it.lux.coerceAtLeast(0f) }.sorted()
        val median = median(luxes)

        val target = median / REF_LUX * 100f
        return clamp100(target.toInt())
    }

    /** 中位数：奇数取中项，偶数取两中项均值；纯数值运算，不引入统计库。 */
    private fun median(values: List<Float>): Float {
        val n = values.size
        return if (n % 2 == 1) values[n / 2]
        else (values[n / 2 - 1] + values[n / 2]) / 2f
    }

    /** 亮度夹紧到 0..100；规划结果越界时按边界取值。 */
    private fun clamp100(v: Int): Int = if (v < 0) 0 else if (v > 100) 100 else v
}
