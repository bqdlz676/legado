package io.legado.app.core.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import io.legado.app.core.theme.InkPaletteContract.ThemeMode

/**
 * 墨色主题系统与配色派生契约（功能侧冻结项，规则收口在 core，纯 JVM 只出颜色数值与层级，不做绘制）。
 *
 * 本契约只做「配色派生表求解」：给定种子墨色与明暗模式，派生正文 / 标题 / 次要 / 弱化 /
 * 分隔线 / 底纹 / 强调金 / 警示朱八级灰阶与彩阶；每级给出打包 ARGB 与对底色的 WCAG 对比度
 * 比值。Canvas 取色、Compose 主题落地、资源色值映射归视觉层另单，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与 W45 / W48 的分工·冻结〕W45 SilkTextureContract 绢帛底纹求解噪点层数 / 密度 / 墨渍
 * 尺寸与散布，是「纹理」参数；W48 GlowSweepContract 暖金扫光求解扫光带位置 / 辉光强度 / 半径
 * 的时序参数，是「光效」参数；本件只出「配色派生表」——哪一级文字用什么色、对比是否达标，
 * 纹理叠在哪层底色之上、光效叠在哪一级强调色之上，由接线层按本件输出的 ARGB 引用。
 *
 * 〔对比度公式·WCAG〕相对亮度按 sRGB 线性化后加权：单通道 c ∈ [0,1]，c ≤ 0.03928 时
 * c/12.92，否则 ((c + 0.055)/1.055)^2.4；L = 0.2126·R + 0.7152·G + 0.0722·B；
 * 对比度 = (L_light + 0.05)/(L_dark + 0.05)，比值区间 [1, 21]。公式收口在
 * [Contract.relativeLuminance] / [Contract.contrastRatio]，单测逐例核对。
 *
 * 〔明暗对偶·冻结〕明暗互换走对偶映射：亮色底色高明度 / 墨色低明度，暗色反过来；两模式都
 * 保留种子色相，不是通道级简单取反（255 − c 补色会丢掉种子色相，对偶只在明度轴互换两端）。
 *
 * 〔边界口径·冻结〕种子通道越界、对比度下限越界、层级数 ≤ 0、模式未知、加深到端点仍反差
 * 不足落 [InkPaletteOutcome.Rejected]；下限非有限值落 [InkPaletteOutcome.InsufficientData]；
 * 不猜默认种子、不就近截断、不抛异常。本函数纯：不读时钟 / 平台状态、不持可变池，同输入两次派生逐项相等。
 */
interface InkPaletteContract {

    /** 明暗模式：亮色纸本 / 暗色夜读；两模式在明度轴上是对偶两端，core 只认枚举，探测归上层端口注入。 */
    enum class ThemeMode {
        /** 亮色：高明度绢纸底色，正文走深墨。 */
        LIGHT,

        /** 暗色：低明度夜读底色，正文走浅墨。 */
        DARK,
    }

    /** 八级角色：前五级灰阶（正文 → 分隔线，越次要越接近底色），底纹是底色邻近纸调，末两级彩阶独立于灰阶色相。 */
    enum class InkRole {
        /** 正文：阅读主墨，对底色对比度要求最高。 */
        BODY,

        /** 标题：比正文略浅一档，层级次于正文。 */
        TITLE,

        /** 次要：摘要 / 元信息等辅文，再向底色靠拢一档。 */
        SECONDARY,

        /** 弱化：注释 / 脚注等弱提示，接近底色但仍可辨。 */
        WEAK,

        /** 分隔线：分割条 / 描边，灰阶里最接近底色的一级。 */
        DIVIDER,

        /** 底纹：底色邻近纸调，用于卡片 / 面板衬底，不是文字色。 */
        SURFACE,

        /** 强调金：彩阶，暖金辉光固有色，色相独立于种子灰阶。 */
        ACCENT_GOLD,

        /** 警示朱：彩阶，警示 / 错提示朱红，色相独立于种子灰阶。 */
        WARN_VERMILION,
    }

    /**
     * 单级配色快照（不可变纯数据；不绑定平台 Color 类型）。
     *
     * @param role 本级角色
     * @param argb 打包 ARGB（0xFFRRGGBB，不透明）；上层按整数取通道，core 不持有 Color 对象
     * @param contrast 对底色的 WCAG 对比度比值，闭区间 [1, 21]
     * @param chromatic 是否彩阶：金 / 朱为 true，灰阶与底纹为 false
     */
    data class InkColorStop(
        val role: InkRole,
        val argb: Int,
        val contrast: Double,
        val chromatic: Boolean,
    )

    /**
     * 一整份派生配色表。
     *
     * @param mode 本次派生使用的明暗模式（回推输入值）
     * @param backgroundArgb 底色打包 ARGB；所有级别对比度都相对它计算
     * @param seedArgb 种子墨色打包 ARGB（回推输入值）
     * @param stops 八级角色快照，顺序与 [InkRole] 声明一致
     * @param grayRamp 灰阶单调序列（正文 → 分隔线方向）；长度等于层级数，越后越接近底色
     */
    data class InkPalette(
        val mode: ThemeMode,
        val backgroundArgb: Int,
        val seedArgb: Int,
        val stops: List<InkColorStop>,
        val grayRamp: List<InkColorStop>,
    )

    /**
     * 派生封闭结果四态，禁 null 兜底；每个边界态都带可读理由。
     * [Derived] 一次达标；[Adjusted] 正文经自动加深才达标（调整项单列）；
     * [Rejected] 规格外输入 / 反差不足；[InsufficientData] 输入含非有限值。
     */
    sealed interface InkPaletteOutcome {

        /**
         * 派生成功：未走加深，全表一次达标。
         *
         * @param palette 配色表
         * @param contrasts 各级对底色对比度，顺序与 [InkRole] 一致；便于单测逐例钉死比值
         */
        data class Derived(
            val palette: InkPalette,
            val contrasts: List<Double>,
        ) : InkPaletteOutcome

        /**
         * 触界加深：种子基调对比不足，正文向明度端点自动加深后达标；[adjusted] 为被移动的
         * 级别快照，[reason] 说明触发项与加深方向；上层不得假装种子原色仍在表内。
         */
        data class Adjusted(
            val palette: InkPalette,
            val adjusted: List<InkColorStop>,
            val reason: String,
        ) : InkPaletteOutcome

        /** 不可受理：种子通道越界、对比度下限越界、层级数 ≤ 0、模式未知、加深到端点仍反差不足；[reason] 带数值与处置方向。 */
        data class Rejected(val reason: String) : InkPaletteOutcome

        /** 数据不足：对比度下限含 NaN / ±Infinity 等非有限值；[reason] 说明缺哪一项，上层补值后重算。 */
        data class InsufficientData(val reason: String) : InkPaletteOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** WCAG 对比度比值下限：1.0 等于同色无对比，低于此值属规格外输入。 */
        const val MIN_CONTRAST_RATIO: Double = 1.0

        /** WCAG 对比度比值上限：理论极值 21:1，超出即越界。 */
        const val MAX_CONTRAST_RATIO: Double = 21.0

        /** 默认正文对比度下限：WCAG AA 正文口径 4.5:1；调用方可在合法区间内另给。 */
        const val DEFAULT_MIN_CONTRAST: Double = 4.5

        /** 亮色底色明度（HSL L，闭区间 [0,1]）：绢纸偏暖，不顶到纯白以免刺眼。 */
        const val LIGHT_BACKGROUND_LIGHTNESS: Double = 0.96

        /** 暗色底色明度：夜读深底，不顶到纯黑以保留绢帛层次。 */
        const val DARK_BACKGROUND_LIGHTNESS: Double = 0.10

        /** 亮色正文基准明度：深墨起步，对比不足时再向 0 加深。 */
        const val LIGHT_BODY_LIGHTNESS: Double = 0.14

        /** 暗色正文基准明度：浅墨起步，对比不足时再向 1 提亮。 */
        const val DARK_BODY_LIGHTNESS: Double = 0.88

        /** 亮色底色饱和度：只保留种子色相的一层薄染；取值须保证近灰种子在 8-bit 量化后底色仍回算到种子色相。 */
        const val LIGHT_BACKGROUND_SATURATION: Double = 0.18

        /** 暗色底色饱和度：暗底三通道绝对值小，8-bit 量化相对更粗、易抹平色相；须比亮色取更浓一档才保得住种子色相。 */
        const val DARK_BACKGROUND_SATURATION: Double = 0.40

        /** 正文饱和度：灰阶基调，彩感很弱；金 / 朱另取高饱和。 */
        const val BODY_SATURATION: Double = 0.12

        /** 强调金色相（度，HSL H）：暖金区间，固定独立于种子色相。 */
        const val GOLD_HUE: Double = 42.0

        /** 强调金饱和度：彩阶需高于灰阶一档。 */
        const val GOLD_SATURATION: Double = 0.72

        /** 亮色模式强调金明度。 */
        const val LIGHT_GOLD_LIGHTNESS: Double = 0.42

        /** 暗色模式强调金明度。 */
        const val DARK_GOLD_LIGHTNESS: Double = 0.62

        /** 警示朱色相（度）：朱红区间，固定独立于种子色相。 */
        const val VERMILION_HUE: Double = 8.0

        /** 警示朱饱和度。 */
        const val VERMILION_SATURATION: Double = 0.75

        /** 亮色模式警示朱明度。 */
        const val LIGHT_VERMILION_LIGHTNESS: Double = 0.40

        /** 暗色模式警示朱明度。 */
        const val DARK_VERMILION_LIGHTNESS: Double = 0.60

        /** 正文加深步数：从基准明度向端点分若干步推进，每步重算对比；集中一处防散落。 */
        const val DEEPEN_STEPS: Int = 12

        /** 灰阶五角色在正文→底色轴上的归一化位置（0 = 正文端，1 = 底色端）。 */
        private val GRAY_POSITIONS: Map<InkRole, Double> = mapOf(
            InkRole.BODY to 0.0,
            InkRole.TITLE to 0.18,
            InkRole.SECONDARY to 0.42,
            InkRole.WEAK to 0.68,
            InkRole.DIVIDER to 0.92,
        )

        /** 彩阶角色表：与灰阶分表，换种子时彩阶色相不跟着种子灰阶漂移。 */
        private val CHROMATIC_ROLES: Set<InkRole> = setOf(
            InkRole.ACCENT_GOLD,
            InkRole.WARN_VERMILION,
        )

        /**
         * 由种子墨色与明暗模式派生配色表。
         *
         * 校验顺序：非有限闸 → 模式未知闸 → 种子通道闸 → 对比度下限闸 → 层级数闸；合法输入先
         * 装配底色 / 灰阶 / 彩阶，再走正文可读性闸：对比不足按步进加深，加深到端点仍不足落
         * [InkPaletteOutcome.Rejected]。
         *
         * @param seedRgb 种子墨色三通道（0–255）；任一通道越界落 Rejected
         * @param mode 明暗模式；null 表示未知，落 Rejected，不猜默认模式
         * @param minContrast 正文对底色对比度下限，合法区间 [MIN_CONTRAST_RATIO, MAX_CONTRAST_RATIO]
         * @param grayTierCount 灰阶序列层级数；必须 ≥ 1，≤ 0 落 Rejected
         */
        fun derive(
            seedRgb: Triple<Int, Int, Int>,
            mode: ThemeMode?,
            minContrast: Double,
            grayTierCount: Int,
        ): InkPaletteOutcome {
            // ① 非有限值会沿对比度链污染整份表，入口即拒。
            if (!minContrast.isFinite()) {
                return InkPaletteOutcome.InsufficientData(
                    "对比度下限非有限值：$minContrast（NaN / ±Infinity），须上层补有限值后重算",
                )
            }
            // ② 模式未知不猜亮色 / 暗色，交上层显式传入枚举。
            if (mode == null) {
                return InkPaletteOutcome.Rejected(
                    "明暗模式未知：null；不猜默认模式，须上层显式传入 ThemeMode 之一",
                )
            }
            // ③ 种子通道越界：色值不存在于 sRGB 空间，拒入而不是夹取到最近通道。
            val (seedR, seedG, seedB) = seedRgb
            if (seedR !in 0..255 || seedG !in 0..255 || seedB !in 0..255) {
                return InkPaletteOutcome.Rejected(
                    "种子色通道越界：R=$seedR G=$seedG B=$seedB（须各在 0..255）；不就近截断到合法通道",
                )
            }
            // ④ 对比度下限越界：低于 1 等于无对比，高于 21 超出 WCAG 理论极值。
            if (minContrast < MIN_CONTRAST_RATIO || minContrast > MAX_CONTRAST_RATIO) {
                return InkPaletteOutcome.Rejected(
                    "对比度下限越界：$minContrast（须在 [$MIN_CONTRAST_RATIO, $MAX_CONTRAST_RATIO]）；不夹取到端点",
                )
            }
            // ⑤ 层级数 ≤ 0：灰阶序列无条目可排，语义不成立，拒入而不是按 1 兜底。
            if (grayTierCount <= 0) {
                return InkPaletteOutcome.Rejected(
                    "灰阶层级数为非正值：$grayTierCount（须 > 0）；层级数 0 无法构成单调序列",
                )
            }

            val seedHsl = rgbToHsl(seedR, seedG, seedB)
            val seedArgb = packArgb(seedR, seedG, seedB)
            val backgroundHsl = Triple(seedHsl.first, backgroundSaturation(mode), backgroundLightness(mode))
            val backgroundRgb = hslToRgb(backgroundHsl)
            val backgroundArgb = packArgb(backgroundRgb.first, backgroundRgb.second, backgroundRgb.third)

            // ⑥ 正文可读性闸：基准对比不足时按步进向端点加深；记录是否动过正文。
            var bodyHsl = Triple(seedHsl.first, BODY_SATURATION, bodyBaseLightness(mode))
            var adjustedBody: InkColorStop? = null
            var bodyContrast = contrastRatio(hslToRgb(bodyHsl), backgroundRgb)
            if (bodyContrast < minContrast) {
                val deepened = deepenBody(mode, bodyHsl, backgroundRgb, minContrast)
                bodyHsl = deepened.hsl
                bodyContrast = deepened.contrast
                if (bodyContrast < minContrast) {
                    return InkPaletteOutcome.Rejected(
                        "反差不足：正文加深到明度端点后对底色对比仍为 %.2f:1，未达下限 %.2f:1；换种子或调底色后重算"
                            .format(bodyContrast, minContrast),
                    )
                }
                val bodyRgb = hslToRgb(bodyHsl)
                adjustedBody = InkColorStop(
                    role = InkRole.BODY,
                    argb = packArgb(bodyRgb.first, bodyRgb.second, bodyRgb.third),
                    contrast = bodyContrast,
                    chromatic = false,
                )
            }

            val stops = ArrayList<InkColorStop>(InkRole.entries.size)
            stops += roleStop(InkRole.BODY, bodyHsl, backgroundRgb, chromatic = false)
            stops += GRAY_POSITIONS.entries
                .filter { it.key != InkRole.BODY }
                .map { (role, pos) ->
                    roleStop(role, interpolateHsl(bodyHsl, backgroundHsl, pos), backgroundRgb, chromatic = false)
                }
            val surfaceHsl = interpolateHsl(backgroundHsl, bodyHsl, 0.06)
            stops += roleStop(InkRole.SURFACE, surfaceHsl, backgroundRgb, chromatic = false)
            stops += accentStops(mode, backgroundRgb)

            val palette = InkPalette(
                mode = mode,
                backgroundArgb = backgroundArgb,
                seedArgb = seedArgb,
                stops = stops,
                grayRamp = buildGrayRamp(bodyHsl, backgroundHsl, backgroundRgb, grayTierCount),
            )
            val contrasts = stops.map { it.contrast }

            return if (adjustedBody != null) {
                InkPaletteOutcome.Adjusted(
                    palette = palette,
                    adjusted = listOf(adjustedBody),
                    reason = "正文基准对比不足，已向${if (mode == ThemeMode.LIGHT) "深墨" else "浅墨"}端点加深至达标",
                )
            } else {
                InkPaletteOutcome.Derived(palette = palette, contrasts = contrasts)
            }
        }

        /** 亮色 / 暗色底色明度，对偶两端取一处。 */
        private fun backgroundLightness(mode: ThemeMode): Double = when (mode) {
            ThemeMode.LIGHT -> LIGHT_BACKGROUND_LIGHTNESS
            ThemeMode.DARK -> DARK_BACKGROUND_LIGHTNESS
        }

        /** 亮色 / 暗色底色饱和度；暗底量化更粗，取更浓一档保种子色相。 */
        private fun backgroundSaturation(mode: ThemeMode): Double = when (mode) {
            ThemeMode.LIGHT -> LIGHT_BACKGROUND_SATURATION
            ThemeMode.DARK -> DARK_BACKGROUND_SATURATION
        }

        /** 亮色 / 暗色正文基准明度；加深只动明度，不动色相与饱和。 */
        private fun bodyBaseLightness(mode: ThemeMode): Double = when (mode) {
            ThemeMode.LIGHT -> LIGHT_BODY_LIGHTNESS
            ThemeMode.DARK -> DARK_BODY_LIGHTNESS
        }

        /** 正文加深：沿明度轴向端点步进，每步重算对比；返回到达达标或端点的 HSL 与对比。 */
        private fun deepenBody(
            mode: ThemeMode,
            bodyHsl: Triple<Double, Double, Double>,
            backgroundRgb: Triple<Int, Int, Int>,
            minContrast: Double,
        ): DeepenResult {
            val targetLightness = if (mode == ThemeMode.LIGHT) 0.0 else 1.0
            val startLightness = bodyHsl.third
            var current = bodyHsl
            var currentRgb = hslToRgb(current)
            var currentContrast = contrastRatio(currentRgb, backgroundRgb)
            repeat(DEEPEN_STEPS) { step ->
                if (currentContrast >= minContrast) return DeepenResult(current, currentContrast)
                val t = (step + 1).toDouble() / DEEPEN_STEPS
                val lightness = startLightness + (targetLightness - startLightness) * t
                current = Triple(current.first, current.second, lightness)
                currentRgb = hslToRgb(current)
                currentContrast = contrastRatio(currentRgb, backgroundRgb)
            }
            return DeepenResult(current, currentContrast)
        }

        /** 加深过程的中间结果：HSL 与对底色对比度；私有收口，不暴露给外层。 */
        private data class DeepenResult(
            val hsl: Triple<Double, Double, Double>,
            val contrast: Double,
        )

        /** 装配灰阶序列：正文端 → 底色端线性插值，层级数即序列长度；越后越接近底色。 */
        private fun buildGrayRamp(
            bodyHsl: Triple<Double, Double, Double>,
            backgroundHsl: Triple<Double, Double, Double>,
            backgroundRgb: Triple<Int, Int, Int>,
            tierCount: Int,
        ): List<InkColorStop> {
            val roles = listOf(InkRole.BODY, InkRole.TITLE, InkRole.SECONDARY, InkRole.WEAK, InkRole.DIVIDER)
            val out = ArrayList<InkColorStop>(tierCount)
            repeat(tierCount) { i ->
                val t = if (tierCount == 1) 0.0 else i.toDouble() / (tierCount - 1)
                val role = roles[minOf(i, roles.size - 1)]
                out += roleStop(role, interpolateHsl(bodyHsl, backgroundHsl, t), backgroundRgb, chromatic = false)
            }
            return out
        }

        /** 彩阶两级：金 / 朱取固定色相与饱和，明度按模式；独立于种子灰阶表，彩阶标记回 [CHROMATIC_ROLES]。 */
        private fun accentStops(mode: ThemeMode, backgroundRgb: Triple<Int, Int, Int>): List<InkColorStop> {
            val goldLightness = if (mode == ThemeMode.LIGHT) LIGHT_GOLD_LIGHTNESS else DARK_GOLD_LIGHTNESS
            val vermilionLightness = if (mode == ThemeMode.LIGHT) LIGHT_VERMILION_LIGHTNESS else DARK_VERMILION_LIGHTNESS
            val gold = roleStop(
                InkRole.ACCENT_GOLD, Triple(GOLD_HUE, GOLD_SATURATION, goldLightness),
                backgroundRgb, chromatic = InkRole.ACCENT_GOLD in CHROMATIC_ROLES,
            )
            val vermilion = roleStop(
                InkRole.WARN_VERMILION, Triple(VERMILION_HUE, VERMILION_SATURATION, vermilionLightness),
                backgroundRgb, chromatic = InkRole.WARN_VERMILION in CHROMATIC_ROLES,
            )
            return listOf(gold, vermilion)
        }

        /** 单级装配：HSL → RGB → 打包 ARGB，顺手算对底色对比；色相 / 饱和 / 明度外不做修饰。 */
        private fun roleStop(
            role: InkRole,
            hsl: Triple<Double, Double, Double>,
            backgroundRgb: Triple<Int, Int, Int>,
            chromatic: Boolean,
        ): InkColorStop {
            val rgb = hslToRgb(hsl)
            return InkColorStop(
                role = role,
                argb = packArgb(rgb.first, rgb.second, rgb.third),
                contrast = contrastRatio(rgb, backgroundRgb),
                chromatic = chromatic,
            )
        }

        /** HSL 两端线性插值：色相沿短弧走，饱和 / 明度直线；t ∈ [0,1]，0 = a，1 = b。 */
        private fun interpolateHsl(
            a: Triple<Double, Double, Double>,
            b: Triple<Double, Double, Double>,
            t: Double,
        ): Triple<Double, Double, Double> {
            val hue = interpolateHue(a.first, b.first, t)
            val sat = a.second + (b.second - a.second) * t
            val light = a.third + (b.third - a.third) * t
            return Triple(hue, sat.coerceIn(0.0, 1.0), light.coerceIn(0.0, 1.0))
        }

        /** 色相短弧插值：350° 与 10° 之间走 20° 短弧，不绕 340° 长弧。 */
        private fun interpolateHue(a: Double, b: Double, t: Double): Double {
            val delta = ((b - a + 540.0) % 360.0) - 180.0
            return ((a + delta * t) % 360.0 + 360.0) % 360.0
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
        fun contrastRatio(
            foreground: Triple<Int, Int, Int>,
            background: Triple<Int, Int, Int>,
        ): Double {
            val light = max(relativeLuminance(foreground), relativeLuminance(background))
            val dark = min(relativeLuminance(foreground), relativeLuminance(background))
            return (light + 0.05) / (dark + 0.05)
        }

        /** 两色 RGB 欧氏距离：单测用它钉「分隔线最接近底色」，不参与派生计算。 */
        fun rgbDistance(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Double {
            val dr = a.first - b.first
            val dg = a.second - b.second
            val db = a.third - b.third
            return Math.sqrt((dr * dr + dg * dg + db * db).toDouble())
        }

        /** 解包打包 ARGB 为三通道；供单测取回通道核对，core 不依赖平台颜色解析。 */
        fun unpackArgb(argb: Int): Triple<Int, Int, Int> =
            Triple((argb ushr 16) and 0xFF, (argb ushr 8) and 0xFF, argb and 0xFF)

        /** 色相（度，短弧）：单测钉强调金独立于种子灰阶时比对两色色相用。 */
        fun hueDegrees(rgb: Triple<Int, Int, Int>): Double = rgbToHsl(rgb.first, rgb.second, rgb.third).first

        /** 距底色通道距离；单测钉「分隔线最接近底色」用，不参与派生计算。 */
        fun contrastGap(stop: InkColorStop, backgroundArgb: Int): Double =
            rgbDistance(unpackArgb(stop.argb), unpackArgb(backgroundArgb))
    }
}

/**
 * 墨色配色派生纯函数门面（归功能侧）：规则全部收口在 [InkPaletteContract.Contract]，
 * 本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [InkPaletteContract.InkPaletteOutcome]，不裸写嵌套类型。
 */
object InkPaletteResolver : InkPaletteContract {

    /** 派生门面：委托 [InkPaletteContract.Contract.derive]，纯函数无附加状态。 */
    fun derive(
        seedRgb: Triple<Int, Int, Int>,
        mode: ThemeMode?,
        minContrast: Double = InkPaletteContract.Contract.DEFAULT_MIN_CONTRAST,
        grayTierCount: Int = 5,
    ): InkPaletteContract.InkPaletteOutcome =
        InkPaletteContract.Contract.derive(seedRgb, mode, minContrast, grayTierCount)
}
