package io.legado.app.ui.theme

/**
 * WB277 · 文字前景对比度阈值判定与回退选色状态机模型（纯 Kotlin，零平台依赖，不持有可变状态）。
 *
 * 为什么存在：阅读页与组件层需要一处可单测的中立规则，判定「前景文字色压底色」是否达到字号
 * 挡位对应的 WCAG 下限；首对不达标先把前景按通道补色取反重试，仍不达标落端点墨色 / 纸白
 * 确定序回退。本件只算对比度判定与回退选色，不产出调色板、不派生新 token、不引用平台颜色类。
 *
 * 〔语义边界·禁 null 禁静默降级〕
 *  - 通道值越界（>255 或 <0）落 [ThemeContrastRejectReason.CHANNEL_OUT_OF_RANGE]。
 *  - alpha 传入且非全不透明落 [ThemeContrastRejectReason.ALPHA_NOT_OPAQUE]：本件按不透明口径
 *    计算，半透明叠合归视觉层另单，不在此处就近忽略 alpha 静默兜底。
 *  - 字号挡位未知落 [ThemeContrastRejectReason.TIER_UNKNOWN]，不猜正文 / 大字默认档。
 *  - 阈值非正或非有限落 [ThemeContrastRejectReason.THRESHOLD_INVALID]，不夹取到下限。
 *  - 双色完全相同落 [ThemeContrastRejectReason.IDENTICAL_COLORS]，对比度恒为 1:1 无对比可言。
 *  - 首对与取反复试皆不达标落 [ThemeContrastState.FallbackTerminal]：在墨色压纸白 / 纸白压墨色
 *    两方案间取对比度较大者，并列固定墨色压纸白在先（确定序，不依赖 hash 遍历序）。
 *
 * 〔分域·与既有配色件的边界〕
 *  - [io.legado.app.ui.components.ComponentPalette]：12 色语义 token 原值唯一来源；本件只回查
 *    端点回退色口径，不派生新色值。
 *  - [io.legado.app.ui.card.CardTokens]：卡片基座副本 token，服务卡片组件；本件不消费卡片色值。
 *  - `core/src/main/java/io/legado/app/core/theme/ContrastAudit.kt`：整表审计 + HSL 明度返修建议；
 *    本件只判一对前景 / 底色，给取反或端点回退，不出审计报告。
 *  - `app/src/main/java/io/legado/app/ui/highlight/HighlightContrastChecker.kt`：沿高亮色档表逐档
 *    降档；本件走前景补色取反 + 端点回退，不读色档表。
 */

// ─────────────────────────── 颜色模型 ───────────────────────────

/**
 * RGB 颜色快照：三通道各占 8 位，只承载不透明色；alpha 不入模型，由入口形参显式校验。
 *
 * 通道取值必须落在 [ThemeContrastLimits.CHANNEL_MIN]..[ThemeContrastLimits.CHANNEL_MAX]；
 * 越界颜色在入口被显式拒绝，不就近夹取到最近通道。
 */
data class ThemeContrastRgb(
    /** 红通道，闭区间 0..255。 */
    val red: Int,
    /** 绿通道，闭区间 0..255。 */
    val green: Int,
    /** 蓝通道，闭区间 0..255。 */
    val blue: Int,
) {

    /** 三通道是否都在 0..255；false 即色值越界，入口拒绝。 */
    fun inChannelRange(): Boolean =
        red in ThemeContrastLimits.CHANNEL_MIN..ThemeContrastLimits.CHANNEL_MAX &&
            green in ThemeContrastLimits.CHANNEL_MIN..ThemeContrastLimits.CHANNEL_MAX &&
            blue in ThemeContrastLimits.CHANNEL_MIN..ThemeContrastLimits.CHANNEL_MAX

    companion object {
        /** 通道下界。 */
        const val CHANNEL_MIN: Int = 0

        /** 通道上界（8 位）。 */
        const val CHANNEL_MAX: Int = 255
    }
}

// ─────────────────────────── 字号挡位与配对来源 ───────────────────────────

/**
 * 文字字号挡位：决定达标下限取正文档还是大字档；未知挡位由入口显式拒绝，不猜默认。
 */
enum class ThemeFontSizeTier {

    /** 正文档：普通字号文字，下限 [ThemeContrastLimits.BODY_MIN]。 */
    BODY,

    /** 大字 / 粗体图形档：下限 [ThemeContrastLimits.LARGE_MIN]。 */
    LARGE,
}

/**
 * 达标配对的来源次序：首对原值直出，还是前景取反补色后重试达标。
 */
enum class ThemePairingSource {

    /** 首对原值：传入前景压传入底色即达标。 */
    ORIGINAL,

    /** 取反复试：首对不足，前景三通道按 255−c 补色后压原底色达标。 */
    INVERTED,
}

/**
 * 端点回退方案：两方案对称并列时固定 [INK_ON_PAPER] 在先，确定序可复现。
 */
enum class ThemeTerminalScheme {

    /** 墨色前景压纸白底；阅读页正文口径。 */
    INK_ON_PAPER,

    /** 纸白前景压墨色底；夜间 / 反相口径。 */
    PAPER_ON_INK,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 对比度判定集中阈值与端点回退色：正文 / 大字下限、浮点容差、通道边界与端点色只在此处出现一次，
 * 改口径只改本对象。
 */
object ThemeContrastLimits {

    /** 通道下界（8 位）。 */
    const val CHANNEL_MIN: Int = 0

    /** 通道上界（8 位）。 */
    const val CHANNEL_MAX: Int = 255

    /** 全不透明 alpha：入口 alpha 等于此值才放行；其余一律显式拒绝。 */
    const val OPAQUE_ALPHA: Int = 255

    /**
     * 正文档对比度下限：4.5:1。
     *
     * W21 锚规格：WCAG 2.1 SC 1.4.3 Contrast (Minimum) 正文文本 ≥4.5:1（规范固定值）；
     * 仓内同口径锚点 `core/src/main/java/io/legado/app/core/theme/ContrastAudit.kt:141`
     * `LIGHT_BODY_MIN`、`app/src/main/java/io/legado/app/ui/video/SubtitleStyleState.kt:43`
     * `MIN_CONTRAST_NONE`。
     */
    const val BODY_MIN: Double = 4.5

    /**
     * 大字 / 图形档对比度下限：3.0:1。
     *
     * W21 锚规格：WCAG 2.1 SC 1.4.3 大字文本（≥18pt 或 ≥14pt 粗体）≥3.0:1（规范固定值）；
     * 仓内同口径锚点 `core/src/main/java/io/legado/app/core/theme/ContrastAudit.kt:143`
     * `LIGHT_LARGE_MIN`、`app/src/main/java/io/legado/app/ui/video/SubtitleStyleState.kt:49`
     * `MIN_CONTRAST_SEMI`。
     */
    const val LARGE_MIN: Double = 3.0

    /**
     * 达标判定浮点容差：比值落在阈值尾差区间内不被 4.5000000001 类误差误判；比较口径
     * `ratio >= threshold - EPS`，与 `core/src/main/java/io/legado/app/core/theme/ContrastAudit.kt:151`
     * `EPS` 一致。
     */
    const val RATIO_EPSILON: Double = 1e-9

    /**
     * 端点回退墨色：#1A1410，回查冻结 token `ComponentPalette.TEXT_PRIMARY`
     * （`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:30`）；本件不自造墨色值。
     */
    val TERMINAL_INK: ThemeContrastRgb = ThemeContrastRgb(0x1A, 0x14, 0x10)

    /**
     * 端点回退纸白：#F7F1E6，回查冻结 token `ComponentPalette.BG_PAGE`
     * （`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:21`）；本件不自造纸白色值。
     */
    val TERMINAL_PAPER: ThemeContrastRgb = ThemeContrastRgb(0xF7, 0xF1, 0xE6)
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 入口拒绝原因码：与 [ThemeContrastState.Rejected] 分支一一对应，供上层按码提示，不靠匹配字符串猜状态。
 */
enum class ThemeContrastRejectReason {

    /** 前景 / 底色任一通道落在 0..255 之外；不就近夹取到最近通道。 */
    CHANNEL_OUT_OF_RANGE,

    /** 前景或底色 alpha 非全不透明；本件按不透明口径计算，半透明叠合归视觉层另单。 */
    ALPHA_NOT_OPAQUE,

    /** 字号挡位未知（null）；不猜正文 / 大字默认档。 */
    TIER_UNKNOWN,

    /** 显式阈值非正、NaN 或 ±Infinity；不夹取到端点下限。 */
    THRESHOLD_INVALID,

    /** 前景与底色三通道完全相同，对比度恒为 1:1。 */
    IDENTICAL_COLORS,
}

// ─────────────────────────── 判定终态 ───────────────────────────

/**
 * 对比度判定状态机终态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 生命周期：入口校验 → [Accepted]（首对或取反复试达标）/ [FallbackTerminal]（两试皆不足，
 * 端点墨色 / 纸白确定序回退）/ [Rejected]（边界输入留痕）。
 */
sealed interface ThemeContrastState {

    /**
     * 已达标：配对前景压底色对比 ≥ 挡位下限；[source] 标明是首对原值还是取反复试生效。
     *
     * @property foreground 生效前景色快照。
     * @property background 生效底色快照。
     * @property ratio 实算 WCAG 对比度比值，闭区间 [1, 21]。
     * @property threshold 本对适用的达标下限。
     * @property tier 字号挡位。
     * @property source 达标配对来源：原值 / 取反复试。
     */
    data class Accepted(
        val foreground: ThemeContrastRgb,
        val background: ThemeContrastRgb,
        val ratio: Double,
        val threshold: Double,
        val tier: ThemeFontSizeTier,
        val source: ThemePairingSource,
    ) : ThemeContrastState

    /**
     * 端点回退：首对与取反复试皆低于下限；在墨色压纸白 / 纸白压墨色两方案间取对比度较大者，
     * 并列固定 [ThemeTerminalScheme.INK_ON_PAPER] 在先；原对与取反复试比值都留痕，不静默换色。
     *
     * @property foreground 回退方案前景色快照。
     * @property background 回退方案底色快照。
     * @property ratio 回退方案实算对比度比值。
     * @property scheme 生效的端点回退方案。
     * @property originalRatio 首对原值实算比值。
     * @property invertedRatio 前景取反复试实算比值。
     */
    data class FallbackTerminal(
        val foreground: ThemeContrastRgb,
        val background: ThemeContrastRgb,
        val ratio: Double,
        val scheme: ThemeTerminalScheme,
        val originalRatio: Double,
        val invertedRatio: Double,
    ) : ThemeContrastState

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带人读取值，不回退默认色 / 默认档。
     */
    data class Rejected(
        val reason: ThemeContrastRejectReason,
        val message: String,
    ) : ThemeContrastState
}

// ─────────────────────────── 事件 ───────────────────────────

/**
 * 判定事件；本状态机无内存态，事件只携带本次判定输入，不携带上一态快照。
 */
sealed interface ThemeContrastEvent {

    /**
     * 发起一次文字前景对比度判定。
     *
     * @property foreground 前景文字色；通道越界 / alpha 非不透明由解析器显式拒绝。
     * @property background 底色；同上。
     * @property tier 字号挡位；null 落 [ThemeContrastRejectReason.TIER_UNKNOWN]。
     * @property foregroundAlpha 前景 alpha；非 [ThemeContrastLimits.OPAQUE_ALPHA] 落拒绝态。
     * @property backgroundAlpha 底色 alpha；非 [ThemeContrastLimits.OPAQUE_ALPHA] 落拒绝态。
     * @property explicitThreshold 显式阈值覆盖；null 按挡位取默认下限；非正 / 非有限落拒绝态。
     */
    data class Check(
        val foreground: ThemeContrastRgb,
        val background: ThemeContrastRgb,
        val tier: ThemeFontSizeTier?,
        val foregroundAlpha: Int = ThemeContrastLimits.OPAQUE_ALPHA,
        val backgroundAlpha: Int = ThemeContrastLimits.OPAQUE_ALPHA,
        val explicitThreshold: Double? = null,
    ) : ThemeContrastEvent
}
