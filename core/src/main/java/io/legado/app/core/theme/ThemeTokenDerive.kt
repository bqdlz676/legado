package io.legado.app.core.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import io.legado.app.core.theme.ThemeTokenDeriveContract.TokenMode

/**
 * 主题令牌单源派生与对比度自修正契约（功能侧冻结项，纯 JVM 只出 ARGB 数值与对比度，不做绘制）。
 *
 * 〔分工·冻结〕本件只做「一枚种子色派生整套令牌 + 沿明度轴自修正对比度」：前景 / 次前景 / 描边 /
 * 填充 / 强调五角色按明度阶梯逐枚出表，不足阈值则沿明度轴步进修正，用尽登记降级项。审计口径（分级、
 * 大字 / 图形档、alpha 叠合复核、返修建议）归 W116 `ContrastAuditContract`；八级灰阶与金朱彩阶对偶表
 * 归 W69 `InkPaletteContract`。本件不复核既有表、不产固定彩阶、不叠合 alpha、不读平台状态。
 *
 * 〔公式依据·WCAG 2.1〕相对亮度：单通道 c ≤ 0.03928 时 c/12.92，否则 ((c+0.055)/1.055)^2.4；
 * L = 0.2126·R + 0.7152·G + 0.0722·B；对比度 = (L_light+0.05)/(L_dark+0.05)，区间 [1,21]。
 * 明度阶梯轴取 HSL 明度 L ∈ [0,1]（与同包 W69 / W116 口径一致）；线性化、亮度、对比、HSL↔RGB
 * 均本件自实现，不引色彩库，不调用平台 Color 类型。
 *
 * 〔明暗对偶〕亮色套前景端压向低明度墨色、单向推进至底色高明度端；暗色套反转阶梯，前景端抬向高明度
 * 浅墨、推进至底色低明度端；两模式保留种子色相，不做通道级补色取反。
 *
 * 〔边界口径〕种子通道越界 / 阶梯空或位置越界 / 阈值越界 / 步进上限 ≤0 落 [Degraded]；背景未给 /
 * 模式未知 / 阈值非有限落 [InsufficientData]；不猜默认种子、不就近截断、不抛异常。纯函数，同输入逐项相等。
 */
interface ThemeTokenDeriveContract {

    /** 明暗套别：LIGHT 亮纸本 / DARK 暗夜读；暗色套阶梯相对亮色套反转，core 只认枚举。 */
    enum class TokenMode { LIGHT, DARK }

    /** 五角色：前四级灰阶（前景 → 填充，越次越近底色），末级强调彩阶抬饱和。 */
    enum class TokenRole { FOREGROUND, SECONDARY, STROKE, FILL, ACCENT }

    /** 单枚派生令牌快照（不可变纯数据；不绑定平台 Color 类型）。[saturation] 强调抬升 / 灰阶缩放；[corrected] 是否走过自修正。 */
    data class DerivedToken(
        val role: TokenRole,
        val index: Int,
        val argb: Int,
        val rgb: Triple<Int, Int, Int>,
        val lightness: Double,
        val saturation: Double,
        val contrast: Double,
        val corrected: Boolean,
    )

    /** 一整份派生令牌表；[tokens] 顺序与输入阶梯一致，所有对比相对 [backgroundArgb] 计算。 */
    data class TokenTable(
        val mode: TokenMode,
        val backgroundArgb: Int,
        val seedArgb: Int,
        val tokens: List<DerivedToken>,
    )

    /** 单枚自修正记录：底色不动，只沿明度轴移动；色相 / 饱和度保持派生原值。 */
    data class TokenFix(
        val role: TokenRole,
        val index: Int,
        val fromArgb: Int,
        val toArgb: Int,
        val stepsUsed: Int,
        val beforeContrast: Double,
        val afterContrast: Double,
    )

    /** 降级项：步进用尽仍未达阈值；令牌保留在表内（最远端尝试值），不得伪装成达标。 */
    data class UnfixedToken(
        val role: TokenRole,
        val index: Int,
        val token: DerivedToken,
        val exhaustedSteps: Int,
        val reason: String,
    )

    /**
     * 派生封闭结果四态，禁 null 兜底；每态带可读理由。
     * [Derived] 全表达标（可含修正记录）；[Partial] 表已装配，个别角色步进用尽未达标并登记降级项；
     * [Degraded] 规格外输入（种子 / 阶梯 / 阈值 / 步数非法），令牌表留空壳；[InsufficientData] 缺项 / 非有限。
     */
    sealed interface TokenDeriveOutcome {

        /** 派生成功：全表达阈值；[fixes] 为走过自修正的令牌（一次达标时为空表）。 */
        data class Derived(
            val tokens: TokenTable,
            val fixes: List<TokenFix>,
        ) : TokenDeriveOutcome

        /** 部分降级：表已装配，个别角色用尽未达标，登记在 [unfixed]；[reason] 汇总缺口口径。 */
        data class Partial(
            val tokens: TokenTable,
            val unfixed: List<UnfixedToken>,
            val reason: String,
        ) : TokenDeriveOutcome

        /** 整表降级：规格外输入分支；[tokens] 为空壳，上层不得假装整表可用。 */
        data class Degraded(
            val tokens: TokenTable,
            val reason: String,
        ) : TokenDeriveOutcome

        /** 数据不足：背景未给、模式未知、阈值 NaN / ±Infinity；[reason] 说明缺项，补值后重算。 */
        data class InsufficientData(val reason: String) : TokenDeriveOutcome
    }

    /** 派生规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** WCAG 对比度下限：1.0 等于同色无对比，低于此值规格外。 */
        const val MIN_CONTRAST_RATIO: Double = 1.0

        /** WCAG 对比度上限：理论极值 21:1，超出即越界。 */
        const val MAX_CONTRAST_RATIO: Double = 21.0

        /** 默认对比度下限：WCAG AA 正文口径 4.5:1；调用方可在合法区间内另给。 */
        const val DEFAULT_MIN_CONTRAST: Double = 4.5

        /** 默认自修正步进上限：从当前明度向端点分步扫描，每步重算对比；集中一处防散落。 */
        const val DEFAULT_MAX_STEPS: Int = 12

        /** 浮点比较余量：达标判定与等值核对共用，避免 4.5000000001 类尾差误判。 */
        const val EPS: Double = 1e-9

        /** 灰阶角色饱和缩放：压低一档避免纸面发花；强调角色不走此缩放。 */
        const val GRAY_SATURATION_SCALE: Double = 0.5

        /** 强调彩阶饱和抬升量：较种子饱和再抬一档，封顶 1.0，与灰阶拉开区分度。 */
        const val ACCENT_SATURATION_BOOST: Double = 0.25

        /** 五角色循环表：阶梯序号按此循环映射；阶梯长度可大于 5，角色循环复用。 */
        private val ROLE_CYCLE: List<TokenRole> =
            listOf(TokenRole.FOREGROUND, TokenRole.SECONDARY, TokenRole.STROKE, TokenRole.FILL, TokenRole.ACCENT)

        /**
         * 派生入口：由一枚种子色按明度阶梯出整套令牌，逐枚做对比度自修正。
         *
         * 校验顺序：阈值非有限 → 背景未给 → 模式未知 → 种子通道 → 阈值越界 → 阶梯空 / 位置越界
         * → 步进上限；合法输入先装配阶梯 HSL，再逐枚算对比、不足沿明度轴步进修正。
         *
         * @param seedRgb 种子三通道（0–255）；越界落 [TokenDeriveOutcome.Degraded]
         * @param backgroundRgb 底色三通道；null 落 [TokenDeriveOutcome.InsufficientData]
         * @param mode 明暗套别；null 落 [TokenDeriveOutcome.InsufficientData]，不猜默认
         * @param ladder 归一化明度 t ∈ [0,1]：0 = 前景端，1 = 底色端；空表 / 越界落 Degraded
         * @param minContrast 对比下限，合法区间 [MIN_CONTRAST_RATIO, MAX_CONTRAST_RATIO]
         * @param maxSteps 单枚自修正步进上限；必须 > 0，≤ 0 落 Degraded
         */
        fun derive(
            seedRgb: Triple<Int, Int, Int>,
            backgroundRgb: Triple<Int, Int, Int>?,
            mode: TokenMode?,
            ladder: List<Double>,
            minContrast: Double,
            maxSteps: Int,
        ): TokenDeriveOutcome {
            // ① 非有限值沿对比链污染整表，入口即拒；归数据不足，待上层补有限值。
            if (!minContrast.isFinite()) {
                return TokenDeriveOutcome.InsufficientData(
                    "对比度下限非有限值：$minContrast（NaN / ±Infinity），须上层补有限值后重算",
                )
            }
            // ② 背景未给：对比无参照系，不猜默认底色。
            if (backgroundRgb == null) {
                return TokenDeriveOutcome.InsufficientData(
                    "背景色未给：backgroundRgb = null；对比度须相对底色计算，须上层显式传入三通道",
                )
            }
            // ③ 模式未知不猜亮色 / 暗色，交上层显式传入枚举。
            if (mode == null) {
                return TokenDeriveOutcome.InsufficientData(
                    "明暗套别未知：null；不猜默认套别，须上层显式传入 TokenMode 之一",
                )
            }
            // ④ 种子通道越界：色值不存在于 sRGB 空间，拒入而不夹取到最近通道。
            val (seedR, seedG, seedB) = seedRgb
            if (seedR !in 0..255 || seedG !in 0..255 || seedB !in 0..255) {
                return TokenDeriveOutcome.Degraded(
                    emptyTable(mode, backgroundRgb, seedRgb),
                    "种子色通道越界：R=$seedR G=$seedG B=$seedB（须各在 0..255）；不就近截断到合法通道",
                )
            }
            // ⑤ 阈值越界：低于 1 等于无对比，高于 21 超出 WCAG 理论极值。
            if (minContrast < MIN_CONTRAST_RATIO || minContrast > MAX_CONTRAST_RATIO) {
                return TokenDeriveOutcome.Degraded(
                    emptyTable(mode, backgroundRgb, seedRgb),
                    "对比度下限越界：$minContrast（须在 [$MIN_CONTRAST_RATIO, $MAX_CONTRAST_RATIO]）；不夹取到端点",
                )
            }
            // ⑥ 阶梯为空：无条目可排，拒入而不按单枚兜底。
            if (ladder.isEmpty()) {
                return TokenDeriveOutcome.Degraded(
                    emptyTable(mode, backgroundRgb, seedRgb),
                    "明度阶梯为空：ladder 长度 0；须上层先给出至少一个归一化明度位置",
                )
            }
            // ⑦ 阶梯位置越界：t 须在 [0,1]，越界无法构成单向推进序列，显式拒绝。
            ladder.forEachIndexed { index, t ->
                if (!t.isFinite() || t < 0.0 - EPS || t > 1.0 + EPS) {
                    return TokenDeriveOutcome.Degraded(
                        emptyTable(mode, backgroundRgb, seedRgb),
                        "阶梯位置越界：序号 $index t=$t（须在 [0,1]）；不就近夹取到端点",
                    )
                }
            }
            // ⑧ 步进上限 ≤0：没有可行步长，拒入而不按 1 兜底。
            if (maxSteps <= 0) {
                return TokenDeriveOutcome.Degraded(
                    emptyTable(mode, backgroundRgb, seedRgb),
                    "自修正步进上限为非正值：$maxSteps（须 > 0）；步进 0 无法沿明度轴扫描",
                )
            }

            val seedHsl = rgbToHsl(seedR, seedG, seedB)
            val bgHsl = rgbToHsl(backgroundRgb.first, backgroundRgb.second, backgroundRgb.third)
            val seedArgb = packArgb(seedR, seedG, seedB)
            val bgArgb = packArgb(backgroundRgb.first, backgroundRgb.second, backgroundRgb.third)

            val tokens = ArrayList<DerivedToken>(ladder.size)
            val fixes = ArrayList<TokenFix>()
            val unfixed = ArrayList<UnfixedToken>()

            ladder.forEachIndexed { index, tRaw ->
                val role = ROLE_CYCLE[index % ROLE_CYCLE.size]
                // 亮色前景端取种子深墨明度；暗色前景端取其对偶浅墨明度（1−种子明度），
                // 底色端始终接底色明度；t ∈ [0,1] 从前景端推向底色端，暗色不另做阶梯反转。
                val fgLightness = if (mode == TokenMode.LIGHT) {
                    seedHsl.third
                } else {
                    1.0 - seedHsl.third
                }
                val lightness = fgLightness + (bgHsl.third - fgLightness) * tRaw
                val saturation = if (role == TokenRole.ACCENT) {
                    min(1.0, seedHsl.second + ACCENT_SATURATION_BOOST)
                } else {
                    seedHsl.second * GRAY_SATURATION_SCALE
                }
                val derivedHsl = Triple(seedHsl.first, saturation, lightness.coerceIn(0.0, 1.0))
                val derivedRgb = hslToRgb(derivedHsl)
                val derivedContrast = contrastRatio(derivedRgb, backgroundRgb)

                if (derivedContrast >= minContrast - EPS) {
                    tokens += DerivedToken(
                        role = role, index = index,
                        argb = packArgb(derivedRgb.first, derivedRgb.second, derivedRgb.third),
                        rgb = derivedRgb, lightness = derivedHsl.third,
                        saturation = derivedHsl.second,
                        contrast = derivedContrast, corrected = false,
                    )
                    return@forEachIndexed
                }

                // ⑨ 对比不足：沿远离底色端点步进，每步重算对比；首个达标明度即最小偏移方案。
                when (val solved = stepCorrection(derivedHsl, backgroundRgb, minContrast, maxSteps)) {
                    is CorrectionResult.Solved -> {
                        val token = DerivedToken(
                            role = role, index = index,
                            argb = packArgb(solved.rgb.first, solved.rgb.second, solved.rgb.third),
                            rgb = solved.rgb, lightness = solved.hsl.third,
                            saturation = solved.hsl.second,
                            contrast = solved.contrast, corrected = true,
                        )
                        tokens += token
                        fixes += TokenFix(
                            role = role, index = index,
                            fromArgb = packArgb(derivedRgb.first, derivedRgb.second, derivedRgb.third),
                            toArgb = token.argb, stepsUsed = solved.stepsUsed,
                            beforeContrast = derivedContrast, afterContrast = solved.contrast,
                        )
                    }
                    is CorrectionResult.Exhausted -> {
                        val token = DerivedToken(
                            role = role, index = index,
                            argb = packArgb(solved.rgb.first, solved.rgb.second, solved.rgb.third),
                            rgb = solved.rgb, lightness = solved.hsl.third,
                            saturation = solved.hsl.second,
                            contrast = solved.contrast, corrected = false,
                        )
                        tokens += token
                        unfixed += UnfixedToken(
                            role = role, index = index, token = token,
                            exhaustedSteps = maxSteps, reason = solved.reason,
                        )
                    }
                }
            }

            val table = TokenTable(
                mode = mode, backgroundArgb = bgArgb, seedArgb = seedArgb, tokens = tokens,
            )

            // ⑩ 全表达标落 Derived；有角色用尽未达标落 Partial（降级项逐条登记，不伪装达标）。
            return when {
                unfixed.isEmpty() -> TokenDeriveOutcome.Derived(tokens = table, fixes = fixes)
                else -> TokenDeriveOutcome.Partial(
                    tokens = table, unfixed = unfixed,
                    reason = "步进用尽未达标：${unfixed.joinToString { it.role.name }}；" +
                        "其余令牌保留最佳尝试值，降级项见 unfixed",
                )
            }
        }

        /** 规格外分支空壳表：令牌列表为空，底色 / 种子按可得值打包，非法种子记 0。 */
        private fun emptyTable(
            mode: TokenMode,
            backgroundRgb: Triple<Int, Int, Int>,
            seedRgb: Triple<Int, Int, Int>,
        ): TokenTable {
            val validSeed = seedRgb.first in 0..255 && seedRgb.second in 0..255 && seedRgb.third in 0..255
            val seedArgb = if (validSeed) packArgb(seedRgb.first, seedRgb.second, seedRgb.third) else 0
            return TokenTable(
                mode = mode,
                backgroundArgb = packArgb(backgroundRgb.first, backgroundRgb.second, backgroundRgb.third),
                seedArgb = seedArgb, tokens = emptyList(),
            )
        }

        /** 自修正中间结果：已找到达标明度 / 步进用尽仍不足。私有收口，不暴露外层。 */
        private sealed interface CorrectionResult {

            /** 可修：达标目标 HSL 与对比，记录消耗步数。 */
            data class Solved(
                val hsl: Triple<Double, Double, Double>,
                val rgb: Triple<Int, Int, Int>,
                val contrast: Double,
                val stepsUsed: Int,
            ) : CorrectionResult

            /** 不可修：用尽仍未达标，返回最远端尝试值与缺口说明。 */
            data class Exhausted(
                val hsl: Triple<Double, Double, Double>,
                val rgb: Triple<Int, Int, Int>,
                val contrast: Double,
                val reason: String,
            ) : CorrectionResult
        }

        /** 明度轴步进修正：底色不动，保色相 / 饱和，沿远离底色方向分 [maxSteps] 步扫描；首个达标明度即最小偏移方案。 */
        private fun stepCorrection(
            startHsl: Triple<Double, Double, Double>,
            backgroundRgb: Triple<Int, Int, Int>,
            minContrast: Double,
            maxSteps: Int,
        ): CorrectionResult {
            val startRgb = hslToRgb(startHsl)
            val bgLum = relativeLuminance(backgroundRgb)
            val fgLum = relativeLuminance(startRgb)
            // 底色更亮 → 压暗到 0.0；底色更暗 → 提亮到 1.0；亮度相等按压暗保守处理。
            val darken = bgLum >= fgLum
            val targetEnd = if (darken) 0.0 else 1.0
            var currentHsl = startHsl
            var currentRgb = startRgb
            var currentContrast = contrastRatio(currentRgb, backgroundRgb)

            repeat(maxSteps) { step ->
                if (currentContrast >= minContrast - EPS) {
                    return CorrectionResult.Solved(
                        hsl = currentHsl, rgb = currentRgb,
                        contrast = currentContrast, stepsUsed = step,
                    )
                }
                val t = (step + 1).toDouble() / maxSteps
                val trialLightness = (startHsl.third + (targetEnd - startHsl.third) * t).coerceIn(0.0, 1.0)
                currentHsl = Triple(startHsl.first, startHsl.second, trialLightness)
                currentRgb = hslToRgb(currentHsl)
                currentContrast = contrastRatio(currentRgb, backgroundRgb)
            }

            val direction = if (darken) "压暗" else "提亮"
            return CorrectionResult.Exhausted(
                hsl = currentHsl, rgb = currentRgb, contrast = currentContrast,
                reason = "沿明度轴$direction 步进 $maxSteps 次后对比 %.2f:1，仍低于下限 %.2f:1；" +
                    "明度已抵端点，须换色相或调底色".format(currentContrast, minContrast),
            )
        }

        /** WCAG 相对亮度：sRGB 线性化后 0.2126 / 0.7152 / 0.0722 加权，闭区间 [0,1]。依据 WCAG 2.1。 */
        fun relativeLuminance(rgb: Triple<Int, Int, Int>): Double {
            val r = linearize(rgb.first)
            val g = linearize(rgb.second)
            val b = linearize(rgb.third)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }

        /** 单通道 sRGB 线性化：≤ 0.03928 除 12.92，否则 gamma 2.4 幂次。依据 WCAG 2.1。 */
        private fun linearize(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        /** WCAG 对比度比值：亮者加 0.05 为分子，暗者加 0.05 为分母；返回 [1,21]。依据 WCAG 2.1。 */
        fun contrastRatio(
            foreground: Triple<Int, Int, Int>,
            background: Triple<Int, Int, Int>,
        ): Double {
            val light = max(relativeLuminance(foreground), relativeLuminance(background))
            val dark = min(relativeLuminance(foreground), relativeLuminance(background))
            return (light + 0.05) / (dark + 0.05)
        }

        /** sRGB(0–255) → HSL；H ∈ [0,360)，S / L ∈ [0,1]。纯换算，不依赖平台颜色类。 */
        private fun rgbToHsl(r: Int, g: Int, b: Int): Triple<Double, Double, Double> {
            val rn = r / 255.0
            val gn = g / 255.0
            val bn = b / 255.0
            val max = max(rn, max(gn, bn))
            val min = min(rn, min(gn, bn))
            val lightness = (max + min) / 2.0
            val delta = max - min
            if (delta <= 1e-9) return Triple(0.0, 0.0, lightness)
            val saturation = if (lightness < 0.5) delta / (max + min) else delta / (2.0 - max - min)
            val hue = when (max) {
                rn -> ((gn - bn) / delta) % 6.0
                gn -> (bn - rn) / delta + 2.0
                else -> (rn - gn) / delta + 4.0
            } * 60.0
            return Triple((hue % 360.0 + 360.0) % 360.0, saturation, lightness)
        }

        /** HSL → sRGB(0–255)；灰阶（饱和 0）直接按明度取三通道等值。 */
        private fun hslToRgb(hsl: Triple<Double, Double, Double>): Triple<Int, Int, Int> {
            val (h, s, l) = hsl
            if (s <= 1e-9) {
                val gray = Math.round(l * 255.0).toInt().coerceIn(0, 255)
                return Triple(gray, gray, gray)
            }
            val q = if (l < 0.5) l * (1.0 + s) else l + s - l * s
            val p = 2.0 * l - q
            val rn = hueToChannel(p, q, h / 360.0 + 1.0 / 3.0)
            val gn = hueToChannel(p, q, h / 360.0)
            val bn = hueToChannel(p, q, h / 360.0 - 1.0 / 3.0)
            return Triple(
                Math.round(rn * 255.0).toInt().coerceIn(0, 255),
                Math.round(gn * 255.0).toInt().coerceIn(0, 255),
                Math.round(bn * 255.0).toInt().coerceIn(0, 255),
            )
        }

        /** HSL 单通道换算辅助：t 绕回 [0,1) 后按六段折线取通道值。 */
        private fun hueToChannel(p: Double, q: Double, tRaw: Double): Double {
            var t = tRaw % 1.0
            if (t < 0) t += 1.0
            return when {
                t < 1.0 / 6.0 -> p + (q - p) * 6.0 * t
                t < 0.5 -> q
                t < 2.0 / 3.0 -> p + (q - p) * (2.0 / 3.0 - t) * 6.0
                else -> p
            }
        }

        /** 打包不透明 ARGB：alpha 固定 0xFF，通道 0–255；不调用平台 Color 类。 */
        private fun packArgb(r: Int, g: Int, b: Int): Int =
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b

        /** 解包打包 ARGB 为三通道；供单测取回通道核对，core 不依赖平台颜色解析。 */
        fun unpackArgb(argb: Int): Triple<Int, Int, Int> =
            Triple((argb ushr 16) and 0xFF, (argb ushr 8) and 0xFF, argb and 0xFF)
    }
}

/** 主题令牌派生纯函数门面：规则收口在 [ThemeTokenDeriveContract.Contract]，本对象只转发；返回类型用全限定名。 */
object ThemeTokenDeriver : ThemeTokenDeriveContract {

    /** 派生门面：委托 [ThemeTokenDeriveContract.Contract.derive]，纯函数无附加状态。 */
    fun derive(
        seedRgb: Triple<Int, Int, Int>,
        backgroundRgb: Triple<Int, Int, Int>?,
        mode: TokenMode?,
        ladder: List<Double>,
        minContrast: Double = ThemeTokenDeriveContract.Contract.DEFAULT_MIN_CONTRAST,
        maxSteps: Int = ThemeTokenDeriveContract.Contract.DEFAULT_MAX_STEPS,
    ): ThemeTokenDeriveContract.TokenDeriveOutcome =
        ThemeTokenDeriveContract.Contract.derive(seedRgb, backgroundRgb, mode, ladder, minContrast, maxSteps)
}
