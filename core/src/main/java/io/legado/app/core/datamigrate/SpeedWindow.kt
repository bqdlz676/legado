package io.legado.app.core.datamigrate

/** 滑动窗口内的一条速率采样：deltaBytes 为自上一采样以来新增字节，atMs 为采样时间戳。 */
private data class Sample(val deltaBytes: Long, val atMs: Long)

/**
 * 滑动窗口速率计算器（纯函数式：不读系统时钟、不起线程、不碰 IO）。
 *
 * 口径：速率 = 窗口内累计新增字节 / 窗口经过秒数。时间戳一律由调用方以毫秒入参；
 * 同一时间戳内多条采样经过时间为 0，此时返回 0，不做除零；窗口内无采样返回 0。
 *
 * @param windowMs 滑动窗口时长毫秒，默认 5000；窗口外的旧采样在下次记录时剔除。
 */
class SpeedWindow(private val windowMs: Long = DEFAULT_WINDOW_MS) {

    private val samples = mutableListOf<Sample>()

    /** 记录一段新增字节；delta 为负按 0 兜底（坏数据不崩）。 */
    fun record(deltaBytes: Long, nowMs: Long) {
        prune(nowMs)
        samples.add(Sample(deltaBytes.coerceAtLeast(0L), nowMs))
    }

    /** 当前窗口速率，单位 B/s；无可算样本或经过时间为 0 时返回 0.0。 */
    fun speedBps(nowMs: Long): Double {
        prune(nowMs)
        if (samples.isEmpty()) return 0.0
        val first = samples.first().atMs
        val last = samples.last().atMs
        val elapsedMs = last - first
        if (elapsedMs <= 0L) return 0.0
        val bytes = samples.sumOf { it.deltaBytes }
        return bytes * 1000.0 / elapsedMs
    }

    /** 剔除窗口外的旧采样；nowMs 早于旧采样时不反向删除。 */
    private fun prune(nowMs: Long) {
        val cutoff = nowMs - windowMs
        while (samples.isNotEmpty() && samples.first().atMs < cutoff) {
            samples.removeFirst()
        }
    }

    private companion object {
        const val DEFAULT_WINDOW_MS: Long = 5000L
    }
}
