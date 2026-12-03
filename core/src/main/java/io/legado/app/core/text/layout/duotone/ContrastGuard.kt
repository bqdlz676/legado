package io.legado.app.core.text.layout.duotone

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 底色变更时逐角色复核对比度：自带 WCAG 比值算式，不达标按三档递进修正并打标记。
 *
 * 〔三档口径〕档1 LIGHTNESS：同族内压明度差（向对比方向轻推）；
 * 档2 FAMILY：换同族深 / 浅变体（加大明度推进，仍保留原族色相倾向）；
 * 档3 ENDPOINT：前两档仍不足，强制墨 / 白端点（取与底色对比更大者）。
 * 〔标记口径〕档1、档2 记 ADJUSTED，档3 记 FORCED；达标记 OK。
 * 本件只算颜色与比值，不接触绘制。
 */
class ContrastGuard(
    /** 达标阈值，WCAG AA 正文取 4.5；大字档可传入 3.0。 */
    private val threshold: Double = BODY_RATIO,
) {

    /** 修正档位：未改 / 压明度 / 同族变体 / 端点强制。 */
    enum class CorrectionLevel { NONE, LIGHTNESS, FAMILY, ENDPOINT }

    /** 裁决状态：达标 / 已调整 / 端点强制。 */
    enum class Status { OK, ADJUSTED, FORCED }

    /** 单角色复核结果。 */
    data class ContrastResult(
        val role: TextRole,
        val before: Argb,
        val after: Argb,
        val beforeRatio: Double,
        val afterRatio: Double,
        val status: Status,
        val level: CorrectionLevel,
        val threshold: Double,
    ) {
        /** 是否通过阈值（留余量判定）。 */
        val passed: Boolean get() = afterRatio >= threshold - EPS
    }

    /** 逐角色复核：给定前景与底色，按三档递进修正。 */
    fun recheck(role: TextRole, foreground: Argb, background: Argb): ContrastResult {
        val startRatio = ratio(foreground, background)
        if (startRatio >= threshold - EPS) {
            return ContrastResult(
                role, foreground, foreground, startRatio, startRatio,
                Status.OK, CorrectionLevel.NONE, threshold,
            )
        }

        val darkening = luminance(background) > luminance(foreground)
        val endpoint = if (darkening) Argb.BLACK else Argb.WHITE

        // 档1：同族内压明度差，轻推一档。
        val lightened = mix(foreground, endpoint, LIGHTNESS_STEP)
        val lightRatio = ratio(lightened, background)
        if (lightRatio >= threshold - EPS) {
            return ContrastResult(
                role, foreground, lightened, startRatio, lightRatio,
                Status.ADJUSTED, CorrectionLevel.LIGHTNESS, threshold,
            )
        }

        // 档2：换同族深 / 浅变体，加大明度推进。
        val family = mix(foreground, endpoint, FAMILY_STEP)
        val familyRatio = ratio(family, background)
        if (familyRatio >= threshold - EPS) {
            return ContrastResult(
                role, foreground, family, startRatio, familyRatio,
                Status.ADJUSTED, CorrectionLevel.FAMILY, threshold,
            )
        }

        // 档3：强制墨 / 白，取与底色对比更大的端点。
        val forced = forcedEndpoint(background)
        val forcedRatio = ratio(forced, background)
        return ContrastResult(
            role, foreground, forced, startRatio, forcedRatio,
            Status.FORCED, CorrectionLevel.ENDPOINT, threshold,
        )
    }

    /** 端点强制：黑、白两端取与底色比值更大者。 */
    private fun forcedEndpoint(background: Argb): Argb =
        if (ratio(Argb.BLACK, background) >= ratio(Argb.WHITE, background)) Argb.BLACK else Argb.WHITE

    companion object {
        /** 常规正文阈值：WCAG AA 正文 4.5:1。 */
        const val BODY_RATIO: Double = 4.5

        /** 浮点比较余量，避免尾差误判达标。 */
        const val EPS: Double = 1e-9

        /** 档1 向端点推进量：轻调压明度。 */
        private const val LIGHTNESS_STEP: Double = 0.25

        /** 档2 向端点推进量：同族变体再加大一档。 */
        private const val FAMILY_STEP: Double = 0.55

        /** 单通道 sRGB 线性化：≤0.03928 除 12.92，否则 gamma 2.4。 */
        private fun linearize(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        /** WCAG 相对亮度：线性通道按 0.2126 / 0.7152 / 0.0722 加权。 */
        fun luminance(color: Argb): Double {
            val r = linearize(color.red)
            val g = linearize(color.green)
            val b = linearize(color.blue)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }

        /** 对比度比值：亮者加 0.05 作分子；同色比值恒为 1，黑白极值 21。 */
        fun ratio(fg: Argb, bg: Argb): Double {
            val light = max(luminance(fg), luminance(bg))
            val dark = min(luminance(fg), luminance(bg))
            return (light + 0.05) / (dark + 0.05)
        }

        /** 通道线性插值：[from] 向 [to] 推进 t∈[0,1]，不透明。 */
        private fun mix(from: Argb, to: Argb, t: Double): Argb {
            fun channel(f: Int, u: Int): Int =
                Math.round(f + (u - f) * t).toInt().coerceIn(0, 255)
            return Argb.pack(
                255,
                channel(from.red, to.red),
                channel(from.green, to.green),
                channel(from.blue, to.blue),
            )
        }
    }
}
