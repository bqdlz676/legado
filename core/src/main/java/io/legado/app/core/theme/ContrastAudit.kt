package io.legado.app.core.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import io.legado.app.core.theme.ContrastAuditContract.AuditEntry
import io.legado.app.core.theme.ContrastAuditContract.AuditMode

/**
 * 配色对比度与可读性审计契约（功能侧冻结项，纯 JVM 只出比值 / 等级 / 建议，不做绘制）。
 *
 * 本件只「审计与给建议」：给定底色与一组角色配色，按 WCAG 相对亮度公式逐对算对比度、判
 * 可读性等级；不达标时底色不动，只沿 HSL 明度轴给前景调整建议。core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与 W69 分工〕W69 InkPaletteContract 由种子墨色派生灰阶 / 彩阶 ARGB；本件不派生主题、
 * 不产种子色，只对现成配色表做复核，建议的目标明度交回派生层落地，两件互不持有可变状态。
 *
 * 〔与 W65 分工〕W65 NightShadeContract 求解夜读色温 / 亮度 / 蒙层 / 蓝光削减调光参数；
 * 本件不读时刻传感器、不调色温，只按夜间另设阈值判可读性，调光动作归 W65 与上层接线。
 *
 * 〔透明度口径〕前景含 alpha 时先叠合到底色得等效不透明色，对比与建议都按等效色计算。
 *
 * 〔边界口径〕空表 / 模式未知 / 阈值非有限或越界 / 色值格式非法落 [InsufficientData]；
 * 前景背景叠合后完全相同、或明度推到端点仍不足落 [Failed]；可修落 [Adjusted]；全表达标
 * 落 [Passed]。不猜默认色、不就近截断、不抛异常；纯函数，同输入两次审计逐项相等。
 */
interface ContrastAuditContract {

    /** 明暗审计模式：LIGHT 亮纸本 / DARK 暗夜读；两模式各带一套对比度阈值，core 只认枚举。 */
    enum class AuditMode { LIGHT, DARK }

    /** 被审计五角色：BODY/SECONDARY/ANNOTATION/LINK 为文字角色，DIVIDER 为图形 / 描边角色。 */
    enum class AuditRole { BODY, SECONDARY, ANNOTATION, LINK, DIVIDER }

    /** 明度调整方向：建议只动明度轴，色相与饱和度保持前景原值。 */
    enum class LightnessDirection { DARKEN, LIGHTEN }

    /**
     * 单条被审计配色（不可变纯数据；色值十六进制串传入，core 不持有平台 Color 对象）。
     *
     * @param role 本条角色
     * @param foreground 前景色值：支持 `#RGB` / `#RRGGBB` / `#AARRGGBB`；含 alpha 先叠合到底色
     * @param large 是否大字 / 粗体图形；true 走大字档，默认走正文档（分隔线恒走图形档）
     */
    data class AuditEntry(
        val role: AuditRole,
        val foreground: String,
        val large: Boolean = false,
    )

    /** HSL 快照（H ∈ [0,360)，S / L ∈ [0,1]）；建议项只改 L，H / S 回写前景原值。 */
    data class HslColor(
        val hue: Double,
        val saturation: Double,
        val lightness: Double,
    )

    /**
     * 单条返修建议：底色不动，只给前景明度方案。
     *
     * @param role 被建议角色
     * @param originalHsl 前景叠合后等效色 HSL（建议前原值）
     * @param targetHsl 目标 HSL；色相 / 饱和度与原值相同，仅明度变化
     * @param lightnessDelta 明度偏移量：目标 − 原，负值压暗、正值提亮，闭区间 [-1, 1]
     * @param direction 调整方向：压暗 / 提亮
     * @param estimatedContrast 按目标明度重算的预估对比度
     * @param note 可读说明（方向 / 端点触界），供上层展示，不参与判定
     */
    data class ContrastSuggestion(
        val role: AuditRole,
        val originalHsl: HslColor,
        val targetHsl: HslColor,
        val lightnessDelta: Double,
        val direction: LightnessDirection,
        val estimatedContrast: Double,
        val note: String,
    )

    /**
     * 逐对审计条目（对比度相对底色，透明度已先叠合）。
     *
     * @param role 角色
     * @param foregroundHex 回推的原始前景色值串
     * @param effectiveForeground 叠合 alpha 后的等效不透明 RGB（0–255）
     * @param background 底色 RGB（0–255）
     * @param contrast WCAG 对比度，闭区间 [1, 21]
     * @param threshold 本条达标下限（随模式 / 大字档分流）
     * @param large 是否按大字 / 图形档判级
     * @param passed 是否达标（留 EPS 浮点余量）
     */
    data class AuditedPair(
        val role: AuditRole,
        val foregroundHex: String,
        val effectiveForeground: Triple<Int, Int, Int>,
        val background: Triple<Int, Int, Int>,
        val contrast: Double,
        val threshold: Double,
        val large: Boolean,
        val passed: Boolean,
    )

    /** 一整份审计报告；[worst] 为全表对比最低条目，空表入口已拒，此处仅供结构完整。 */
    data class AuditReport(
        val mode: AuditMode,
        val background: Triple<Int, Int, Int>,
        val entries: List<AuditedPair>,
        val worst: AuditedPair?,
    )

    /** 审计封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface ContrastAuditOutcome {

        /** 审计通过：全表达对应档位下限，未走返修建议。 */
        data class Passed(val report: AuditReport) : ContrastAuditOutcome

        /** 可返修：部分条目不足，只沿前景明度轴即可达标；[suggestions] 逐条给目标明度与偏移量，底色不动。 */
        data class Adjusted(
            val report: AuditReport,
            val suggestions: List<ContrastSuggestion>,
        ) : ContrastAuditOutcome

        /** 不可返修：前景背景完全相同，或明度推到端点仍不足（偏移越出 [0,1]）；[worst] 最差条目，[reason] 带数值与方向。 */
        data class Failed(
            val report: AuditReport,
            val worst: AuditedPair,
            val reason: String,
        ) : ContrastAuditOutcome

        /** 数据不足 / 格式非法：空表、模式未知、阈值非有限或越界、色值解析失败；[reason] 说明缺项，不截断、不兜底。 */
        data class InsufficientData(val reason: String) : ContrastAuditOutcome
    }

    /** 审计规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** WCAG 对比度比值下限：1.0 等于同色无对比，低于此值属规格外输入。 */
        const val MIN_CONTRAST_RATIO: Double = 1.0

        /** WCAG 对比度比值上限：理论极值 21:1，超出即越界。 */
        const val MAX_CONTRAST_RATIO: Double = 21.0
        /** 亮色正文档下限：WCAG AA 正文口径 4.5:1。 */
        const val LIGHT_BODY_MIN: Double = 4.5
        /** 亮色大字 / 图形档下限：WCAG AA 大字口径 3.0:1。 */
        const val LIGHT_LARGE_MIN: Double = 3.0
        /** 暗色正文档下限：夜读护目口径较亮色略放宽，仍守可读底线；与 W65 分工，本件只判阈值。 */
        const val DARK_BODY_MIN: Double = 4.0
        /** 暗色大字 / 图形档下限：夜间图形 / 分隔线对比下限，随正文档同步放宽一档。 */
        const val DARK_LARGE_MIN: Double = 2.8
        /** 明度步进数：建议求解时从当前明度向端点分步扫描，每步重算对比；集中一处防散落。 */
        const val SUGGEST_STEPS: Int = 24
        /** 浮点比较余量：达标判定与单测等值核对共用，避免 4.5000000001 类尾差误判。 */
        const val EPS: Double = 1e-9

        /**
         * 审计入口：逐对算对比、判等级、给前景明度建议。校验顺序：阈值非有限 / 越界 → 模式未知
         * → 空表 → 底色格式 → 逐角色前景格式；合法输入先叠合、算对比判档，再求建议，端点仍不足落 [Failed]。
         * @param backgroundHex 底色 `#RRGGBB`（恒不透明，不参与叠合）
         * @param mode 明暗模式；null 落 [InsufficientData]，不猜默认
         * @param entries 配色表；空表落 [InsufficientData]
         * @param bodyMin 正文档下限覆盖；null 取模式默认 [LIGHT_BODY_MIN] / [DARK_BODY_MIN]
         * @param largeMin 大字 / 图形档下限覆盖；null 取模式默认 [LIGHT_LARGE_MIN] / [DARK_LARGE_MIN]
         */
        fun audit(backgroundHex: String, mode: AuditMode?, entries: List<AuditEntry>,
            bodyMin: Double? = null, largeMin: Double? = null): ContrastAuditOutcome {
            // ① 阈值非有限会沿对比链污染整份报告，入口即拒。
            val thresholds = listOfNotNull(bodyMin, largeMin)
            if (thresholds.any { !it.isFinite() }) {
                return ContrastAuditOutcome.InsufficientData(
                    "对比度下限含非有限值（NaN / ±Infinity）：bodyMin=$bodyMin，largeMin=$largeMin",
                )
            }
            if (thresholds.any { it < MIN_CONTRAST_RATIO || it > MAX_CONTRAST_RATIO }) {
                return ContrastAuditOutcome.InsufficientData(
                    "对比度下限越界：须在 [$MIN_CONTRAST_RATIO, $MAX_CONTRAST_RATIO]，" +
                        "实得 bodyMin=$bodyMin，largeMin=$largeMin；不夹取到端点",
                )
            }
            // ② 模式未知不猜亮色 / 暗色，交上层显式传入枚举。
            if (mode == null) {
                return ContrastAuditOutcome.InsufficientData(
                    "明暗模式未知：null；不猜默认模式，须上层显式传入 AuditMode 之一",
                )
            }
            // ③ 空配色表：无条目可审，语义不成立，拒入而不是按空报告兜底。
            if (entries.isEmpty()) {
                return ContrastAuditOutcome.InsufficientData(
                    "配色表为空：entries 长度 0；须上层先装配正文 / 次要 / 批注 / 链接 / 分隔线至少一条",
                )
            }
            // ④ 底色格式非法：色值不存在于 sRGB 空间，拒入而不是夹取到最近通道。
            val bg = parseHex(backgroundHex)
                ?: return ContrastAuditOutcome.InsufficientData(
                    "底色色值格式非法：`$backgroundHex`；支持 #RGB / #RRGGBB / #AARRGGBB，不就近截断",
                )
            val bgRgb = bg.rgb

            // ⑤ 逐角色解析前景；任一非法即整体拒入，报告不半成品出栈。
            val parsedEntries = ArrayList<Pair<AuditEntry, ArgbColor>>(entries.size)
            for (entry in entries) {
                val fg = parseHex(entry.foreground)
                    ?: return ContrastAuditOutcome.InsufficientData(
                        "角色 ${entry.role} 前景色值格式非法：`${entry.foreground}`；" +
                            "支持 #RGB / #RRGGBB / #AARRGGBB，不就近截断",
                    )
                parsedEntries += entry to fg
            }

            val pairs = ArrayList<AuditedPair>(parsedEntries.size)
            for ((entry, fg) in parsedEntries) {
                // 透明度先叠合到底色：等效色 = fg·α + bg·(1−α)，对比与建议都按等效色走。
                val effective = blendOver(fg.rgb, bgRgb, fg.alpha)
                val contrast = contrastRatio(effective, bgRgb)
                val threshold = thresholdFor(mode, entry.role, entry.large, bodyMin, largeMin)
                pairs += AuditedPair(
                    role = entry.role,
                    foregroundHex = entry.foreground,
                    effectiveForeground = effective,
                    background = bgRgb,
                    contrast = contrast,
                    threshold = threshold,
                    large = entry.large,
                    passed = contrast >= threshold - EPS,
                )
            }

            val worst = pairs.minByOrNull { it.contrast }
            val report = AuditReport(mode = mode, background = bgRgb, entries = pairs, worst = worst)

            // ⑥ 前景背景完全相同：叠合后三通道全等，对比恒为 1:1，无对比可言，显式 Failed。
            val identical = pairs.firstOrNull {
                it.effectiveForeground == it.background
            }
            if (identical != null) {
                return ContrastAuditOutcome.Failed(
                    report = report,
                    worst = identical,
                    reason = "角色 ${identical.role} 前景与背景完全相同，对比度 1.00:1；" +
                        "须先更换前景色相 / 明度后再审计，不就近夹取",
                )
            }

            val failing = pairs.filter { !it.passed }
            if (failing.isEmpty()) {
                return ContrastAuditOutcome.Passed(report)
            }

            // ⑦ 不达标条目逐条求前景明度建议；任一条到端点仍不足，整表 Failed。
            val suggestions = ArrayList<ContrastSuggestion>(failing.size)
            for (pair in failing) {
                when (val solved = solveLightnessSuggestion(pair, bgRgb)) {
                    is SuggestionResult.Unsolvable -> return ContrastAuditOutcome.Failed(
                        report = report,
                        worst = pair,
                        reason = solved.reason,
                    )
                    is SuggestionResult.Solved -> suggestions += solved.suggestion
                }
            }
            return ContrastAuditOutcome.Adjusted(report = report, suggestions = suggestions)
        }

        /** 阈值分流：大字 / 分隔线走图形档，其余走正文档；夜间取另一套默认常量。 */
        private fun thresholdFor(
            mode: AuditMode,
            role: AuditRole,
            large: Boolean,
            bodyMin: Double?,
            largeMin: Double?,
        ): Double {
            val isGraphic = large || role == AuditRole.DIVIDER
            return when (mode) {
                AuditMode.LIGHT -> if (isGraphic) largeMin ?: LIGHT_LARGE_MIN else bodyMin ?: LIGHT_BODY_MIN
                AuditMode.DARK -> if (isGraphic) largeMin ?: DARK_LARGE_MIN else bodyMin ?: DARK_BODY_MIN
            }
        }

        /** 建议求解中间结果：已找到达标明度 / 端点仍不足。私有收口，不暴露给外层。 */
        private sealed interface SuggestionResult {
            /** 可修：找到达标目标明度。 */
            data class Solved(val suggestion: ContrastSuggestion) : SuggestionResult

            /** 不可修：明度推到端点仍不足，偏移越出 [0,1] 可达范围。 */
            data class Unsolvable(val reason: String) : SuggestionResult
        }

        /** 前景明度建议：底色不动，保留色相 / 饱和度，沿明度轴向远离底色端点步进扫描；首个达下限的明度即最小偏移方案，端点仍不足落 Unsolvable。 */
        private fun solveLightnessSuggestion(
            pair: AuditedPair,
            bgRgb: Triple<Int, Int, Int>,
        ): SuggestionResult {
            val originalHsl = rgbToHsl(pair.effectiveForeground)
            val bgLum = relativeLuminance(bgRgb)
            val fgLum = relativeLuminance(pair.effectiveForeground)
            // 底色更亮 → 前景压暗；底色更暗 → 前景提亮；亮度相等（非完全同色的灰阶两端）按压暗保守处理。
            val darken = bgLum >= fgLum
            val targetEnd = if (darken) 0.0 else 1.0
            val direction = if (darken) LightnessDirection.DARKEN else LightnessDirection.LIGHTEN

            repeat(SUGGEST_STEPS) { step ->
                val t = (step + 1).toDouble() / SUGGEST_STEPS
                val trialLightness = originalHsl.lightness + (targetEnd - originalHsl.lightness) * t
                val trialRgb = hslToRgb(Triple(originalHsl.hue, originalHsl.saturation, trialLightness))
                val trialContrast = contrastRatio(trialRgb, bgRgb)
                if (trialContrast >= pair.threshold - EPS) {
                    val delta = trialLightness - originalHsl.lightness
                    // 偏移量必须落在 [-1,1]；越界即步推进算出规格外明度，显式判不可修。
                    if (delta < -1.0 - EPS || delta > 1.0 + EPS) {
                        return SuggestionResult.Unsolvable(
                            "角色 ${pair.role} 明度偏移量 $delta 越出 [-1,1] 可达范围；" +
                                "须换色相 / 调底色后重算",
                        )
                    }
                    val suggestion = ContrastSuggestion(
                        role = pair.role,
                        originalHsl = originalHsl,
                        targetHsl = HslColor(originalHsl.hue, originalHsl.saturation, trialLightness),
                        lightnessDelta = delta,
                        direction = direction,
                        estimatedContrast = trialContrast,
                        note = "底色不动，前景${if (darken) "压暗" else "提亮"}至明度 " +
                            "%.2f（原 %.2f，偏移 %+.2f），预估对比 %.2f:1".format(
                                trialLightness, originalHsl.lightness, delta, trialContrast,
                            ),
                    )
                    return SuggestionResult.Solved(suggestion)
                }
            }

            // 扫满步数仍未达标：已抵明度端点，反差不足属色相 / 底色层面问题，明度轴无解。
            val endpointRgb = hslToRgb(Triple(originalHsl.hue, originalHsl.saturation, targetEnd))
            val endpointContrast = contrastRatio(endpointRgb, bgRgb)
            return SuggestionResult.Unsolvable(
                "角色 ${pair.role} 明度推到${if (darken) "深墨" else "浅墨"}端点后对比 %.2f:1，" +
                    "仍低于下限 %.2f:1；明度偏移已越出 [0,1] 可达范围，须换色相或调底色".format(
                        endpointContrast, pair.threshold,
                    ),
            )
        }

        /** 解析后色值：alpha ∈ [0,255]，rgb 三通道 ∈ [0,255]；解析失败返回 null 由入口统一拒绝。 */
        private data class ArgbColor(val alpha: Int, val rgb: Triple<Int, Int, Int>)

        /**
         * 十六进制色值解析：支持 `#RGB`（两位扩展为 RRGGBB，alpha 不透明）、`#RRGGBB`、
         * `#AARRGGBB`；长度不符 / 含非十六进制字符 / 通道越界返回 null，不就近截断。
         */
        private fun parseHex(raw: String): ArgbColor? {
            var text = raw.trim()
            if (text.startsWith("#")) text = text.substring(1)
            if (text.isEmpty()) return null
            if (!text.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
            val (alpha, rgbText) = when (text.length) {
                3 -> 255 to text.map { "$it$it" }.joinToString("")
                6 -> 255 to text
                8 -> text.substring(0, 2).toInt(16) to text.substring(2, 8)
                else -> return null
            }
            val r = rgbText.substring(0, 2).toInt(16)
            val g = rgbText.substring(2, 4).toInt(16)
            val b = rgbText.substring(4, 6).toInt(16)
            if (alpha !in 0..255 || r !in 0..255 || g !in 0..255 || b !in 0..255) return null
            return ArgbColor(alpha, Triple(r, g, b))
        }

        /** alpha 叠合：前景 atop 背景，等效通道 = fg·α/255 + bg·(1−α/255)，四舍五入取整。 */
        private fun blendOver(fg: Triple<Int, Int, Int>, bg: Triple<Int, Int, Int>, alpha: Int): Triple<Int, Int, Int> {
            val a = alpha / 255.0
            fun channel(f: Int, b: Int): Int =
                Math.round(f * a + b * (1.0 - a)).toInt().coerceIn(0, 255)
            return Triple(channel(fg.first, bg.first), channel(fg.second, bg.second), channel(fg.third, bg.third))
        }

        /** WCAG 相对亮度：sRGB 线性化后按 0.2126 / 0.7152 / 0.0722 加权，闭区间 [0,1]。 */
        fun relativeLuminance(rgb: Triple<Int, Int, Int>): Double {
            val r = linearize(rgb.first)
            val g = linearize(rgb.second)
            val b = linearize(rgb.third)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }

        /** 单通道 sRGB 线性化：≤ 0.03928 除 12.92，否则 gamma 2.4 幂次。 */
        private fun linearize(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        /** WCAG 对比度比值：亮者加 0.05 为分子，暗者加 0.05 为分母；返回 [1, 21]。 */
        fun contrastRatio(foreground: Triple<Int, Int, Int>, background: Triple<Int, Int, Int>): Double {
            val light = max(relativeLuminance(foreground), relativeLuminance(background))
            val dark = min(relativeLuminance(foreground), relativeLuminance(background))
            return (light + 0.05) / (dark + 0.05)
        }

        /** sRGB(0–255) → HSL；H ∈ [0,360)，S / L ∈ [0,1]。纯换算，不依赖平台颜色类。 */
        private fun rgbToHsl(rgb: Triple<Int, Int, Int>): HslColor {
            val rn = rgb.first / 255.0
            val gn = rgb.second / 255.0
            val bn = rgb.third / 255.0
            val max = max(rn, max(gn, bn))
            val min = min(rn, min(gn, bn))
            val lightness = (max + min) / 2.0
            val delta = max - min
            if (delta <= 1e-9) return HslColor(0.0, 0.0, lightness)
            val saturation = if (lightness < 0.5) delta / (max + min) else delta / (2.0 - max - min)
            val hue = when (max) {
                rn -> ((gn - bn) / delta) % 6.0
                gn -> (bn - rn) / delta + 2.0
                else -> (rn - gn) / delta + 4.0
            } * 60.0
            return HslColor((hue % 360.0 + 360.0) % 360.0, saturation, lightness)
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

    }
}

/**
 * 对比度审计纯函数门面（归功能侧）：规则全部收口在 [ContrastAuditContract.Contract]，
 * 本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [ContrastAuditContract.ContrastAuditOutcome]，不裸写嵌套类型。
 */
object ContrastAuditor : ContrastAuditContract {

    /** 审计门面：委托 [ContrastAuditContract.Contract.audit]，纯函数无附加状态。 */
    fun audit(
        backgroundHex: String,
        mode: ContrastAuditContract.AuditMode?,
        entries: List<ContrastAuditContract.AuditEntry>,
        bodyMin: Double? = null,
        largeMin: Double? = null,
    ): ContrastAuditContract.ContrastAuditOutcome =
        ContrastAuditContract.Contract.audit(backgroundHex, mode, entries, bodyMin, largeMin)
}
