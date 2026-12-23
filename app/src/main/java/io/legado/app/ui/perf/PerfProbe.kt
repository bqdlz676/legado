package io.legado.app.ui.perf

/**
 * 帧耗时采样器（纯 JVM 层，零 Android / Compose 依赖）。
 *
 * 为什么放在 `ui/perf/` 且不引 android 类型：本仓沙箱禁本地编译、无 Android 设备
 * （见 `data_scripts/load-gate.sh` 的 R1/R2），采样器本身必须能被普通 JVM 单测断言；
 * 真机侧只负责把 `onDraw` 前后的纳秒差喂进 [recordFrameMs]，其余统计与导出都在这里。
 *
 * 为什么定长环缓冲：读者可连续翻页数小时，采样器自己绝不能成为内存增长源。
 * 容量 [SAMPLE_RING] = 600 帧（60fps 下 10 秒窗），满则覆盖最旧样本，永不扩容。
 *
 * 为什么关闭时要零开销：采样器会被挂在每帧绘制尾（热路径），
 * 线上默认关闭。关闭时 [recordFrameMs] 只读一个布尔就返回，不写数组、不分配对象。
 *
 * 为什么样本 < [MIN_SAMPLES_FOR_STATS] 不出数：20 帧以下的 P90 / P99 没有统计意义，
 * 宁可返回 null 也不许把两三帧的抖动报成"稳定 60fps"（性能数谎报的根源）。
 */
object PerfProbe {

    /** 采样环容量：600 帧，60fps 下约 10 秒窗。 */
    const val SAMPLE_RING: Int = 600

    /** 低于此样本量不出统计值（P90/P99 无意义）。 */
    const val MIN_SAMPLES_FOR_STATS: Int = 20

    private val ringMs = FloatArray(SAMPLE_RING)
    private var cursor = 0
    private var filled = 0

    /**
     * 采样总开关。默认关闭（线上零开销）；真机复测或 JVM 单测时置 true。
     * `@Volatile`：开关由外部线程拨动，绘制线程读，需可见性。
     */
    @Volatile
    var enabled: Boolean = false

    /**
     * 记录一帧耗时（毫秒）。关闭时零分配、零写入。
     *
     * @param frameMs 单帧耗时；非有限值（NaN / Infinity）或负值一律丢弃，
     *   因为这类读数只能来自时钟回拨或未初始化的计时点，记进去会污染分位数。
     */
    @Synchronized
    fun recordFrameMs(frameMs: Float) {
        if (!enabled) return
        if (!frameMs.isFinite() || frameMs < 0f) return
        ringMs[cursor] = frameMs
        cursor = (cursor + 1) % SAMPLE_RING
        if (filled < SAMPLE_RING) filled++
    }

    /** 已采集样本数（用于断言"关闭态不写入"）。 */
    @Synchronized
    fun sampleCount(): Int = filled

    /** 清空采样（换页 / 换屏 / 复测起点）。不清开关。 */
    @Synchronized
    fun reset() {
        cursor = 0
        filled = 0
        java.util.Arrays.fill(ringMs, 0f)
    }

    /**
     * 导出分位数。样本不足 [MIN_SAMPLES_FOR_STATS] 时返回 null。
     *
     * 为什么按需排序：排序只在导出时做一次（600 个 float），不进每帧热路径。
     */
    @Synchronized
    fun stats(): FrameStats? {
        if (filled < MIN_SAMPLES_FOR_STATS) return null
        val snapshot = FloatArray(filled)
        System.arraycopy(ringMs, 0, snapshot, 0, filled)
        snapshot.sort()
        return FrameStats(
            p50Ms = percentile(snapshot, 0.50f),
            p90Ms = percentile(snapshot, 0.90f),
            p99Ms = percentile(snapshot, 0.99f),
            maxMs = snapshot[snapshot.size - 1],
            samples = filled,
        )
    }

    /**
     * 线性插值分位数。入参必须已排序且非空。
     * 边界：比率 ≤0 取首样本，≥1 取末样本，不抛越界。
     */
    private fun percentile(sorted: FloatArray, ratio: Float): Float {
        if (sorted.isEmpty()) return 0f
        val clamped = ratio.coerceIn(0f, 1f)
        val pos = clamped * (sorted.size - 1)
        val low = pos.toInt()
        val high = (low + 1).coerceAtMost(sorted.size - 1)
        val weight = pos - low
        return sorted[low] * (1f - weight) + sorted[high] * weight
    }

    /** 一档分位数结果。字段全为毫秒。 */
    data class FrameStats(
        val p50Ms: Float,
        val p90Ms: Float,
        val p99Ms: Float,
        val maxMs: Float,
        val samples: Int,
    ) {
        /** 供 logcat / wins 记录的一行文本；不用表格，便于逐行 grep。 */
        fun line(): String =
            "p50=${fmt(p50Ms)} p90=${fmt(p90Ms)} p99=${fmt(p99Ms)} max=${fmt(maxMs)} n=$samples"

        private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.2fms", v)
    }
}
