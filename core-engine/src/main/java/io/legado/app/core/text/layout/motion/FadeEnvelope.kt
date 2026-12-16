package io.legado.app.core.text.layout.motion

/**
 * 浮层强度信封：页码 / 章名 / 进度条这类跟随阅读位置浮现的浮层，按进入淡入、
 * 停留恒高、退出淡出三段给强度 0..1。
 *
 * 为什么拆三段而不是一条衰减线：浮层要「先可见地冒出来 → 稳住可读 → 再退下去」，
 * 停留段恒高保证读者扫到页码时不被中途变淡；三段时长都由上层注入，本件不读系统动画钟。
 *
 * @property enterMillis 淡入段时长；0 表示跳过淡入直接恒高。
 * @property holdMillis 停留段时长；强度恒为 1。
 * @property exitMillis 淡出段时长；0 表示停留结束直接隐去。
 */
data class FadeEnvelope(
    val enterMillis: Long,
    val holdMillis: Long,
    val exitMillis: Long,
) {
    /** 三段总时长；任意段为负按 0 收口，避免负时长把区间叠反。 */
    val totalMillis: Long
        get() = enterMillis.coerceAtLeast(0) + holdMillis.coerceAtLeast(0) + exitMillis.coerceAtLeast(0)

    /**
     * 取某时刻的浮层强度。
     *
     * 总时长为 0 时直接给终态（已隐，强度 0），不做任何除法；时刻越出 [0, total] 钳到
     * 两端终态，不产生负强度或过 1 强度。
     */
    fun intensityAt(timeMillis: Long): Double {
        val enter = enterMillis.coerceAtLeast(0)
        val hold = holdMillis.coerceAtLeast(0)
        val exit = exitMillis.coerceAtLeast(0)
        val total = enter + hold + exit
        if (total <= 0L) return 0.0
        if (timeMillis <= 0L) return 0.0
        if (timeMillis >= total) return 0.0

        val holdEnd = enter + hold
        return when {
            enter > 0L && timeMillis < enter -> timeMillis.toDouble() / enter
            timeMillis < holdEnd -> 1.0
            exit > 0L -> 1.0 - (timeMillis - holdEnd).toDouble() / exit
            else -> 0.0
        }
    }
}
