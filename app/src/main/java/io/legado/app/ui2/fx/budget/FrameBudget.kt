package io.legado.app.ui2.fx.budget

/**
 * 单帧耗时预算：目标帧时长与滑动窗口长度。纯数值，可单测。
 *
 * @property targetMs 目标帧时长（ms），默认 60fps 一帧 16.6ms。
 * @property windowMs 滑动窗口长度（ms），窗口外的旧样本被丢弃。
 */
data class FrameBudget(
    val targetMs: Float = 16.6f,
    val windowMs: Float = 500f,
) {

    /** 帧耗时评级：达标 / 偏紧 / 超支。 */
    enum class Level { OK, Tight, Over }

    /**
     * 按本帧耗时评级：
     *  - ≤ [targetMs]：[Level.OK]；
     *  - 介于目标与 1.5 倍目标之间：[Level.Tight]（只观察，不降级）；
     *  - 超过 1.5 倍目标：[Level.Over]（连续累计后触发降档）。
     * 负耗时收敛到 OK，不抛异常。
     */
    fun verdict(frameMs: Float): Level = when {
        frameMs <= 0f -> Level.OK
        frameMs > targetMs * 1.5f -> Level.Over
        frameMs > targetMs -> Level.Tight
        else -> Level.OK
    }
}
