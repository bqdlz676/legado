package io.legado.app.core.skindeepen.audit

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 对比度守卫内核：正文 / 次文 / 强调三级最小对比度校验，不达标记原因并给明度建议。
 *
 * 〔公式依据〕WCAG 2.1：单通道 c ≤ 0.03928 时 c/12.92，否则 ((c+0.055)/1.055)^2.4；
 * 相对亮度 L = 0.2126·R + 0.7152·G + 0.0722·B；对比度 = (L_light+0.05)/(L_dark+0.05)，
 * 区间 [1,21]。alpha 不参与亮度计算，只按 RGB 合成；本件自实现线性化，不引色彩库与平台 Color。
 *
 * 〔守卫口径〕只读回报：原前景色不被改写，不达条目带原因与明度建议交上层返修；
 * 阈值比较含等号——恰等于下限算达标。亮底压暗、暗底提亮，偏移量级按缺口占比估算，钳 [-1,1]。
 *
 * 〔边界〕条目为空落 [AuditOutcome.Insufficient]，不按空报告兜底；非有限阈值由枚举常量保证。
 * 纯函数、不可变：同输入两次审计逐字段一致；不联网、不读时钟、不持可变状态。
 */
object ContrastGuard {

    /** 对比度比理论上限（黑白 21:1）；越界读数按此收口。 */
    const val MAX_CONTRAST_RATIO: Double = 21.0

    /** 比较容差：测试与边界判定共用，避免浮点尾差把达标条目误判不达。 */
    const val EPS: Double = 1e-9

    /** 底色明暗分界亮度：≥ 视为亮底取压暗建议；< 视为暗底取提亮建议。 */
    private const val DARK_TEXT_LUMINANCE_BOUNDARY: Double = 0.179

    /** 四字节掩码：清掉入参高位脏位，保证 Long 只承载 0xAARRGGBB。 */
    private const val ARGB_MASK: Long = 0xFFFFFFFFL

    /**
     * 审计入口：背景色 + 条目序列 → sealed 结论。
     *
     * @param background 背景 0xAARRGGBB
     * @param entries 待校验前景条目；空序列落 Insufficient
     */
    fun audit(background: Long, entries: List<AuditEntry>): AuditOutcome {
        if (entries.isEmpty()) {
            // 空条目：无法成链校验，显式数据不足态，不返回空报告让展示层猜。
            return AuditOutcome.Insufficient(reason = "条目为空，无可校验角色")
        }
        val bg = background and ARGB_MASK
        val verdicts = entries.map { checkOne(bg, it) }
        val fails = verdicts.filter { !it.passed }
        return when {
            fails.isEmpty() -> AuditOutcome.Passed(entries = verdicts)
            else -> {
                // worst 取缺口（下限 − 实测）最大的一条；并列时按入参次序稳定取首条。
                val worst = fails.maxBy { it.threshold - it.contrast }
                AuditOutcome.Reviewed(entries = verdicts, worst = worst)
            }
        }
    }

    /** 审计留痕计数；供统计画像与测试回源对照。 */
    fun trace(outcome: AuditOutcome): Trace = when (outcome) {
        is AuditOutcome.Passed -> Trace(entryCount = outcome.entries.size,
            passCount = outcome.entries.size, failCount = 0)
        is AuditOutcome.Reviewed -> Trace(
            entryCount = outcome.entries.size,
            passCount = outcome.entries.count { it.passed },
            failCount = outcome.entries.count { !it.passed },
        )
        is AuditOutcome.Insufficient -> Trace(0, 0, 0)
    }

    /** 单条校验：算对比、比下限、不达挂原因与建议；原色原样回传。 */
    private fun checkOne(background: Long, entry: AuditEntry): ContrastVerdict {
        val foreground = entry.foreground and ARGB_MASK
        val contrast = contrastRatio(foreground, background)
        val threshold = entry.role.minContrast
        val passed = contrast >= threshold - EPS

        val suggestion = if (passed) null else suggest(background, entry.role, threshold, contrast)
        val reason = if (passed) "" else
            "对比度 %.2f 低于${roleLabel(entry.role)}下限 %.2f".format(contrast, threshold)

        return ContrastVerdict(
            role = entry.role,
            foreground = foreground,
            background = background,
            contrast = contrast,
            threshold = threshold,
            passed = passed,
            reason = reason,
            suggestion = suggestion,
        )
    }

    /** 明度建议：方向随底色明暗，量级按缺口占下限比例估算，钳 [-1,1]。 */
    private fun suggest(
        background: Long,
        role: AuditRole,
        threshold: Double,
        contrast: Double,
    ): ContrastSuggestion {
        val bgLuminance = relativeLuminance(background)
        val darkGround = bgLuminance < DARK_TEXT_LUMINANCE_BOUNDARY
        val direction = if (darkGround) LightnessDirection.LIGHTEN else LightnessDirection.DARKEN
        val gap = max(0.0, threshold - contrast)
        val magnitude = min(1.0, gap / threshold)
        val delta = if (direction == LightnessDirection.LIGHTEN) magnitude else -magnitude
        val note = if (darkGround) "暗底请提亮前景明度，色相与饱和度保持不变"
        else "亮底请压暗前景明度，色相与饱和度保持不变"
        return ContrastSuggestion(role = role, direction = direction, lightnessDelta = delta, note = note)
    }

    /** 相对亮度（0..1）；alpha 忽略，只用 RGB 通道。 */
    private fun relativeLuminance(argb: Long): Double {
        val r = channelLinear((argb ushr 16 and 0xFFL).toInt())
        val g = channelLinear((argb ushr 8 and 0xFFL).toInt())
        val b = channelLinear((argb and 0xFFL).toInt())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 前景 / 背景对比度比 [1,21]；自动取两端明度排序，调用顺序不影响结果。 */
    private fun contrastRatio(foreground: Long, background: Long): Double {
        val lf = relativeLuminance(foreground)
        val lb = relativeLuminance(background)
        val light = max(lf, lb)
        val dark = min(lf, lb)
        return min(MAX_CONTRAST_RATIO, (light + 0.05) / (dark + 0.05))
    }

    /** 通道线性化：sRGB 转线性光，阈值口径见件头公式说明。 */
    private fun channelLinear(channel: Int): Double {
        val s = channel / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** 角色中文标签：原因文案回源可读，不引入资源文件。 */
    private fun roleLabel(role: AuditRole): String = when (role) {
        AuditRole.BODY -> "正文"
        AuditRole.SECONDARY -> "次文"
        AuditRole.ACCENT -> "强调"
    }
}
