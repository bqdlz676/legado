package io.legado.app.core.emptystate.skeleton.pulse

/** 脉冲缓动档：线性 / 缓出 / 缓入缓出，三档覆盖骨架呼吸的常见节奏。 */
enum class PulseEase {

    /** 线性：相位与不透明度成正比，节奏均匀。 */
    Linear,

    /** 缓出：起势快、收尾慢，淡出感轻。 */
    EaseOut,

    /** 缓入缓出：两端慢中间快，呼吸感最稳。 */
    EaseInOut,
}

/**
 * 骨架脉冲规格：周期毫秒、最小 / 最大不透明度、缓动档。
 *
 * 为什么规格与求值分开：规格是纯数据（整数周期、带 delta 的浮点不透明度），求值在
 * [PulseTimeline]；上层改节奏只调本数据类，不碰相位算法。非法值经 [normalized] 夹到安全侧，
 * 不抛异常；本类不引系统钟，时刻由调用方以 `nowMs: Long` 注入。
 *
 * @param periodMs 一个脉冲周期（毫秒），必须 ≥1。
 * @param minAlpha 相位谷底不透明度，取值 [0,1]。
 * @param maxAlpha 相位峰顶不透明度，取值 [0,1]；低于 [minAlpha] 时二者互换。
 * @param ease 缓动档，取 [PulseEase] 三档之一。
 */
data class PulseSpec(
    val periodMs: Int,
    val minAlpha: Float,
    val maxAlpha: Float,
    val ease: PulseEase,
) {

    /** 非法值归一：周期不为 0、不透明度夹进 [0,1]、谷底不高于峰顶；返回修正副本。 */
    fun normalized(): PulseSpec {
        val period = periodMs.coerceAtLeast(1)
        val lo = minAlpha.coerceIn(0f, 1f)
        val hi = maxAlpha.coerceIn(0f, 1f)
        val (low, high) = if (lo <= hi) lo to hi else hi to lo
        return copy(periodMs = period, minAlpha = low, maxAlpha = high)
    }

    companion object {
        /** 默认周期 900ms，呼吸不快不慢。 */
        const val DEFAULT_PERIOD_MS: Int = 900

        /** 默认谷底不透明度。 */
        const val DEFAULT_MIN_ALPHA: Float = 0.25f

        /** 默认峰顶不透明度。 */
        const val DEFAULT_MAX_ALPHA: Float = 0.65f

        /** 出厂默认规格，上层未定制时取用。 */
        val DEFAULT: PulseSpec = PulseSpec(
            periodMs = DEFAULT_PERIOD_MS,
            minAlpha = DEFAULT_MIN_ALPHA,
            maxAlpha = DEFAULT_MAX_ALPHA,
            ease = PulseEase.EaseInOut,
        )
    }
}
