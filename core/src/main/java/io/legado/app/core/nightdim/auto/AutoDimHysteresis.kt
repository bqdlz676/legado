package io.legado.app.core.nightdim.auto

/**
 * 亮度滞后防抖：目标与当前差值小于阈值时维持当前值，避免相邻档位间来回跳动。
 */
object AutoDimHysteresis {

    /**
     * @param current 当前亮度 0..100。
     * @param target 规划目标亮度 0..100。
     * @param threshold 死区宽度，默认 5：差值在 ±5 以内不切换。
     */
    fun next(current: Int, target: Int, threshold: Int = 5): Int {
        // 两端先夹紧：脏输入不允许把亮度推到 0..100 之外。
        val c = clamp100(current)
        val t = clamp100(target)
        val dead = if (threshold < 0) 0 else threshold

        // 差值落入死区则保持当前；阈值之外才允许切到目标，防止亮度在两档间震荡。
        val diff = if (t - c < 0) c - t else t - c
        return if (diff <= dead) c else t
    }

    private fun clamp100(v: Int): Int = if (v < 0) 0 else if (v > 100) 100 else v
}
