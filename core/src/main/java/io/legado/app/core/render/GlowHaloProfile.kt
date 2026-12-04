package io.legado.app.core.render

import kotlin.math.exp
import kotlin.math.min
import io.legado.app.core.render.GlowHaloProfileContract.GlowDistanceTier

/**
 * 暖金辉光扩散剖面契约（功能侧冻结项，规则收口在 core，纯 JVM 无绘制）。
 *
 * 〔干什么〕给定光源半径、基色（ARGB 长整型）与强度，推演若干同心辉光层：每层半径按
 * 固定倍率外扩、强度按高斯衰减近似公式逐层收窄、色温随层外扩向暖金端偏移；按亮度阈
 * 裁掉贡献低于阈值的尾层；缩放档（近 / 中 / 远）决定层数上限与是否合并相邻层。输出层表
 * （半径 / 强度 / 色值 / 是否合并）与总能量占比。不着色、不上屏、不分配绘制对象；
 * Compose / Canvas 着色、模糊缓冲与帧采集归视觉层另单，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔高斯衰减依据〕强度衰减取一维高斯分布 g(x)=exp(−x²/(2σ²))（正态概率密度去掉归一化
 * 常数；几何意义：距光源越远亮度按钟形曲线回落）。本件以层序号 i 作为归一化径向坐标
 * x=i，σ 取 [Contract.GAUSSIAN_SIGMA]；不引图形库，exp 取自 kotlin.math，公式自实现。
 *
 * 〔分工·冻结〕
 * - W154 [MetalSheenProfile] 管金属表面反光（菲涅尔边缘增亮、各向异性高光椭圆、基色 /
 *   环境混合）；本件不算镜面高光、不算反射对齐度，只给光源向外晕开的同心层参数。金属面
 *   怎么亮归 W154，光晕怎么摊开归本件。
 * - W127 [InkBurstParticles] 管墨点群运动轨迹（初速成簇、阻尼积分、落地渍点）；本件不产
 *   粒子轨迹、不派生飞行浓度，只出静态同心层的半径与衰减。墨点怎么飞归 W127，光晕怎么
 *   铺开归本件。
 * - W137 [FrostedBlurSpec] 管毛玻璃模糊（降采样倍率、核形取舍、tap 权重表、叠层不透明
 *   度衰减）；本件不出模糊核、不排 tap 表，只给辉光层本身的几何 / 强度 / 色温参数。背景
 *   被糊到什么程度归 W137，辉光外晕到哪一层归本件。
 * - 上屏合成（叠层序、混合模式、缓冲分配、着色器接线）归 W96 [MaterialComposite] 及
 *   视觉层另单；本件只算层参数与衰减数值，不决定谁压在谁上面。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）落 [GlowHaloOutcome.InsufficientData]；
 * 半径 ≤0、强度越界、色通道非法、层数上限 ≤0、缩放档未知、亮度阈越界落
 * [GlowHaloOutcome.Degraded]，带可读理由；不猜默认值、不就近截断到端点、不抛运行时异常。
 * 本契约纯：不读时钟、不读平台状态、不持有可变池、不分配绘制对象；同输入两次求解逐项
 * 相等。
 */
interface GlowHaloProfileContract {

    /**
     * 缩放档位：近 / 中 / 远三档决定层数上限与是否合并相邻层。
     * 〔为什么三档分立〕近距离辉光贴在元素边缘，层次要细、不能合并；远距离辉光铺得宽，
     * 相邻细层在低分辨率上分辨不出，合并省遍历与合批成本；合并成单一「距离」会把近距
     * 细辉光错并成一整块、或把远距宽辉光拆成过密细层。
     */
    enum class GlowDistanceTier {
        /** 近档：贴元素边缘，保留全部细层，层数上限最高，不做相邻合并。 */
        NEAR,

        /** 中档：平衡层次与遍历成本，层数上限居中，不做相邻合并。 */
        MID,

        /** 远档：宽幅外晕，层数上限最低，相邻层两两合并压低合批图元数。 */
        FAR,
    }

    /**
     * 单个同心辉光层只读快照（不可变纯数据，不绑定平台绘制类型）。
     *
     * @param index 层序号；0 为贴光源的核心层，序号越大越靠外
     * @param radius 该层半径（坐标单位，接线层约定 dp / px 口径，内核不解释单位）；
     *   核心层半径等于光源半径，向外按固定倍率逐级外扩
     * @param intensity 该层强度，闭区间 [0, 1]；核心层为入口强度，向外按高斯衰减收窄
     * @param argb 该层色值；32 位 ARGB 长整型 0xAARRGGBB，通道在入口闸已校验合法
     * @param merged 是否由相邻两层合并而来；近 / 中档恒为 false，远档合并层标 true
     */
    data class GlowLayer(
        val index: Int,
        val radius: Double,
        val intensity: Double,
        val argb: Long,
        val merged: Boolean,
    )

    /**
     * 辉光剖面求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。
     * [Radiated] 求解成功且未做相邻合并；[Merged] 远档相邻层已合并；
     * [Degraded] 规格外输入；[InsufficientData] 非有限值或信息量不足。
     */
    sealed interface GlowHaloOutcome {

        /**
         * 求解成功：近 / 中档口径，层表完整未合并；[layers] 为同心层只读表，
         * [energy] 为保留层总能量占生成层总能量的比例，闭区间 [0, 1]。
         */
        data class Radiated(
            val layers: List<GlowLayer>,
            val energy: Double,
        ) : GlowHaloOutcome

        /**
         * 远档合并态：相邻层已两两合并压低合批图元数；[layers] 内合并层 [GlowLayer.merged]
         * 标 true，[reason] 留痕合并口径与被并层数；上层不得把合并层按原始细层解释。
         */
        data class Merged(
            val layers: List<GlowLayer>,
            val reason: String,
        ) : GlowHaloOutcome

        /**
         * 不可受理 / 降级态：半径 ≤0、强度越界、色通道非法、层数上限 ≤0、缩放档未知、
         * 亮度阈越界；[layers] 为拒绝情形下的空占位，[reason] 带数值与处置方向，
         * 不猜默认参数、不就近截断到端点。
         */
        data class Degraded(
            val layers: List<GlowLayer>,
            val reason: String,
        ) : GlowHaloOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity，无法参与高斯衰减与色值推演；[reason] 说明
         * 缺哪一项，core 不抛运行时异常、不按默认值兜底。
         */
        data class InsufficientData(val reason: String) : GlowHaloOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 光源半径合法下界：0 半径不构成光晕，属规格外输入，入口闸拒入。 */
        const val MIN_SOURCE_RADIUS: Double = 0.0

        /** 强度合法区间下界：0.0 表示无辉光；负值无物理意义，落 Degraded。 */
        const val MIN_INTENSITY: Double = 0.0

        /** 强度合法区间上界：1.0 为满强度；高于 1 超出强度口径，落 Degraded。 */
        const val MAX_INTENSITY: Double = 1.0

        /** 亮度阈合法区间下界：0.0 表示不裁尾层；负值无物理意义，落 Degraded。 */
        const val MIN_BRIGHTNESS_THRESHOLD: Double = 0.0

        /** 亮度阈合法区间上界：1.0 表示只留核心层；高于 1 裁无可裁，落 Degraded。 */
        const val MAX_BRIGHTNESS_THRESHOLD: Double = 1.0

        /** ARGB 色值合法上界：32 位无符号全满 0xFFFFFFFF；超出即通道位非法。 */
        const val MAX_ARGB: Long = 0xFFFFFFFFL

        /** 单通道位数掩码：取 R / G / B / A 各 8 位。 */
        const val CHANNEL_MASK: Long = 0xFFL

        /** 半径外扩倍率：后一层半径 = 前一层半径 × 本倍率；固定倍率保证层间几何等差对数。 */
        const val RADIUS_EXPANSION: Double = 1.6

        /** 高斯 σ：以层序号为归一化径向坐标时的标准差；σ 越小衰减越快、尾层越早裁掉。 */
        const val GAUSSIAN_SIGMA: Double = 1.15

        /** 近档层数上限：贴边缘细辉光，层次最细，不合并。 */
        const val NEAR_MAX_LAYERS: Int = 8

        /** 中档层数上限：平衡层次与遍历成本。 */
        const val MID_MAX_LAYERS: Int = 5

        /** 远档层数上限：宽幅外晕，层最疏，相邻层两两合并。 */
        const val FAR_MAX_LAYERS: Int = 3

        /** 暖金目标红通道：最外层向此值混合，R 通道抬升偏暖。 */
        private const val WARM_TARGET_RED: Int = 255

        /** 暖金目标绿通道：暖金中间调，略高于基色绿通道。 */
        private const val WARM_TARGET_GREEN: Int = 205

        /** 暖金目标蓝通道：冷色压低，越外层越去蓝偏金。 */
        private const val WARM_TARGET_BLUE: Int = 110

        /** 最外层向暖目标混合的最大比例；内层基色保留为主，只向外逐层偏暖。 */
        private const val WARM_SHIFT_MAX: Double = 0.85

        /** 档位剖面：层数上限与是否相邻合并集中一处，函数体不散落魔法数。 */
        private data class TierProfile(
            val maxLayers: Int,
            val mergeAdjacent: Boolean,
        )

        /**
         * 档位剖面表（近 / 中 / 远）：
         * - NEAR：上限 8 层，保留全层不合并；
         * - MID：上限 5 层，不合并；
         * - FAR：上限 3 层，相邻层两两合并。
         */
        private val PROFILES: Map<GlowDistanceTier, TierProfile> = mapOf(
            GlowDistanceTier.NEAR to TierProfile(NEAR_MAX_LAYERS, mergeAdjacent = false),
            GlowDistanceTier.MID to TierProfile(MID_MAX_LAYERS, mergeAdjacent = false),
            GlowDistanceTier.FAR to TierProfile(FAR_MAX_LAYERS, mergeAdjacent = true),
        )

        /**
         * 一次辉光剖面求解：吃入光源半径、基色 ARGB、强度、缩放档、层数上限与亮度阈，
         * 输出同心层表与总能量占比。
         *
         * 校验顺序：非有限闸 → 半径闸 → 强度闸 → 色值闸 → 层数上限闸 → 档位闸 → 亮度阈闸；
         * 任一不合法直接返回对应边界态，不推进层表推演。
         *
         * @param sourceRadius 光源半径（坐标单位），必须 > 0 且有限
         * @param baseColor 基色 ARGB 长整型 0xAARRGGBB；通道须落在 0..255，非法落 Degraded
         * @param intensity 辉光强度，闭区间 [0, 1]；越界落 Degraded
         * @param tier 缩放档位；null 表示档位未知，落 Degraded
         * @param maxLayers 调用方给的层数上限；须 > 0，最终层数再与档位上限取小
         * @param brightnessThreshold 亮度阈：层衰减后相对峰值低于此值的尾层裁掉；
         *   闭区间 [0, 1]，越界落 Degraded
         */
        fun profile(
            sourceRadius: Double,
            baseColor: Long,
            intensity: Double,
            tier: GlowDistanceTier?,
            maxLayers: Int,
            brightnessThreshold: Double,
        ): GlowHaloOutcome {
            // ① 非有限闸：NaN / ±Infinity 会沿高斯衰减 / 半径外扩链污染整份层表，先于一切数值比较拦截。
            if (!sourceRadius.isFinite() || !intensity.isFinite() ||
                !brightnessThreshold.isFinite()
            ) {
                return GlowHaloOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：半径 $sourceRadius 强度 $intensity " +
                        "亮度阈 $brightnessThreshold；须上层补有效数值后重算",
                )
            }

            // ② 半径 ≤0：零半径不构成光晕，不夹取到最小半径兜底。
            if (sourceRadius <= MIN_SOURCE_RADIUS) {
                return GlowHaloOutcome.Degraded(
                    layers = emptyList(),
                    reason = "光源半径 $sourceRadius ≤ 0：半径必须 > 0，不就近截断到端点",
                )
            }

            // ③ 强度越界：强度是层亮度尺度，负值反向发光、超 1 超出亮度口径，不夹取。
            if (intensity < MIN_INTENSITY || intensity > MAX_INTENSITY) {
                return GlowHaloOutcome.Degraded(
                    layers = emptyList(),
                    reason = "强度 $intensity 越界：须 ∈ [${MIN_INTENSITY}, ${MAX_INTENSITY}]；" +
                        "负值 / 超 1 超出辉光口径，不就近截断到端点",
                )
            }

            // ④ 色值闸：长整型须落在 32 位 ARGB 区间内，解出的四个通道各 ∈ [0, 255]。
            if (baseColor < 0L || baseColor > MAX_ARGB) {
                return GlowHaloOutcome.Degraded(
                    layers = emptyList(),
                    reason = "基色 $baseColor 非法：须为 32 位 ARGB 长整型 ∈ [0, ${MAX_ARGB}]；" +
                        "负值 / 超 32 位属通道位溢出，不夹取",
                )
            }
            val alpha = channel(baseColor, ALPHA_SHIFT)
            val red = channel(baseColor, RED_SHIFT)
            val green = channel(baseColor, GREEN_SHIFT)
            val blue = channel(baseColor, BLUE_SHIFT)
            if (alpha !in 0..CHANNEL_MASK.toInt() || red !in 0..CHANNEL_MASK.toInt() ||
                green !in 0..CHANNEL_MASK.toInt() || blue !in 0..CHANNEL_MASK.toInt()
            ) {
                return GlowHaloOutcome.Degraded(
                    layers = emptyList(),
                    reason = "色通道非法：A=$alpha R=$red G=$green B=$blue；" +
                        "各通道须 ∈ [0, 255]",
                )
            }

            // ⑤ 层数上限 ≤0：没有可生成的层，不凭空补一层充数。
            if (maxLayers <= 0) {
                return GlowHaloOutcome.Degraded(
                    layers = emptyList(),
                    reason = "层数上限 $maxLayers ≤ 0：上限必须 > 0，不就近夹到 1",
                )
            }

            // ⑥ 档位未知：不猜近 / 中 / 远最近档，交预算层补档后重算。
            if (tier == null) {
                return GlowHaloOutcome.Degraded(
                    layers = emptyList(),
                    reason = "缩放档未知：null；不猜最近档位，交预算层补档后重算",
                )
            }

            // ⑦ 亮度阈越界：负值无裁剪意义，超 1 连核心层都会被误裁，不夹取。
            if (brightnessThreshold < MIN_BRIGHTNESS_THRESHOLD ||
                brightnessThreshold > MAX_BRIGHTNESS_THRESHOLD
            ) {
                return GlowHaloOutcome.Degraded(
                    layers = emptyList(),
                    reason = "亮度阈 $brightnessThreshold 越界：须 ∈ " +
                        "[${MIN_BRIGHTNESS_THRESHOLD}, ${MAX_BRIGHTNESS_THRESHOLD}]；" +
                        "不就近夹取到端点",
                )
            }

            val profile = PROFILES.getValue(tier)
            val layerCap = min(maxLayers, profile.maxLayers)

            val raw = buildRawLayers(
                sourceRadius = sourceRadius,
                intensity = intensity,
                baseColor = baseColor,
                alpha = alpha,
                red = red,
                green = green,
                blue = blue,
                layerCap = layerCap,
                threshold = brightnessThreshold,
            )

            // ⑧ 总能量占比：保留层强度和 / 生成层强度和；生成和为 0（强度 0）时占比记 0，不除零。
            val rawTotal = raw.sumOf { it.intensity }
            val peakIntensity = raw.firstOrNull()?.intensity ?: 0.0
            val kept = cutTail(raw, brightnessThreshold, peakIntensity)
            val keptTotal = kept.sumOf { it.intensity }
            val energy = if (rawTotal > 0.0) keptTotal / rawTotal else 0.0
            val energyShare = energy.coerceIn(MIN_INTENSITY, MAX_INTENSITY)

            // ⑨ 远档相邻层两两合并；近 / 中档原样回传，合并标志恒 false。
            if (profile.mergeAdjacent) {
                val merged = mergeAdjacent(kept)
                return GlowHaloOutcome.Merged(
                    layers = merged,
                    reason = "远档合并：相邻两层两两加权合并，${kept.size} 层压到 ${merged.size} 层；" +
                        "半径 / 强度 / 色值按层内强度加权，合并层 merged=true",
                )
            }
            return GlowHaloOutcome.Radiated(layers = kept, energy = energyShare)
        }

        /**
         * 生成原始同心层表：核心层半径 = 光源半径，向外逐层 ×[RADIUS_EXPANSION]；
         * 强度 = 入口强度 × 高斯权重 g(i)；色值按层序号向暖金目标偏移。生成到层数上限或
         * 高斯权重跌破亮度阈即停（尾层裁剪在 [cutTail] 收口，本函数只产未裁原始序列）。
         */
        private fun buildRawLayers(
            sourceRadius: Double,
            intensity: Double,
            baseColor: Long,
            alpha: Int,
            red: Int,
            green: Int,
            blue: Int,
            layerCap: Int,
            threshold: Double,
        ): List<GlowLayer> {
            val layers = ArrayList<GlowLayer>(layerCap)
            var radius = sourceRadius
            var i = 0
            while (i < layerCap) {
                val weight = gaussianWeight(i)
                // 权重已低于亮度阈：再向外只有更弱的尾层，直接停止生成，不补空层。
                if (weight < threshold && i > 0) break
                val layerIntensity = (intensity * weight)
                    .coerceIn(MIN_INTENSITY, MAX_INTENSITY)
                val warmRatio = warmShiftRatio(i, layerCap)
                val layerColor = shiftWarm(alpha, red, green, blue, warmRatio)
                layers.add(
                    GlowLayer(
                        index = i,
                        radius = radius,
                        intensity = layerIntensity,
                        argb = layerColor,
                        merged = false,
                    ),
                )
                radius *= RADIUS_EXPANSION
                i += 1
            }
            return layers
        }

        /**
         * 尾层裁剪：保留相对核心峰值贡献 ≥ 亮度阈的层；高斯单调衰减，从外向内遇到首个
         * 达标层即止。阈值是相对峰值的比例，不随入口强度高低漂移。
         */
        private fun cutTail(
            raw: List<GlowLayer>,
            threshold: Double,
            peakIntensity: Double,
        ): List<GlowLayer> {
            if (raw.isEmpty()) return raw
            var keep = raw.size
            while (keep > 1) {
                val tail = raw[keep - 1]
                val contribution = if (peakIntensity > 0.0) tail.intensity / peakIntensity else 0.0
                if (contribution < threshold) keep -= 1 else break
            }
            return raw.subList(0, keep).toList()
        }

        /**
         * 相邻层两两合并：(0,1) 并为一层、(2,3) 并为一层，奇数尾层单独保留；
         * 半径 / 色值按两层强度加权平均，强度取两层之和夹回 [0,1]；合并层 merged=true。
         */
        private fun mergeAdjacent(layers: List<GlowLayer>): List<GlowLayer> {
            if (layers.size <= 1) return layers
            val merged = ArrayList<GlowLayer>((layers.size + 1) / 2)
            var anchor = 0
            while (anchor < layers.size) {
                val a = layers[anchor]
                val b = layers.getOrNull(anchor + 1)
                if (b == null) {
                    merged.add(a)
                } else {
                    val weightSum = a.intensity + b.intensity
                    val radius = weightedAverage(a.radius, b.radius, a.intensity, b.intensity, weightSum)
                    val intensity = min(MAX_INTENSITY, a.intensity + b.intensity)
                    val argb = mixColor(a.argb, b.argb, a.intensity, b.intensity, weightSum)
                    merged.add(
                        GlowLayer(
                            index = anchor / 2,
                            radius = radius,
                            intensity = intensity,
                            argb = argb,
                            merged = true,
                        ),
                    )
                }
                anchor += 2
            }
            return merged
        }

        /** 加权平均：权重和为 0 时回退算术平均，避免除零产生 NaN。 */
        private fun weightedAverage(
            va: Double,
            vb: Double,
            wa: Double,
            wb: Double,
            weightSum: Double,
        ): Double {
            if (weightSum <= 0.0) return (va + vb) / 2.0
            return (va * wa + vb * wb) / weightSum
        }

        /** 两层色值按强度加权混合；权重和为 0 时取 a 层色值，通道夹回 0..255。 */
        private fun mixColor(
            colorA: Long,
            colorB: Long,
            wa: Double,
            wb: Double,
            weightSum: Double,
        ): Long {
            if (weightSum <= 0.0) return colorA
            val alpha = mixChannel(colorA, colorB, ALPHA_SHIFT, wa, wb, weightSum)
            val red = mixChannel(colorA, colorB, RED_SHIFT, wa, wb, weightSum)
            val green = mixChannel(colorA, colorB, GREEN_SHIFT, wa, wb, weightSum)
            val blue = mixChannel(colorA, colorB, BLUE_SHIFT, wa, wb, weightSum)
            return packArgb(alpha, red, green, blue)
        }

        /** 单通道加权混合：解出两侧 8 位通道按权重求均，四舍五入夹回 0..255。 */
        private fun mixChannel(
            colorA: Long,
            colorB: Long,
            shift: Int,
            wa: Double,
            wb: Double,
            weightSum: Double,
        ): Int {
            val ca = (colorA ushr shift and CHANNEL_MASK).toDouble()
            val cb = (colorB ushr shift and CHANNEL_MASK).toDouble()
            val mixed = (ca * wa + cb * wb) / weightSum
            return mixed.coerceIn(0.0, 255.0).toInt()
        }

        /** 高斯权重：w(i)=exp(−i²/(2σ²))；σ ≤0 时退化为核心层权重 1，外层 0。 */
        private fun gaussianWeight(layerIndex: Int): Double {
            if (GAUSSIAN_SIGMA <= 0.0) return if (layerIndex == 0) 1.0 else 0.0
            val z = layerIndex / GAUSSIAN_SIGMA
            return exp(-(z * z) / 2.0)
        }

        /** 暖色偏移比例：最外层达 [WARM_SHIFT_MAX]，内层按序号线性递增；单一层时比例取 0。 */
        private fun warmShiftRatio(layerIndex: Int, layerCap: Int): Double {
            if (layerCap <= 1) return 0.0
            return WARM_SHIFT_MAX * (layerIndex.toDouble() / (layerCap - 1).toDouble())
        }

        /** 向暖金目标混合：各通道 = 基色 + (目标 − 基色) × 比例；alpha 保留基色不偏暖。 */
        private fun shiftWarm(
            alpha: Int,
            red: Int,
            green: Int,
            blue: Int,
            ratio: Double,
        ): Long {
            val r = mixToward(red, WARM_TARGET_RED, ratio)
            val g = mixToward(green, WARM_TARGET_GREEN, ratio)
            val b = mixToward(blue, WARM_TARGET_BLUE, ratio)
            return packArgb(alpha, r, g, b)
        }

        /** 单通道朝目标色线性插值，结果夹回 0..255。 */
        private fun mixToward(from: Int, target: Int, ratio: Double): Int {
            val clamped = ratio.coerceIn(MIN_INTENSITY, MAX_INTENSITY)
            val value = from + (target - from) * clamped
            return value.coerceIn(0.0, 255.0).toInt()
        }

        /** 解 ARGB 指定位移上的 8 位通道。 */
        private fun channel(color: Long, shift: Int): Int =
            (color ushr shift and CHANNEL_MASK).toInt()

        /** 打包 32 位 ARGB 长整型；通道已由调用方夹回 0..255。 */
        private fun packArgb(alpha: Int, red: Int, green: Int, blue: Int): Long =
            (alpha.toLong() shl ALPHA_SHIFT) or
                (red.toLong() shl RED_SHIFT) or
                (green.toLong() shl GREEN_SHIFT) or
                blue.toLong()

        private const val ALPHA_SHIFT: Int = 24
        private const val RED_SHIFT: Int = 16
        private const val GREEN_SHIFT: Int = 8
        private const val BLUE_SHIFT: Int = 0
    }
}

/**
 * 暖金辉光剖面纯函数门面（归功能侧）：规则全部收口在
 * [GlowHaloProfileContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [GlowHaloProfileContract.GlowHaloOutcome]，不裸写嵌套类型。
 */
object GlowHaloProfile : GlowHaloProfileContract {

    /** 求解门面：委托 [GlowHaloProfileContract.Contract.profile]，纯函数无附加状态。 */
    fun profile(
        sourceRadius: Double,
        baseColor: Long,
        intensity: Double,
        tier: GlowHaloProfileContract.GlowDistanceTier?,
        maxLayers: Int,
        brightnessThreshold: Double,
    ): GlowHaloProfileContract.GlowHaloOutcome =
        GlowHaloProfileContract.Contract.profile(
            sourceRadius,
            baseColor,
            intensity,
            tier,
            maxLayers,
            brightnessThreshold,
        )
}
