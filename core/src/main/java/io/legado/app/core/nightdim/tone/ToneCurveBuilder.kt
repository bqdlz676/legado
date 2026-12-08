package io.legado.app.core.nightdim.tone

/**
 * 把滑动进度线性映射到夜景曲线；纯浮点插值，不触碰任何系统亮度/色温 API。
 */
object ToneCurveBuilder {

    /** 最暗档亮度基准 12%：保留阅读可读性，避免压成全黑。 */
    private const val DARKEST_BRIGHTNESS = 12

    /** 最暗档相对基础曲线的暖色温增量：夜读偏暖，减少蓝光刺激。 */
    private const val DARKEST_WARMTH_DELTA = 25

    /** 最暗档相对基础曲线的对比度增量：压暗后适度提对比，维持字边清晰。 */
    private const val DARKEST_CONTRAST_DELTA = 10

    /**
     * @param progress 0..1：0 为最暗档，1 为基础曲线；越界先夹紧再插值。
     * @param base 用户当前基础曲线，作为 progress=1 的插值端点。
     */
    fun build(progress: Float, base: ToneCurve): ToneCurve {
        // 进度先夹到 0..1：拖条拖出边界时按端点取值，不产生负亮度。
        val p = if (progress < 0f) 0f else if (progress > 1f) 1f else progress
        val inv = 1f - p

        val brightness = base.brightness * p + DARKEST_BRIGHTNESS * inv
        val warmth = base.warmth + DARKEST_WARMTH_DELTA * inv
        val contrast = base.contrast + DARKEST_CONTRAST_DELTA * inv

        return ToneCurve(
            brightness.roundToClampedInt(),
            warmth.roundToClampedInt(),
            contrast.roundToClampedInt()
        )
    }

    /** 非负浮点四舍五入到整数，再交 ToneCurve 夹紧；本模块数值均非负，无需处理负舍入。 */
    private fun Float.roundToClampedInt(): Int = ToneCurve.clamp100((this + 0.5f).toInt())
}
