package io.legado.app.core.a2.perf2

import kotlin.math.ceil

/**
 * 稀疏阈值：样本少于该值时分位不外推。
 * 为什么定 10：少于 10 个点排序后分位跳动极大，P90/P99 基本由单个极值决定，
 * 报出去会误导渲染调参；宁可留 null，也不把噪声包装成统计结论。
 */
private const val SPARSE_THRESHOLD = 10

/**
 * 帧耗时采样：固定滑动窗口内保留最近 N 帧，出 P50/P90/P99。
 *
 * 窗口 ≤0 判 invalid：采样入口照常计帧，但不留样本、不出分位；
 * 配置错误由上层巡检，不能让采样层炸调用方。
 *
 * 为什么用滑动窗口而不是全量累计：长时间运行后老样本会拉低分位，
 * 反映不出当前渲染负载；窗口只留最近一段，分位随工况滚动更新。
 */
class FrameSampler(val window: Int) {

    /** 窗口闸是否失效：≤0 不构成合法采样窗口。 */
    val invalid: Boolean = window <= 0

    private val samples = ArrayDeque<Long>()

    /** 稀疏期累计样本数：样本仍在阈值以下期间进来的每一帧都计入，供上层判断热身穿透程度。 */
    private var sparse = 0L
    private var frames = 0L

    /** 记一帧耗时；窗口满时先踢最老的一帧。非法窗口下只计帧不留样本。 */
    fun sample(frameMs: Long) {
        frames++
        if (invalid) return
        if (samples.size < SPARSE_THRESHOLD) sparse++
        samples.addLast(frameMs)
        while (samples.size > window) samples.removeFirst()
    }

    /** 当前窗口内样本数；invalid 恒 0。 */
    fun sampleCount(): Int = samples.size

    /** 稀疏期累计帧数。 */
    fun sparseCount(): Long = sparse

    /** 当前是否仍处稀疏态：样本不足阈值，分位不可信。 */
    fun isSparse(): Boolean = samples.size < SPARSE_THRESHOLD

    /** 累计记帧总数（含非法窗口期）。 */
    fun totalFrames(): Long = frames

    /** 中位帧耗时；稀疏或非法时返 null，不外推。 */
    fun p50(): Double? = percentile(50)

    /** 九成帧快于该值；稀疏或非法时返 null。 */
    fun p90(): Double? = percentile(90)

    /** 长尾帧耗时；稀疏或非法时返 null。 */
    fun p99(): Double? = percentile(99)

    /** 窗口内平均帧耗时；空窗口返 null，不拿 0 冒充均值。 */
    fun average(): Double? = if (samples.isEmpty()) null else samples.average()

    /**
     * 最近秩分位：rank = ceil(p × n / 100)，取排序后第 rank 个值。
     * 用最近秩而不是线性插值：帧耗时是离散样本，插值会造出样本里不存在的耗时，
     * 与真实测量口径对不上；最近秩落在真实样本上，可回源核对。
     */
    private fun percentile(p: Int): Double? {
        if (invalid || isSparse()) return null
        val sorted = samples.sorted()
        val rank = ceil(p.toDouble() * sorted.size / 100.0).toInt()
        val idx = (rank - 1).coerceIn(0, sorted.size - 1)
        return sorted[idx].toDouble()
    }
}
