package io.legado.app.core.render

import kotlin.math.max
import kotlin.math.min

/**
 * 磨砂毛玻璃合成参数求解契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 本契约只做「参数求解」：输入背景亮度、前景亮度、对比度目标、设备能力档，
 * 输出模糊半径、饱和度提升、暗角强度、描边不透明度、叠色 rgba 与暖金辉光参数；
 * 实际 RenderEffect / Modifier 接线归视觉层另单，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕
 * - 磨砂模糊半径 18dp 回 token `frost-blur-radius-dp`（`docs/契约-设计token.json:566`）；
 *   API 26-30 不走模糊改半透明叠色模拟（同件 note）。
 * - 低端机「磨砂改纯色半透明」（`docs/落文-设计规格.md:531`：低端机磨砂降级纯色
 *   半透明，不降粒子、不砍功能）。
 * - 暖金 `#D4A54A = rgb(212,165,74)`，默认辉光 `0 0 12px rgba(212,165,74,0.3)`、
 *   悬浮 `0 0 20px rgba(212,165,74,0.45)`（`docs/落文-规格切片/切片-25-卡片设计规格.md:10-11`）。
 * - 墨灰 `#1A1410 = rgb(26,20,16)` 为 12 色冻结表色（`docs/落文-设计规格.md:411`）。
 * 切片未单列分档模糊半径 / 饱和度 / 暗角 / 描边数值，分档表按上述口径推演，理由逐条
 * 写在档位表注释里，供 B 段回源复核。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）落 [FrostedOutcome.InsufficientData]；
 * 档位未知、亮度越界、对比度目标越界、模糊半径为负落 [FrostedOutcome.Unsupported]；
 * 可读性闸把叠色加深到触顶仍不达标落 [FrostedOutcome.Clamped]，显式带理由，不静默
 * 取默认值兜底、不抛运行时异常。本函数纯：不读时钟、不读平台状态、不做任何绘制。
 */
interface FrostedGlassContract {

    /**
     * 设备能力档：低 / 中 / 高三档；档位决定模糊半径、叠色基调与辉光强弱。
     *
     * 〔为什么三档〕对应低端机降级口径（落文-设计规格:531）与 API 分档（31+ 走
     * RenderEffect，26-30 半透明模拟），core 只认档位枚举，机型探测归上层端口注入。
     */
    enum class CapabilityTier {
        /** 低档：不启用模糊，只靠叠色与描边维持可读性，辉光关闭，结果标 degraded。 */
        LOW,

        /** 中档：收窄模糊半径与辉光，叠色基调略提，平衡观感与帧率。 */
        MEDIUM,

        /** 高档：全量磨砂参数，模糊半径回 token 18dp，暖金辉光取默认档。 */
        HIGH,
    }

    /**
     * 叠色 rgba（纯数据，不绑定平台 Color 类型）。
     *
     * @param red 红通道，闭区间 [0, 255]
     * @param green 绿通道，闭区间 [0, 255]
     * @param blue 蓝通道，闭区间 [0, 255]
     * @param alpha 不透明度，闭区间 [0, 1]；可读性闸只在本区间内加深
     */
    data class RgbaColor(
        val red: Int,
        val green: Int,
        val blue: Int,
        val alpha: Double,
    )

    /**
     * 暖金辉光叠加参数（强度 / 半径随档位单调，低档关闭）。
     *
     * @param strength 辉光强度，闭区间 [0, 1]；0 表示不叠加辉光
     * @param radiusDp 辉光扩散半径（dp）；高档 12.0 回切片-25:10 默认档 12px
     */
    data class WarmGlow(
        val strength: Double,
        val radiusDp: Double,
    )

    /**
     * 求解后的磨砂合成参数集（全部为可调系数，视觉层按自身渲染管线解释单位）。
     *
     * @param blurRadiusDp 模糊半径（dp）；低档为 0.0，表示不启用模糊
     * @param saturationBoost 背景饱和度提升量，闭区间 [0, 1]
     * @param vignetteStrength 暗角强度，闭区间 [0, 1]
     * @param strokeOpacity 描边不透明度，闭区间 [0, 1]
     * @param overlay 叠色 rgba；可读性闸可能在档位基调上加深其 alpha
     * @param glow 暖金辉光参数
     */
    data class FrostedParams(
        val blurRadiusDp: Double,
        val saturationBoost: Double,
        val vignetteStrength: Double,
        val strokeOpacity: Double,
        val overlay: RgbaColor,
        val glow: WarmGlow,
    )

    /** 求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface FrostedOutcome {

        /**
         * 求解成功：参数落在可达区间，对比度达标。
         *
         * @param params 合成参数集
         * @param degraded 是否走了能力降级（低档无模糊只加叠色时为 true）；
         *   上层据此挂「低端机降级」标识，但不得把 degraded 解释为不可用
         */
        data class Resolved(
            val params: FrostedParams,
            val degraded: Boolean,
        ) : FrostedOutcome

        /**
         * 触顶兜底：可读性闸把叠色 alpha 加深到 [Contract.MAX_OVERLAY_ALPHA] 仍未达
         * 目标对比度，或某项系数撞到区间上界；[reason] 说明触顶项，视觉层需按降级
         * 观感处理，不得假装对比度已达标。
         */
        data class Clamped(
            val params: FrostedParams,
            val reason: String,
        ) : FrostedOutcome

        /**
         * 不可受理：档位未知、亮度越界、对比度目标越界、模糊半径为负等规格外输入；
         * [reason] 说明哪一项不合法，core 不猜最近档位、不就近截断。
         */
        data class Unsupported(val reason: String) : FrostedOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity 等非有限值，无法参与亮度与对比度计算；
         * [reason] 说明缺哪一项，上层应回数据源补值后重算。
         */
        data class InsufficientData(val reason: String) : FrostedOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 对比度目标下限：1.0 等于无对比；低于此值属规格外输入。 */
        const val MIN_CONTRAST = 1.0

        /** 对比度目标上限：WCAG 理论对比度上限 21:1，超出即越界。 */
        const val MAX_CONTRAST = 21.0

        /** 叠色 alpha 触顶值：再加深会糊成纯色、损失磨砂质感，故封死上界。 */
        const val MAX_OVERLAY_ALPHA = 0.92

        /** 亮度合法区间下界（0.0 = 纯黑）。 */
        const val MIN_LUMINANCE = 0.0

        /** 亮度合法区间上界（1.0 = 纯白）。 */
        const val MAX_LUMINANCE = 1.0

        /** 可读性闸加深步长：每轮叠色 alpha 增量；步长集中一处，禁散落在循环里。 */
        private const val DEEPEN_STEP = 0.08

        /** 暗叠色（墨灰 #1A1410）：前景为亮色时，压暗背景拉开对比。 */
        private val DARK_OVERLAY_RGB = Triple(26, 20, 16)

        /** 亮叠色（绢帛暖白）：前景为暗色时，提亮背景拉开对比；与墨灰成对出现。 */
        private val LIGHT_OVERLAY_RGB = Triple(244, 238, 226)

        /** 档位分档剖面：系数集中一处定义，函数体不散落魔法数。 */
        private data class TierProfile(
            val blurRadiusDp: Double,
            val saturationBoost: Double,
            val vignetteStrength: Double,
            val strokeOpacity: Double,
            val overlayBaseAlpha: Double,
            val glowStrength: Double,
            val glowRadiusDp: Double,
            val degraded: Boolean,
        )

        /**
         * 档位剖面表：
         * - 高档模糊 18.0dp 回 token frost-blur-radius-dp（契约-设计token.json:566）；
         *   辉光 0.30 / 12.0dp 回切片-25:10 默认档 12px、alpha 0.3。
         * - 中档为高档与低档之间的过渡档：模糊收窄到 10.0dp，辉光 0.18 / 8.0dp。
         * - 低档按落文-设计规格:531「磨砂改纯色半透明」：模糊 0.0、辉光关闭，
         *   叠色基调 alpha 最高，靠叠色与描边维持可读性。
         */
        private val PROFILES: Map<CapabilityTier, TierProfile> = mapOf(
            CapabilityTier.HIGH to TierProfile(
                blurRadiusDp = 18.0,
                saturationBoost = 0.18,
                vignetteStrength = 0.22,
                strokeOpacity = 0.55,
                overlayBaseAlpha = 0.32,
                glowStrength = 0.30,
                glowRadiusDp = 12.0,
                degraded = false,
            ),
            CapabilityTier.MEDIUM to TierProfile(
                blurRadiusDp = 10.0,
                saturationBoost = 0.10,
                vignetteStrength = 0.14,
                strokeOpacity = 0.40,
                overlayBaseAlpha = 0.42,
                glowStrength = 0.18,
                glowRadiusDp = 8.0,
                degraded = false,
            ),
            CapabilityTier.LOW to TierProfile(
                blurRadiusDp = 0.0,
                saturationBoost = 0.0,
                vignetteStrength = 0.08,
                strokeOpacity = 0.25,
                overlayBaseAlpha = 0.55,
                glowStrength = 0.0,
                glowRadiusDp = 0.0,
                degraded = true,
            ),
        )

        /**
         * 由亮度与档位求解磨砂合成参数。
         *
         * 校验顺序：非有限 → 档位未知 → 亮度越界 → 对比度越界 → 半径为负；任一不合法
         * 直接返回对应边界态。合法输入走可读性闸：先按档位基调叠色算对比度，不足则
         * 逐档加深叠色 alpha，达标即返回；触顶仍不足返回 [FrostedOutcome.Clamped]。
         *
         * @param backgroundLuminance 背景相对亮度代理值，闭区间 [0, 1]
         * @param foregroundLuminance 前景（文字 / 图标）相对亮度代理值，闭区间 [0, 1]
         * @param contrastTarget 目标对比度比（如 4.5 = WCAG AA 正文），闭区间 [1.0, 21.0]
         * @param tier 设备能力档；null 表示档位未知，落 Unsupported
         * @param blurRadiusOverride 外部指定模糊半径（dp）；null 走档位表；负值落 Unsupported
         */
        fun resolve(
            backgroundLuminance: Double,
            foregroundLuminance: Double,
            contrastTarget: Double,
            tier: CapabilityTier?,
            blurRadiusOverride: Double? = null,
        ): FrostedOutcome {
            if (!backgroundLuminance.isFinite() ||
                !foregroundLuminance.isFinite() ||
                !contrastTarget.isFinite()
            ) {
                return FrostedOutcome.InsufficientData("输入含非有限值（NaN / ±Infinity），无法计算对比度")
            }
            if (tier == null) {
                return FrostedOutcome.Unsupported("设备能力档未知，不猜最近档位")
            }
            if (backgroundLuminance < MIN_LUMINANCE || backgroundLuminance > MAX_LUMINANCE ||
                foregroundLuminance < MIN_LUMINANCE || foregroundLuminance > MAX_LUMINANCE
            ) {
                return FrostedOutcome.Unsupported("亮度越界：背景 / 前景亮度须落在 [0, 1] 闭区间")
            }
            if (contrastTarget < MIN_CONTRAST || contrastTarget > MAX_CONTRAST) {
                return FrostedOutcome.Unsupported("对比度目标越界：须落在 [1.0, 21.0] 闭区间")
            }
            if (blurRadiusOverride != null && blurRadiusOverride < 0.0) {
                return FrostedOutcome.Unsupported("模糊半径为负：$blurRadiusOverride dp，半径不可为负")
            }

            val profile = PROFILES.getValue(tier)
            val blurRadius = blurRadiusOverride ?: profile.blurRadiusDp
            val lightForeground = foregroundLuminance >= backgroundLuminance
            val overlayRgb = if (lightForeground) DARK_OVERLAY_RGB else LIGHT_OVERLAY_RGB

            // 可读性闸：从档位基调 alpha 起逐档加深；叠色方向由前景明暗决定，
            // 朝远离前景亮度的一侧拉，保证加深动作单调改善对比度。
            var overlayAlpha = profile.overlayBaseAlpha
            var clamped = false
            while (true) {
                val compositeLuminance = compositeLuminance(
                    backgroundLuminance = backgroundLuminance,
                    overlayAlpha = overlayAlpha,
                    overlayRgb = overlayRgb,
                )
                if (contrastRatio(compositeLuminance, foregroundLuminance) >= contrastTarget) break
                if (overlayAlpha >= MAX_OVERLAY_ALPHA) {
                    clamped = true
                    break
                }
                overlayAlpha = min(MAX_OVERLAY_ALPHA, overlayAlpha + DEEPEN_STEP)
            }

            val params = FrostedParams(
                blurRadiusDp = blurRadius,
                saturationBoost = profile.saturationBoost,
                vignetteStrength = profile.vignetteStrength,
                strokeOpacity = profile.strokeOpacity,
                overlay = RgbaColor(
                    red = overlayRgb.first,
                    green = overlayRgb.second,
                    blue = overlayRgb.third,
                    alpha = overlayAlpha,
                ),
                glow = WarmGlow(
                    strength = profile.glowStrength,
                    radiusDp = profile.glowRadiusDp,
                ),
            )

            return if (clamped) {
                FrostedOutcome.Clamped(
                    params = params,
                    reason = "叠色 alpha 已触顶 ${MAX_OVERLAY_ALPHA}，对比度仍未达目标 $contrastTarget",
                )
            } else {
                FrostedOutcome.Resolved(params = params, degraded = profile.degraded)
            }
        }

        /**
         * 外部标签解析能力档：接受中文 / 英文别名与枚举名；识别不出返回 null（交
         * [resolve] 走 Unsupported 分支），不抛异常、不猜最近条目。
         */
        fun parseTier(label: String?): CapabilityTier? {
            val key = label?.trim().orEmpty()
            return CapabilityTier.entries.firstOrNull { entry ->
                entry.name == key || TIER_ALIASES[entry].orEmpty().contains(key)
            }
        }

        /** 前景 / 背景对比度比（WCAG 口径：(L1+0.05)/(L2+0.05)，L1 为较亮者）。 */
        private fun contrastRatio(a: Double, b: Double): Double {
            val light = max(a, b)
            val dark = min(a, b)
            return (light + 0.05) / (dark + 0.05)
        }

        /** 叠色后背景亮度代理：背景与叠色按 alpha 线性混合（纯亮度混合，不做色域转换）。 */
        private fun compositeLuminance(
            backgroundLuminance: Double,
            overlayAlpha: Double,
            overlayRgb: Triple<Int, Int, Int>,
        ): Double {
            val overlayLuminance = relativeLuminanceProxy(overlayRgb)
            return backgroundLuminance * (1.0 - overlayAlpha) + overlayLuminance * overlayAlpha
        }

        /** sRGB 三通道按亮度权值折算的代理亮度（0.2126/0.7152/0.0722），闭区间 [0,1]。 */
        private fun relativeLuminanceProxy(rgb: Triple<Int, Int, Int>): Double {
            val weighted = 0.2126 * rgb.first + 0.7152 * rgb.second + 0.0722 * rgb.third
            return weighted / 255.0
        }

        /** 档位别名表：中文 / 英文常见叫法集中登记，供标签解析回源核对。 */
        private val TIER_ALIASES: Map<CapabilityTier, List<String>> = mapOf(
            CapabilityTier.LOW to listOf("低", "低档", "低端", "low", "light", "reduced"),
            CapabilityTier.MEDIUM to listOf("中", "中档", "中端", "medium", "balanced", "normal"),
            CapabilityTier.HIGH to listOf("高", "高档", "高端", "high", "full", "rich"),
        )
    }
}

/**
 * 磨砂合成参数纯函数求解器（归功能侧）：规则全部收口在
 * [FrostedGlassContract.Contract]，本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [FrostedGlassContract.FrostedOutcome]，不裸写嵌套类型。
 */
object FrostedGlassResolver : FrostedGlassContract {

    /** 求解门面：委托 [FrostedGlassContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        backgroundLuminance: Double,
        foregroundLuminance: Double,
        contrastTarget: Double,
        tier: FrostedGlassContract.CapabilityTier?,
        blurRadiusOverride: Double? = null,
    ): FrostedGlassContract.FrostedOutcome =
        FrostedGlassContract.Contract.resolve(
            backgroundLuminance,
            foregroundLuminance,
            contrastTarget,
            tier,
            blurRadiusOverride,
        )

    /** 标签解析门面：委托 [FrostedGlassContract.Contract.parseTier]。 */
    fun parseTier(label: String?): FrostedGlassContract.CapabilityTier? =
        FrostedGlassContract.Contract.parseTier(label)
}
