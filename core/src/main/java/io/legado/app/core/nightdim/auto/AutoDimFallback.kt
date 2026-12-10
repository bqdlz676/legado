package io.legado.app.core.nightdim.auto

/**
 * 有效样本不足时的兜底决策：沿用上次良好亮度并夹紧，而不是给随机值或归零。
 */
object AutoDimFallback {

    /**
     * @param sampleCount 当前有效样本数；≤0 视为无有效样本。
     * @param lastGood 上次被接受的亮度；无历史时调用方传 100。
     * @return 0..100 的兜底亮度。
     */
    fun decide(sampleCount: Int, lastGood: Int): Int {
        // 本对象只负责兜底：新鲜亮度由 Planner 给出；sampleCount<=0 时沿用 lastGood，
        // 有样本时调用方不应进入本对象，这里仍以 lastGood 为安全底线，避免突跳。
        return clamp100(lastGood)
    }

    /** 兜底亮度夹紧到 0..100；历史值越界时按边界取值。 */
    private fun clamp100(v: Int): Int = if (v < 0) 0 else if (v > 100) 100 else v
}
