package io.legado.app.core.render

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 磨砂毛玻璃模糊口径与采样表契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 〔分工·冻结〕
 * - W96 [MaterialComposite] 只管纸墨五层合成序 / 混合模式 / 等效不透明度，本件不重复求解
 *   纸面质感；本件只给「背景被糊成毛玻璃」这一段的实现口径：降采样倍率、dp→px 半径换算、
 *   核形取舍（两遍可分离高斯 / 多次小半径近似）、夹边取样、tap 权重表、叠层顺序与透明度衰减。
 * - W99 [LanternOverlay] 只管遮罩挖孔几何 / 羽化半径 / 压暗提亮强度；本件不管挖孔几何，
 *   只给挖孔之下背景模糊的取样方案。
 * - [FrostedGlassContract] 出磨砂合成参数（半径 dp、饱和度、叠色 rgba、辉光）；本件吃其
 *   半径口径，补模糊实现侧的采样与核形方案。实际缓冲分配、着色器与上屏接线归视觉层另单，
 *   core 不引平台包、不引视觉层包（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界口径·冻结〕非有限输入、模糊半径 ≤0、降采样倍率 ≤0、机型档位未知、tap 上限越界、
 *   dp 密度 ≤0 一律落 [FrostedBlurOutcome.InsufficientData]，显式带理由；禁 null 兜底、
 *   禁就近截断到端点、禁裸抛运行时异常。本契约纯：不读时钟 / 平台状态、不持有可变池、
 *   不分配绘制对象；同输入两次求解逐项相等。
 */
interface FrostedBlurSpecContract {

    /**
     * 核形取舍：小半径用两遍可分离高斯（横 / 竖各一遍），大半径用多次小半径堆叠近似。
     * 〔为什么两选一〕可分离高斯复杂度随核宽线性，核宽一大 tap 数爆炸；堆叠小核以 √N
     * 合成等效 σ，用遍数换单核宽度，大半径下省算力。
     */
    enum class KernelStyle {
        /** 两遍可分离高斯：横向一遍 + 纵向一遍，核形最贴近理想高斯；小半径首选。 */
        SEPARABLE_GAUSS,

        /** 多次小半径高斯堆叠：N 遍小核 σ 按 σ·√N 合成等效大高斯；大半径近似口径。 */
        REPEATED_SMALL_GAUSS,
    }

    /** 边缘取样策略：本契约只登记夹边一种；镜像 / 环绕 / 透明黑边留待视觉层按场景扩登记。 */
    enum class EdgePolicy {
        /** 夹边（贴边复制）：取样坐标越出缓冲层边界时取边缘像素，不引入透明黑边或接缝。 */
        CLAMP_TO_EDGE,
    }

    /** 叠层角色：毛玻璃段在自下而上合成序中的固定位置；角色即层位，输入不可打乱次序。 */
    enum class BlurLayerRole {
        /** 背景书页内容：被模糊的底层，先降采样再进模糊缓冲。 */
        BACKGROUND,

        /** 降采样缓冲：先把背景缩到 1/downscaleFactor 分辨率，模糊在低分辨率上跑。 */
        DOWNSCALE_BUFFER,

        /** 模糊缓冲：在低分辨率缓冲上跑核卷积，结果再放大回原分辨率。 */
        BLUR_BUFFER,

        /** 毛玻璃叠层：模糊结果之上罩一层半透明色调，位于前景之下。 */
        FROST_OVERLAY,

        /** 前景内容：文字 / 图标，压在毛玻璃叠层之上，不参与模糊。 */
        FOREGROUND,
    }

    /**
     * 单个采样 tap（不可变纯数据，不绑定平台着色器采样类型）。
     *
     * @param offsetPx 相对核中心的亚像素偏移（缓冲层坐标系，单位缓冲层像素）；中心 tap 为 0.0
     * @param weight 采样权重，非负；整表权重归一后和为 1.0
     */
    data class BlurTap(
        val offsetPx: Double,
        val weight: Double,
    )

    /**
     * 模糊口径快照（不可变；上层只取参数与采样表，不回写内核可变状态）。
     *
     * @param radiusDp 目标模糊半径（dp），求解入口已校验 > 0
     * @param density 密度换算系数（dp→px），求解入口已校验 > 0
     * @param radiusPx 全分辨率下的模糊半径像素值 = radiusDp × density
     * @param downscaleFactor 降采样倍率分母（≥1.0）；缓冲层尺寸为全幅的 1/factor
     * @param shrunkenRadiusPx 降采样缓冲层内的等效核半径像素 = radiusPx / downscaleFactor
     * @param kernelStyle 核形取舍结论（可分离 / 多次小半径近似）
     * @param passCount 卷积遍数：可分离为横纵 2 遍；近似为堆叠小核遍数
     * @param edgePolicy 边缘越界取样策略
     * @param overlayBaseOpacity 透明度衰减前的毛玻璃叠层不透明度，闭区间 [0, 1]
     * @param overlayOpacity 衰减后的叠层不透明度，闭区间 [0, 1]；随半径增大单调收窄
     * @param layerOrder 自下而上固定叠层序，恒等于 [Contract.LAYER_ORDER] 保留部分
     * @param auxiliaryRadiusPx 近似口径下单个小核的 σ（缓冲层像素）；可分离口径下与
     *   [shrunkenRadiusPx] 相等，不另起核形
     */
    data class FrostedBlurSpec(
        val radiusDp: Double,
        val density: Double,
        val radiusPx: Double,
        val downscaleFactor: Double,
        val shrunkenRadiusPx: Double,
        val kernelStyle: KernelStyle,
        val passCount: Int,
        val edgePolicy: EdgePolicy,
        val overlayBaseOpacity: Double,
        val overlayOpacity: Double,
        val layerOrder: List<BlurLayerRole>,
        val auxiliaryRadiusPx: Double,
    )

    /** 模糊口径求解封闭结果四态；每个边界态都带可读理由，禁 null、禁裸抛。 */
    sealed interface FrostedBlurOutcome {

        /**
         * 全量口径：半径与档位落在可达区间，走两遍可分离高斯，完整 tap 权重表随快照给出。
         *
         * @param spec 模糊口径快照
         * @param taps 对称采样表，偏移自负到正排列，权重归一和为 1.0
         */
        data class Specified(
            val spec: FrostedBlurSpec,
            val taps: List<BlurTap>,
        ) : FrostedBlurOutcome

        /**
         * 近似口径：半径过大，单核 tap 数失控，改走多次小半径高斯堆叠近似；[reason] 留痕
         * 取舍依据与等效 σ 合成口径，上层不得把近似核冒充理想单核高斯。
         */
        data class Approximated(
            val spec: FrostedBlurSpec,
            val reason: String,
        ) : FrostedBlurOutcome

        /**
         * 降级口径：机型低档收窄核宽 / 提高降采样倍率 / 压半 tap 数；[reason] 留痕降级项。
         * 〔分工〕低档纯色半透明模拟属 [FrostedGlassContract] 叠色口径，本件只出模糊侧参数。
         */
        data class Downgraded(
            val spec: FrostedBlurSpec,
            val reason: String,
        ) : FrostedBlurOutcome

        /**
         * 数据不足 / 不可受理：非有限值、半径 ≤0、倍率 ≤0、档位未知、tap 上限越界、密度 ≤0
         * 等规格外输入；[reason] 说明哪一项不合法，core 不猜默认参数、不就近截断到端点。
         */
        data class InsufficientData(val reason: String) : FrostedBlurOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 模糊半径合法下界：0dp 不构成模糊核，属规格外输入，入口闸拒入。 */
        const val MIN_RADIUS_DP: Double = 0.0

        /** 密度合法下界：0 或负密度无法把 dp 换算成像素，入口闸拒入。 */
        const val MIN_DENSITY: Double = 0.0

        /** 降采样倍率合法下界：1.0 = 不缩小；小于 1.0 属放大缓冲，不在本件口径内。 */
        const val MIN_DOWNSCALE_FACTOR: Double = 1.0

        /** tap 数下限：中心 + 左右一对共 3 个；上限低于此值无法构成对称核。 */
        const val MIN_TAPS: Int = 3

        /**
         * 可分离高斯半径上界（全分辨率像素）：半径 ≤ 此值走两遍可分离；超过则单核宽度
         * 失控，转多次小半径堆叠近似。阈值集中一处，单测按此钉死两档分界。
         */
        const val SEPARABLE_MAX_PX: Double = 24.0

        /** 近似口径堆叠遍数：N 遍小核按 σ·√N 合成等效大高斯；遍数集中一处可调。 */
        const val APPROX_PASS_COUNT: Int = 3

        /** 参考半径（dp）：透明度衰减归一化基准，回磨砂 token 18dp 口径。 */
        const val REFERENCE_RADIUS_DP: Double = 18.0

        /** 透明度衰减斜率：半径每超出参考半径一份，叠层不透明度按双曲线收窄一档。 */
        const val OPACITY_DECAY_SLOPE: Double = 0.15

        /** 叠层不透明度合法区间下界（0.0 = 毛玻璃叠层完全透明）。 */
        const val MIN_OVERLAY_OPACITY: Double = 0.0

        /** 叠层不透明度合法区间上界（1.0 = 叠层完全不透明）。 */
        const val MAX_OVERLAY_OPACITY: Double = 1.0

        /** 高档降采样倍率：缩到 1/2，模糊在半分辨率上跑，保留足够边缘细节。 */
        private const val HIGH_DOWNSCALE: Double = 2.0

        /** 中档降采样倍率：缩到 1/3，平衡观感与帧率。 */
        private const val MEDIUM_DOWNSCALE: Double = 3.0

        /** 低档降采样倍率：缩到 1/4，优先保帧率；模糊观感由叠色件承接。 */
        private const val LOW_DOWNSCALE: Double = 4.0

        /** 高档叠层基调不透明度：参考磨砂叠色基调 0.32，衰减前基准。 */
        private const val HIGH_BASE_OPACITY: Double = 0.32

        /** 中档叠层基调不透明度：介于高档与低档之间。 */
        private const val MEDIUM_BASE_OPACITY: Double = 0.26

        /** 低档叠层基调不透明度：降级档叠层压薄，避免糊成纯色块。 */
        private const val LOW_BASE_OPACITY: Double = 0.18

        /**
         * 固定叠层序（自下而上）：背景 → 降采样缓冲 → 模糊缓冲 → 毛玻璃叠层 → 前景；
         * 输出 layerOrder 必须与本表逐项一致，单测逐位钉死该次序。
         */
        val LAYER_ORDER: List<BlurLayerRole> = listOf(
            BlurLayerRole.BACKGROUND,
            BlurLayerRole.DOWNSCALE_BUFFER,
            BlurLayerRole.BLUR_BUFFER,
            BlurLayerRole.FROST_OVERLAY,
            BlurLayerRole.FOREGROUND,
        )

        /** 档位剖面：降采样倍率 / 基调不透明度 / tap 折半比例集中一处，函数体不散落魔法数。 */
        private data class TierProfile(
            val downscaleFactor: Double,
            val baseOpacity: Double,
            val tapHalving: Boolean,
        )

        /**
         * 档位剖面表（档位来源 W54 [RenderBudgetContract.DeviceTier]）：
         * - HIGH：1/2 降采样，基调 0.32，tap 不折半；
         * - MEDIUM：1/3 降采样，基调 0.26，tap 不折半；
         * - LOW：1/4 降采样，基调 0.18，tap 数压半；结果态标 [FrostedBlurOutcome.Downgraded]。
         */
        private val PROFILES: Map<RenderBudgetContract.DeviceTier, TierProfile> = mapOf(
            RenderBudgetContract.DeviceTier.HIGH to TierProfile(
                downscaleFactor = HIGH_DOWNSCALE,
                baseOpacity = HIGH_BASE_OPACITY,
                tapHalving = false,
            ),
            RenderBudgetContract.DeviceTier.MEDIUM to TierProfile(
                downscaleFactor = MEDIUM_DOWNSCALE,
                baseOpacity = MEDIUM_BASE_OPACITY,
                tapHalving = false,
            ),
            RenderBudgetContract.DeviceTier.LOW to TierProfile(
                downscaleFactor = LOW_DOWNSCALE,
                baseOpacity = LOW_BASE_OPACITY,
                tapHalving = true,
            ),
        )

        /**
         * 一次模糊口径求解：吃入半径 dp、密度、机型档位与 tap 预算上限，输出口径快照与采样表。
         *
         * 校验顺序：非有限闸 → 半径闸 → 密度闸 → 档位闸 → tap 上限闸 → 倍率闸；任一不合法
         * 直接返回 [FrostedBlurOutcome.InsufficientData]，不推进核形与采样表求解。
         *
         * @param radiusDp 目标模糊半径（dp），必须 > 0 且有限
         * @param density 密度换算系数（dp→px），必须 > 0 且有限
         * @param tier 机型档位；null 表示档位未知，落 InsufficientData
         * @param maxTaps 调用方给的单维 tap 数上限；须 ≥ [MIN_TAPS]，超出内核需求时按对称核收窄
         * @param downscaleOverride 外部指定降采样倍率；null 走档位表；≤0 或 <1.0 落 InsufficientData
         */
        fun plan(
            radiusDp: Double,
            density: Double,
            tier: RenderBudgetContract.DeviceTier?,
            maxTaps: Int,
            downscaleOverride: Double? = null,
        ): FrostedBlurOutcome {
            // ① 非有限值会沿半径换算 / 权重链污染整份采样表，入口即拒。
            if (!radiusDp.isFinite() || !density.isFinite() ||
                (downscaleOverride != null && !downscaleOverride.isFinite())
            ) {
                return FrostedBlurOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity），无法计算模糊口径与采样表",
                )
            }

            // ② 半径 ≤0：零半径不构成模糊核，不夹取到最小半径兜底。
            if (radiusDp <= MIN_RADIUS_DP) {
                return FrostedBlurOutcome.InsufficientData(
                    "模糊半径 $radiusDp dp ≤ 0：半径必须 > 0，不就近截断到端点",
                )
            }

            // ③ 密度 ≤0：dp 无法换算成像素，不猜默认密度兜底。
            if (density <= MIN_DENSITY) {
                return FrostedBlurOutcome.InsufficientData(
                    "dp 密度 $density ≤ 0：密度必须 > 0，无法做 dp→px 换算",
                )
            }

            // ④ 档位未知：不猜最近档位，交 W54 预算补档后重算。
            if (tier == null) {
                return FrostedBlurOutcome.InsufficientData(
                    "机型档位未知：null；不猜最近档位，交预算层补档后重算",
                )
            }

            // ⑤ tap 上限越界：低于最小对称核宽度，无法合并出合法 tap 表，拒入。
            if (maxTaps < MIN_TAPS) {
                return FrostedBlurOutcome.InsufficientData(
                    "tap 上限 $maxTaps 越界：须 ≥ $MIN_TAPS（中心 + 左右一对）",
                )
            }

            // ⑥ 外部倍率 ≤0 属规格外；0<factor<1 是放大缓冲，超出本件「先缩小再模糊」口径。
            if (downscaleOverride != null && downscaleOverride < MIN_DOWNSCALE_FACTOR) {
                return FrostedBlurOutcome.InsufficientData(
                    "降采样倍率 $downscaleOverride 非法：须 ≥ $MIN_DOWNSCALE_FACTOR" +
                        "（1.0 = 不缩小），不就近夹取到 1.0",
                )
            }

            val profile = PROFILES.getValue(tier)
            val factor = downscaleOverride ?: profile.downscaleFactor
            val radiusPx = radiusDp * density
            val shrunkenRadiusPx = radiusPx / factor

            // 换算后仍非有限（如溢出）属数据不足，不继续生成采样表。
            if (!radiusPx.isFinite() || !shrunkenRadiusPx.isFinite()) {
                return FrostedBlurOutcome.InsufficientData(
                    "半径换算后非有限：radiusDp=$radiusDp density=$density factor=$factor",
                )
            }

            val style = selectStyle(radiusPx)
            val passCount = if (style == KernelStyle.SEPARABLE_GAUSS) 2 else APPROX_PASS_COUNT
            val auxiliaryRadiusPx = if (style == KernelStyle.SEPARABLE_GAUSS) {
                shrunkenRadiusPx
            } else {
                shrunkenRadiusPx / sqrt(APPROX_PASS_COUNT.toDouble())
            }

            // ⑦ 透明度衰减：半径越参考半径越多，叠层越薄；衰减后夹回 [0, 1]，不为抬观感越界。
            val decay = opacityDecay(radiusDp)
            val overlayOpacity = (profile.baseOpacity * decay)
                .coerceIn(MIN_OVERLAY_OPACITY, MAX_OVERLAY_OPACITY)

            val spec = FrostedBlurSpec(
                radiusDp = radiusDp,
                density = density,
                radiusPx = radiusPx,
                downscaleFactor = factor,
                shrunkenRadiusPx = shrunkenRadiusPx,
                kernelStyle = style,
                passCount = passCount,
                edgePolicy = EdgePolicy.CLAMP_TO_EDGE,
                overlayBaseOpacity = profile.baseOpacity,
                overlayOpacity = overlayOpacity,
                layerOrder = LAYER_ORDER,
                auxiliaryRadiusPx = auxiliaryRadiusPx,
            )

            // ⑧ 低档降级：倍率 / 基调按剖面收窄，tap 预算折半；tap 表不随降级态携带，
            //   核形预算已写进 spec，视觉层按降级口径采样。
            if (tier == RenderBudgetContract.DeviceTier.LOW) {
                val cappedTaps = if (profile.tapHalving) {
                    min(maxTaps, max(MIN_TAPS, maxTaps / 2))
                } else {
                    maxTaps
                }
                return FrostedBlurOutcome.Downgraded(
                    spec = spec.copy(
                        kernelStyle = KernelStyle.SEPARABLE_GAUSS,
                        passCount = 2,
                        auxiliaryRadiusPx = shrunkenRadiusPx,
                    ),
                    reason = "低档降级：降采样 1/$factor，叠层基调压薄至 ${profile.baseOpacity}，" +
                        "tap 数由 $maxTaps 压半到 $cappedTaps；纯色半透明模拟归叠色另件",
                )
            }

            // ⑨ 大半径近似：单核 tap 数失控，堆叠小核；小核 σ 记在 spec.auxiliaryRadiusPx。
            if (style == KernelStyle.REPEATED_SMALL_GAUSS) {
                return FrostedBlurOutcome.Approximated(
                    spec = spec,
                    reason = "半径 $radiusPx px 超过可分离上界 $SEPARABLE_MAX_PX px，" +
                        "改 ${APPROX_PASS_COUNT} 遍小核堆叠，单小核 σ=${auxiliaryRadiusPx} px，" +
                        "等效 σ 按 σ·√${APPROX_PASS_COUNT} 合成",
                )
            }

            // ⑩ 小半径全量口径：生成完整对称 tap 表，权重归一到 1.0。
            val taps = buildTapTable(shrunkenRadiusPx, maxTaps)
            return FrostedBlurOutcome.Specified(spec = spec, taps = taps)
        }

        /**
         * 核形选择函数：按全分辨率像素半径二选一。小半径走可分离两遍高斯；大半径走多次
         * 小半径近似。〔为什么公开〕选择口径与单测都从同一函数取分界，避免两处各写一份阈值漂移。
         */
        fun selectStyle(radiusPx: Double): KernelStyle =
            if (radiusPx <= SEPARABLE_MAX_PX) KernelStyle.SEPARABLE_GAUSS
            else KernelStyle.REPEATED_SMALL_GAUSS

        /**
         * dp→px 换算：半径像素 = dp × 密度；纯乘法，入参合法性由 [plan] 闸口保证。
         * 〔为什么公开〕视觉层接线与单测都从同一口径取换算系数，不另写一份乘法漂移。
         */
        fun toPx(radiusDp: Double, density: Double): Double = radiusDp * density

        /**
         * 透明度衰减系数：归一半径 r = radiusDp / 参考半径；衰减 = 1 / (1 + 斜率·r)，
         * 半径越大衰减越多，系数落在 (0, 1]；同输入逐位相等。
         */
        fun opacityDecay(radiusDp: Double): Double {
            val normalized = radiusDp / REFERENCE_RADIUS_DP
            return 1.0 / (1.0 + OPACITY_DECAY_SLOPE * normalized)
        }

        /**
         * 生成对称一维 tap 表：中心 0，左右各 k 个；偏移按缓冲层 σ 均分为亚像素步长，
         * 权重取高斯分布后归一到和为 1.0。tap 总数为奇数且不超过 [maxTaps]。
         */
        fun buildTapTable(sigmaPx: Double, maxTaps: Int): List<BlurTap> {
            val requestedHalf = floor((maxTaps - 1) / 2.0).toInt()
            val half = if (requestedHalf < 1) 1 else requestedHalf
            val step = if (half > 0 && sigmaPx > 0.0) sigmaPx / half else 1.0

            val raw = (-half..half).map { i ->
                val offset = i * step
                val weight = gaussianWeight(offset, sigmaPx)
                BlurTap(offsetPx = offset, weight = weight)
            }
            val sum = raw.sumOf { it.weight }
            return raw.map { tap ->
                tap.copy(weight = tap.weight / sum)
            }
        }

        /** 一维高斯权重：w = exp(−x² / 2σ²)；σ ≤0 时退化为中心单点权重 1。 */
        private fun gaussianWeight(offsetPx: Double, sigmaPx: Double): Double {
            if (sigmaPx <= 0.0) return if (offsetPx == 0.0) 1.0 else 0.0
            val z = offsetPx / sigmaPx
            return exp(-(z * z) / 2.0)
        }
    }
}

/**
 * 磨砂模糊口径纯函数门面（归功能侧）：规则收口在 [FrostedBlurSpecContract.Contract]，
 * 本对象只做转发；实现体内一律用全限定名 [FrostedBlurSpecContract.FrostedBlurOutcome]。
 */
object FrostedBlurSpecResolver : FrostedBlurSpecContract {

    /** 求解门面：委托 [FrostedBlurSpecContract.Contract.plan]，纯函数无附加状态。 */
    fun plan(
        radiusDp: Double,
        density: Double,
        tier: RenderBudgetContract.DeviceTier?,
        maxTaps: Int,
        downscaleOverride: Double? = null,
    ): FrostedBlurSpecContract.FrostedBlurOutcome =
        FrostedBlurSpecContract.Contract.plan(
            radiusDp,
            density,
            tier,
            maxTaps,
            downscaleOverride,
        )
}
