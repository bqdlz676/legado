package io.legado.app.ui.highlight

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WB128 · 高亮对比度校验 / 逐档降档纯函数状态机：零平台依赖、不持有可变状态、同输入幂等。
 *
 * 为什么存在：把 [HighlightContrastState] 四态之间的编排规则从 ViewModel 抽成可单测纯逻辑：
 * 入口先显式拒绝越界 / 空表 / 同色 / 未知档；合法输入按 sRGB 相对亮度公式算比值；请求档
 * 不达标则按色档表次序逐档下移，首个达标档落 [HighlightContrastState.Downgraded]；走到
 * 末档仍不足落 [HighlightContrastState.Unreachable] 并回报最大可达比值。
 *
 * 确定性口径：档位遍历只按传入表的列表次序，不依赖 hash 遍历序；同一输入两次调用逐字段
 * 一致；入参列表不被修改，输出快照不可变；不读时钟、不抛业务运行时异常。
 */
object HighlightContrastChecker {

    /**
     * 校验入口：前景色 + 请求档键 + 候选色档表 → 校验终态。
     *
     * @param foreground 正文前景色；通道越界落 [ContrastRejectReason.COLOR_OUT_OF_RANGE]。
     * @param requestedTierKey 起始高亮档键；不在 [tiers] 内落 [ContrastRejectReason.TIER_KEY_NOT_FOUND]。
     * @param tiers 候选底色档表，次序即降档次序；空表落 [ContrastRejectReason.EMPTY_TIER_TABLE]。
     * @return [HighlightContrastState.Satisfied] / [HighlightContrastState.Downgraded] /
     * [HighlightContrastState.Unreachable] / [HighlightContrastState.Rejected] 之一。
     */
    fun evaluate(
        foreground: HighlightColor,
        requestedTierKey: String,
        tiers: List<ContrastTier> = HighlightContrastLimits.DEFAULT_TIER_TABLE,
    ): HighlightContrastState {
        // ① 前景通道越界：不就近夹取，显式拒绝并带回四通道实值。
        if (!foreground.inChannelRange()) {
            return HighlightContrastState.Rejected(
                ContrastRejectReason.COLOR_OUT_OF_RANGE,
                "前景色通道越界：alpha=${foreground.alpha} red=${foreground.red} " +
                    "green=${foreground.green} blue=${foreground.blue}，须在 0..255",
            )
        }
        // ② 色档表为空：无候选底色档可校验、可降档，拒入而不是按空结果兜底。
        if (tiers.isEmpty()) {
            return HighlightContrastState.Rejected(
                ContrastRejectReason.EMPTY_TIER_TABLE,
                "色档表为空，无候选底色档可校验或降档",
            )
        }
        // ③ 请求档键不在表内：不就近取相邻档，留痕拒绝。
        val requestedIndex = tiers.indexOfFirst { it.key == requestedTierKey }
        if (requestedIndex < 0) {
            return HighlightContrastState.Rejected(
                ContrastRejectReason.TIER_KEY_NOT_FOUND,
                "请求档键「$requestedTierKey」不在色档表内，不就近取相邻档",
            )
        }
        val requestedTier = tiers[requestedIndex]
        val requestedBackground = HighlightColor.fromArgb(requestedTier.backgroundArgb)

        // ④ 前景与请求档底色完全相同：对比度恒为 1:1，无对比可言，显式拒绝。
        if (foreground.argb == requestedBackground.argb) {
            return HighlightContrastState.Rejected(
                ContrastRejectReason.SAME_COLOR,
                "前景与请求档底色相同（打包 ARGB=${foreground.argb}），对比度恒为 1:1",
            )
        }

        val requestedRatio = contrastRatio(foreground, requestedBackground)
        if (isPassed(requestedRatio)) {
            return HighlightContrastState.Satisfied(
                tierKey = requestedTier.key,
                foreground = foreground,
                background = requestedBackground,
                contrastRatio = requestedRatio,
            )
        }

        // ⑤ 逐档下移：只走请求档之后的表内次序；首个达标档即生效，不回翻前面的档。
        var bestKey = requestedTier.key
        var bestRatio = requestedRatio
        for (index in requestedIndex + 1 until tiers.size) {
            val tier = tiers[index]
            val background = HighlightColor.fromArgb(tier.backgroundArgb)
            val ratio = contrastRatio(foreground, background)
            if (ratio > bestRatio) {
                bestKey = tier.key
                bestRatio = ratio
            }
            if (isPassed(ratio)) {
                return HighlightContrastState.Downgraded(
                    originalTierKey = requestedTier.key,
                    effectiveTierKey = tier.key,
                    downgradeSteps = index - requestedIndex,
                    foreground = foreground,
                    background = background,
                    contrastRatio = ratio,
                )
            }
        }

        // ⑥ 末档仍不足：不可达，回报候选中最大可达比值与最佳档（并列取表内先出现者）。
        val triedKeys = tiers.drop(requestedIndex).map { it.key }
        return HighlightContrastState.Unreachable(
            originalTierKey = requestedTier.key,
            maxReachableRatio = bestRatio,
            bestTierKey = bestKey,
            triedTierKeys = triedKeys,
        )
    }

    /**
     * 事件归约：本状态机无内存态，忽略上一态，按事件输入重算；非法输入落拒绝态。
     *
     * @param state 上一态（本件不读取，仅为对齐状态机归约口径保留形参）。
     * @param event 校验事件。
     */
    fun reduce(
        state: HighlightContrastState,
        event: HighlightContrastEvent,
    ): HighlightContrastState = when (event) {
        is HighlightContrastEvent.Check ->
            evaluate(event.foreground, event.requestedTierKey, event.tiers)
    }

    /** 达标判定：比值 ≥ 下限 − 浮点容差，尾差不误判。 */
    private fun isPassed(ratio: Double): Boolean =
        ratio >= HighlightContrastLimits.CONTRAST_THRESHOLD - HighlightContrastLimits.RATIO_EPSILON

    /** WCAG sRGB 相对亮度：单通道线性化后按 0.2126 / 0.7152 / 0.0722 加权，闭区间 [0,1]。 */
    private fun relativeLuminance(color: HighlightColor): Double {
        val r = linearize(color.red)
        val g = linearize(color.green)
        val b = linearize(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 单通道 sRGB 线性化：≤ 0.03928 除 12.92，否则按 gamma 2.4 幂次（WCAG 2.1 公式内联实现）。 */
    private fun linearize(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** WCAG 对比度比值：较亮者加 0.05 为分子、较暗者加 0.05 为分母；取值 [1, 21]。 */
    private fun contrastRatio(
        foreground: HighlightColor,
        background: HighlightColor,
    ): Double {
        val light = max(relativeLuminance(foreground), relativeLuminance(background))
        val dark = min(relativeLuminance(foreground), relativeLuminance(background))
        return (light + 0.05) / (dark + 0.05)
    }
}
