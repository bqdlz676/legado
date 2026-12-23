package io.legado.app.core.covercolor.apply

import io.legado.app.core.covercolor.pick.AccentPicker
import io.legado.app.core.covercolor.pick.ColorMood
import io.legado.app.core.covercolor.pick.ColorMoodResolver
import io.legado.app.core.covercolor.pick.DominantPicker
import io.legado.app.core.covercolor.sample.AlphaGuard
import io.legado.app.core.covercolor.sample.HistogramBuilder
import io.legado.app.core.covercolor.sample.PixelSampler

/**
 * 配色构建器：串联采样 → 直方图 → 主色 / 点缀 / 情绪，输出封面 tint。
 * 适用条件：纯 JVM；nowMs 为外部传入的时间锚，本版不落时间戳，避免触碰系统时钟。
 */
object TintBuilder {

    private const val TARGET_SAMPLES = 256 // 目标采样点数：点数过小丢主色，过大浪费遍历。
    private const val ACCENT_MIN_COUNT = 2 // 点缀色最低频次：只出现一次的偶发色不作强调色。
    private const val DEFAULT_GRAY = 0xFF808080.toInt()

    /** 空像素回默认灰调：主色/点缀均为中灰，情绪中性，可见占比 0f。 */
    fun build(pixels: IntArray, nowMs: Long): CoverTint {
        if (pixels.isEmpty()) {
            return CoverTint(DEFAULT_GRAY, DEFAULT_GRAY, ColorMood.NEUTRAL, 0f)
        }
        val ratio = AlphaGuard.opaqueRatio(pixels)
        val stride = PixelSampler.stride(pixels.size, TARGET_SAMPLES)
        val histogram = HistogramBuilder.build(pixels, stride)
        val rawSeed = DominantPicker.dominant(histogram)
        val rawAccent = AccentPicker.accent(histogram, ACCENT_MIN_COUNT)
        // 落地前先夹紧亮度，避免过黑/过白主色直接作用到 UI。
        val seed = TintGuard.brightnessClamp(rawSeed)
        val accent = TintGuard.brightnessClamp(rawAccent)
        val mood = ColorMoodResolver.of(seed)
        return CoverTint(seed, accent, mood, ratio)
    }
}
