package io.legado.app.core.pageflip.curve

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 正弦缓入缓出：y = ½ − ½·cos(πt)，两端导数均为 0。
 *
 * 〔为什么选它〕中段柔、两端平，贴合绢面翻页的起收；端点斜率解析可得，便于校验。
 */
private object SineInOut : FlipEase {
    override fun map(t: Double): Double = 0.5 - 0.5 * cos(PI * t)
    override fun slopeAt(t: Double): Double = 0.5 * PI * sin(PI * t)
}

/**
 * 三次缓入缓出：前半 y=4t³，后半 y=1−(−2t+2)³/2。
 *
 * 〔为什么选它〕比正弦沉，落幅带一点重量感；分段式在 t=0.5 处左右导数相接，无折点跳变。
 */
private object CubicInOut : FlipEase {
    override fun map(t: Double): Double = if (t < 0.5) {
        4.0 * t * t * t
    } else {
        val u = -2.0 * t + 2.0
        1.0 - u * u * u / 2.0
    }

    override fun slopeAt(t: Double): Double = if (t < 0.5) {
        12.0 * t * t
    } else {
        val u = -2.0 * t + 2.0
        3.0 * u * u
    }
}

/**
 * 四次缓入缓出：前半 y=8t⁴，后半 y=1−(−2t+2)⁴/2。
 *
 * 〔为什么选它〕两端压得更平，适合大页幅慢速翻页；幂次更高，中段提速更陡。
 */
private object QuartInOut : FlipEase {
    override fun map(t: Double): Double = if (t < 0.5) {
        8.0 * t * t * t * t
    } else {
        val u = -2.0 * t + 2.0
        1.0 - u * u * u * u / 2.0
    }

    override fun slopeAt(t: Double): Double = if (t < 0.5) {
        32.0 * t * t * t
    } else {
        val u = -2.0 * t + 2.0
        4.0 * u * u * u
    }
}

/**
 * 翻页曲线预设档：三档均满足起止速度为 0、端点映射 0/1。
 *
 * @property label 档名（东方质感命名，仅供上层展示 / 回查）
 * @property ease 对应缓动实例
 */
enum class FlipCurvePreset(
    val label: String,
    val ease: FlipEase,
) {
    /** 绢波：正弦，柔起柔收。 */
    SILK_WAVE("绢波", SineInOut),

    /** 墨沉：三次，带重量感的落幅。 */
    INK_SINK("墨沉", CubicInOut),

    /** 玉坠：四次，两端压平的慢翻。 */
    JADE_DROP("玉坠", QuartInOut);

    companion object {
        /**
         * 按档名取回预设；未知名回落 [SILK_WAVE]。
         * 〔为什么回落〕上层配置可能给旧档名或脏串，不抛异常、不返回 null，兜回最柔的一档。
         */
        fun byLabel(label: String): FlipCurvePreset =
            values().firstOrNull { it.label == label } ?: SILK_WAVE
    }
}
