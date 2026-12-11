package io.legado.app.core.a2.health2

/**
 * 健康自检标记三态：供上层按档统计消费，本层不据此改判分级结论。
 *
 * 为什么本地各包自带一份枚举：包间约定互不 import，不能跨包共用标记件；
 * 三态口径与同族裁决件一致，命名对齐便于上层统一聚合。
 */
enum class EntryTag {
    /** 取值沿用既有采样，未做钳制或拒收。 */
    ASSUMED,

    /** 取值越界被钳到合法区间（如占比钳在 0..1、负耗时归零）。 */
    CLAMPED,

    /** 样本非法（总量非正、空窗口），结论收口到中性档并留痕。 */
    INVALID,
}

/**
 * 内存采样回执。
 *
 * @param usedKb 已用内存（KB）
 * @param totalKb 可用总内存（KB）；非正视为非法样本
 */
data class MemorySample(
    val usedKb: Long,
    val totalKb: Long,
) {
    /** 占用占比；总量非正返回 0，不除零。 */
    fun ratio(): Double =
        if (totalKb <= 0) 0.0 else usedKb.toDouble() / totalKb
}

/**
 * 运行健康采样判定：内存占比、慢帧计数、卡顿窗口识别。
 *
 * 为什么只做窗口级聚合而不做单帧分位：单帧统计归 perf2；本件回答「最近一段
 * 工况是否不健康」，连续慢帧成窗才判卡顿，避免单个抖动帧误报降级。
 */
object HealthCheck {

    /** 占比钳制到 0..1；负值归零、超 1 截到 1。 */
    fun clampRatio(ratio: Double): Double = when {
        ratio < 0.0 -> 0.0
        ratio > 1.0 -> 1.0
        else -> ratio
    }

    /** 慢帧条数：帧耗时超过 [thresholdMs] 的样本数；空窗口记 0。 */
    fun slowFrameCount(frameMs: List<Double>, thresholdMs: Double): Int =
        frameMs.count { it > thresholdMs }

    /**
     * 卡顿窗口判定：存在连续 [consecutive] 帧以上超阈值即成立。
     * 连续数 ≤0 视为配置非法，返回 false；空窗口不判卡顿。
     */
    fun isStuckWindow(frameMs: List<Double>, thresholdMs: Double, consecutive: Int): Boolean {
        if (consecutive <= 0 || frameMs.isEmpty()) return false
        var run = 0
        for (ms in frameMs) {
            run = if (ms > thresholdMs) run + 1 else 0
            if (run >= consecutive) return true
        }
        return false
    }

    /** 内存样本是否合法：总量必须为正。 */
    fun isValidMemory(sample: MemorySample): Boolean = sample.totalKb > 0

    /** 合法样本的平均占比；无合法样本记 0，不除零。 */
    fun averageRatio(samples: List<MemorySample>): Double {
        val valid = samples.filter { isValidMemory(it) }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.ratio() } / valid.size
    }

    /** 合法样本中的最高占比；无合法样本记 0。 */
    fun maxRatio(samples: List<MemorySample>): Double =
        samples.filter { isValidMemory(it) }.maxOfOrNull { it.ratio() } ?: 0.0

    /** 非法样本条数（总量非正）；供画像区分脏样本与低负载。 */
    fun invalidSampleCount(samples: List<MemorySample>): Int =
        samples.count { !isValidMemory(it) }
}
