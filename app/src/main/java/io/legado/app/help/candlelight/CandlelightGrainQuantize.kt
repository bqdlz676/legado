package io.legado.app.help.candlelight

/**
 * 纸面颗粒的分桶量化：把上万个"每点 alpha / 半径都不同"的小圆点，量化成
 * [ALPHA_LEVELS] × [RADIUS_LEVELS] 个桶，让渲染层每个桶用**一次** `drawPoints` 画完。
 *
 * 为什么要有它（性能口径，不是观感偏好）：
 *  - 基线每帧开 `Random` 现撒约 2 万点、逐点 `drawCircle`；
 *  - 本轮已把点数封到 [CandlelightRenderPlan.GRAIN_MAX_POINTS] = 12000 并把点表挪进缓存段，
 *    但"逐点 drawCircle"仍然是 **12000 次 draw 调用 + 12000 次 `Color.copy`** 每帧，
 *    在 120Hz 屏上就是 144 万次/秒的绘制调用，中端机必掉帧（G5 翻页 ≤16ms/帧 的敌人）。
 *  - 量化后是 12 次 draw 调用、12 个预算好的 Color，每帧零分配。
 *
 * 量化误差（可接受性由测试钉住，不靠眼估）：
 *  - alpha 桶中心误差 ≤ `maxAlpha / (2 × ALPHA_LEVELS)`；颗粒单点 alpha 上限 = `NOISE_ALPHA(0.05) × grain ≤ 0.05`，
 *    故最大绝对误差 ≤ `0.05 / 12 ≈ 0.0042` —— 比 8bit 通道的分辨率（1/255 ≈ 0.0039）同量级，肉眼不可分。
 *  - 半径只有两档（细 / 粗），误差 ≤ `(maxRadius - minRadius) / 4`，当前取值域 1.0–1.6px → ≤0.15px，
 *    小于一个物理像素，不改变"纸面砂砾感"的观感定性。
 *
 * 本对象是纯 JVM（不依赖 Compose / Android），因此可以被单元测试直接钉死。
 */
object CandlelightGrainQuantize {

    /** alpha 分档数。6 档 × 2 半径档 = 12 个绘制桶。 */
    const val ALPHA_LEVELS: Int = 6

    /** 半径分档数。 */
    const val RADIUS_LEVELS: Int = 2

    /** 总桶数 = [ALPHA_LEVELS] × [RADIUS_LEVELS]。 */
    val BUCKET_COUNT: Int get() = ALPHA_LEVELS * RADIUS_LEVELS

    /**
     * 归一化到 `[0, 1]` 并夹取；`max <= 0` 或非有限值时返回 0，避免 NaN / Infinity 把索引算飞。
     */
    private fun ratio(value: Float, max: Float): Float {
        if (!max.isFinite() || max <= 0f) return 0f
        if (!value.isFinite()) return 0f
        return (value / max).coerceIn(0f, 1f)
    }

    /**
     * 落在哪一档 alpha（0 = 最淡，[ALPHA_LEVELS] - 1 = 最浓）。
     *
     * 取 `floor(ratio × ALPHA_LEVELS)` 后夹到最后一档：`alpha == maxAlpha` 必须落在最浓档，
     * 不能因为浮点 `1.0 × 6 == 6` 越界。
     */
    fun alphaLevel(alpha: Float, maxAlpha: Float): Int {
        val scaled = (ratio(alpha, maxAlpha) * ALPHA_LEVELS).toInt()
        return scaled.coerceIn(0, ALPHA_LEVELS - 1)
    }

    /** 落在哪一档半径（0 = 细，[RADIUS_LEVELS] - 1 = 粗）。 */
    fun radiusLevel(radius: Float, minRadius: Float, maxRadius: Float): Int {
        if (!maxRadius.isFinite() || maxRadius <= minRadius) return 0
        val scaled = (((radius - minRadius) / (maxRadius - minRadius)).coerceIn(0f, 1f) * RADIUS_LEVELS).toInt()
        return scaled.coerceIn(0, RADIUS_LEVELS - 1)
    }

    /** 桶索引：`alphaLevel * RADIUS_LEVELS + radiusLevel`，保证 `0 until BUCKET_COUNT`。 */
    fun bucketIndex(
        alpha: Float,
        maxAlpha: Float,
        radius: Float,
        minRadius: Float,
        maxRadius: Float,
    ): Int = alphaLevel(alpha, maxAlpha) * RADIUS_LEVELS + radiusLevel(radius, minRadius, maxRadius)

    /** 桶的绘制 alpha：取档中心，避免整桶偏淡或偏浓。 */
    fun bucketAlpha(index: Int, maxAlpha: Float): Float {
        if (!maxAlpha.isFinite() || maxAlpha <= 0f) return 0f
        val level = (index / RADIUS_LEVELS).coerceIn(0, ALPHA_LEVELS - 1)
        return maxAlpha * (level + 0.5f) / ALPHA_LEVELS
    }

    /** 桶的绘制半径：取档中心（与 [bucketAlpha] 同构）。 */
    fun bucketRadius(index: Int, minRadius: Float, maxRadius: Float): Float {
        if (!maxRadius.isFinite() || maxRadius <= minRadius) return minRadius
        val level = (index % RADIUS_LEVELS).coerceIn(0, RADIUS_LEVELS - 1)
        return minRadius + (maxRadius - minRadius) * (level + 0.5f) / RADIUS_LEVELS
    }
}
