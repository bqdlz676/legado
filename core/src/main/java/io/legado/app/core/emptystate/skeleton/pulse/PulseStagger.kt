package io.legado.app.core.emptystate.skeleton.pulse

/**
 * 逐块错峰延迟：按块序线性递增，总延迟有上限；末块延迟压不下上限时压缩步长，使整条错峰
 * 队列落进上限内，而不是让后面的块集体迟到。
 *
 * 为什么按块序而不是随机错开：顺序递增视觉上是一次自上而下的波浪；随机错开显得散乱，且不可
 * 复现。压缩只改步长、不改递增次序，单测可回源。本类不碰系统钟，延迟为相对起始的毫秒数。
 *
 * @param stepMs 相邻两块的基础步长（毫秒）。
 * @param maxDelayMs 末块允许的最大延迟（毫秒）；超过即压缩步长。
 */
data class PulseStagger(
    val stepMs: Int,
    val maxDelayMs: Int,
) {

    /** 非法值归一：步长与上限都不为负；返回修正副本。 */
    fun normalized(): PulseStagger = copy(
        stepMs = stepMs.coerceAtLeast(0),
        maxDelayMs = maxDelayMs.coerceAtLeast(0),
    )

    /**
     * 第 [index] 块的错峰延迟（毫秒）。
     *
     * @param index 块序，0 起始；越界夹到 [0, count-1]。
     * @param count 块总数；≤1 时所有块延迟 0（没有可错开的邻居）。
     */
    fun delayOf(index: Int, count: Int): Int {
        val n = count.coerceAtLeast(0)
        if (n <= 1) return 0
        val i = index.coerceIn(0, n - 1)
        val s = normalized()

        // 基础步长线性排到末块会超上限，则整体压缩：末块恰好压在上限处。
        val compressedStep = if (s.maxDelayMs > 0 && (n - 1) * s.stepMs > s.maxDelayMs) {
            s.maxDelayMs / (n - 1)
        } else {
            s.stepMs
        }
        return (i * compressedStep).coerceAtMost(s.maxDelayMs)
    }

    /** 整块序列的延迟表，按块序 0..count-1 给出；count ≤0 返回空表。 */
    fun delays(count: Int): List<Int> {
        val n = count.coerceAtLeast(0)
        return List(n) { delayOf(it, n) }
    }

    companion object {
        /** 默认步长 60ms，波浪逐块推开。 */
        const val DEFAULT_STEP_MS: Int = 60

        /** 默认末块延迟上限 300ms，避免错峰拖成长队。 */
        const val DEFAULT_MAX_DELAY_MS: Int = 300
    }
}
