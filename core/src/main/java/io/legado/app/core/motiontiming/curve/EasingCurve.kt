package io.legado.app.core.motiontiming.curve

/**
 * 单段缓动：把已流逝毫秒换算成 0f..1f 进度。
 * 时长以毫秒 Long 传入，不读取系统时钟，可被外层任意回放。
 */
data class EasingCurve(
    val preset: CurvePreset,
    val durationMs: Long,
) {

    /**
     * 求已流逝 elapsedMs 对应的归一化进度。
     * durationMs<=0 视为零时长动画，瞬间到位回 1f，避免除零。
     */
    fun progressAt(elapsedMs: Long): Float {
        // 零/负时长回 1f：非法时长不应让动画空转，直接判定完成
        if (durationMs <= 0L) return 1f
        val ratio = elapsedMs.toFloat() / durationMs.toFloat()
        // 自动夹 0f..1f：超界时长不产生外推进度，端点保持干净
        val clamped = ratio.coerceIn(0f, 1f)
        return CurvePresetResolver.eval(preset, clamped)
    }
}
