package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.min

/**
 * 墨迹晕染参数内核（纯 JVM，零视觉依赖）。
 *
 * 〔干什么〕给定一段笔画的行笔速度、压感、落 / 行 / 收相位，叠加纸面吸墨系数与粗糙度，
 * 推出该段的墨量档位、边缘扩散半径、确定性不规则抖动点列与湿边加深带参数；只出数值与
 * 只读快照，不做 Canvas 着色、离屏缓冲、粒子铺排（实际着色器与离屏渲染另单）。
 *
 * 〔与 W39 / W45 的分工〕
 * - [InkStrokeProfile]（W39 墨线笔锋）管**笔画形态**：笔宽剖面、转折顿笔、起收笔出锋、
 *   法向与折线几何；它回答「这笔写成什么形状」。本件管**墨在纸上的渗化结果**：墨量多少、
 *   边缘往纤维里扩多远、毛边抖动与湿边加深；不回写笔宽，不改 W39 的几何剖面。
 * - [SilkTextureContract]（W45 绢帛底纹）管**纸 / 绢底纹平铺**：织物噪点层、墨渍散布、
 *   透光增益；它回答「底子是什么纹理」。本件管**落笔之后墨色自身的晕开**，只引用吸墨系数 /
 *   粗糙度两个标量，不生成底纹平铺列表，不叠光照。
 *
 * 〔确定性口径〕抖动点列由堆内 xorshift32 种子序列派生，同入参（含同种子）逐点复现；
 * 不读时钟、不接平台随机源。core 侧不 import `android.*` 与 `io.legado.app.ui.*`。
 *
 * 〔边界口径·禁 null 兜底〕速度 ≤0、压感越界、吸墨系数 ≤0、扩散半径上限为负、抖动序列
 * 长度 0、粗糙度越界 → [InkBleedResult.Unsupported]；NaN / ±Infinity →
 * [InkBleedResult.InsufficientData]；墨量低于干透阈值 → [InkBleedResult.Dried]（湿边带
 * 归零，剖面仍如实回显）；正常推演 → [InkBleedResult.Bled]。不静默夹取到默认值、不裸抛。
 */
object InkBleedProfile {

    /**
     * 推演一段笔画的晕染参数。
     *
     * @param input 笔画输入：速度（坐标单位 / 秒，必须 > 0）、压感（null 表示无压感笔，
     *   走速度反推模型；非 null 必须落在 [0,1]）、落 / 行 / 收相位。
     * @param seed 抖动种子；同种子两次推演抖动点列逐项相等，异种子发散。
     * @param config 吸墨系数 / 粗糙度 / 半径上限 / 抖动采样数等阈值集中配置。
     */
    fun bleed(
        input: BleedStrokeInput,
        seed: Long,
        config: InkBleedProfileConfig = InkBleedProfileConfig.Default,
    ): InkBleedResult {
        // ① 非有限值会沿墨量 / 半径 / 抖动链污染整段推演，入口即记数据不足，不做数值兜底。
        if (!input.speed.isFinite() ||
            (input.pressure != null && !input.pressure.isFinite()) ||
            !config.absorbency.isFinite() || !config.roughness.isFinite() ||
            !config.maxDiffusionRadius.isFinite()
        ) {
            return InkBleedResult.InsufficientData(
                reason = InkBleedInsufficientReason.NON_FINITE_INPUT,
                detail = "输入含 NaN / ±Infinity，无法推演晕染参数",
            )
        }

        // ② 速度 ≤0： stationary 触点无行笔流量可言，墨量模型分母虽可绕开，但物理上不构成
        //    一段笔画，显式拒入而不是按零速度静默算出一团浓墨。
        if (input.speed <= 0.0) {
            return InkBleedResult.Unsupported(
                reason = InkBleedRejectionReason.SPEED_NON_POSITIVE,
                detail = "行笔速度非正：${input.speed}，速度必须 > 0",
            )
        }

        // ③ 压感越界：压感语义闭区间 [0,1]，越界属于输入错误；不就近夹取，交上层补值重算。
        if (input.pressure != null && (input.pressure < 0.0 || input.pressure > 1.0)) {
            return InkBleedResult.Unsupported(
                reason = InkBleedRejectionReason.PRESSURE_OUT_OF_RANGE,
                detail = "压感越界：${input.pressure}，合法区间 [0,1]",
            )
        }

        // ④ 吸墨系数 ≤0：纤维不吸墨则扩散半径无正尺度，纸纹口径错误，拒入。
        if (config.absorbency <= 0.0) {
            return InkBleedResult.Unsupported(
                reason = InkBleedRejectionReason.ABSORBENCY_NON_POSITIVE,
                detail = "吸墨系数非正：${config.absorbency}，必须 > 0",
            )
        }

        // ⑤ 粗糙度越界：粗糙度是归一化档位 ∈ [0,1]，越界说明上层档位映射出错，不夹取。
        if (config.roughness < 0.0 || config.roughness > 1.0) {
            return InkBleedResult.Unsupported(
                reason = InkBleedRejectionReason.ROUGHNESS_OUT_OF_RANGE,
                detail = "粗糙度越界：${config.roughness}，合法区间 [0,1]",
            )
        }

        // ⑥ 扩散半径上限为负：上限是半径的天花板，负天花板语义不成立，拒入；0 表示禁止外扩，合法。
        if (config.maxDiffusionRadius < 0.0) {
            return InkBleedResult.Unsupported(
                reason = InkBleedRejectionReason.MAX_RADIUS_NEGATIVE,
                detail = "扩散半径上限为负：${config.maxDiffusionRadius}，上限必须 ≥ 0",
            )
        }

        // ⑦ 抖动序列长度 0：边缘毛刺列是空列，上层无从摆放，属于配置错误，显式拒入。
        if (config.jitterSampleCount <= 0) {
            return InkBleedResult.Unsupported(
                reason = InkBleedRejectionReason.JITTER_COUNT_NON_POSITIVE,
                detail = "抖动采样数非正：${config.jitterSampleCount}，必须 ≥ 1",
            )
        }

        // ⑧ 墨量推演：有压感走压感主项 + 速度反推副项；无压感纯走速度反向档位。
        //    速度越快留墨越少，速度越慢留墨越多（与 W39 速度收窄同口径，scale 取同一系数）。
        val speedTerm = 1.0 / (1.0 + input.speed * config.inkSpeedScale)
        val inkAmount = when (input.pressure) {
            null -> speedTerm
            else -> (input.pressure!! * config.pressureInkWeight +
                speedTerm * config.speedInkWeight).coerceIn(0.0, 1.0)
        }

        // ⑨ 相位扩散档：落笔墨汁先落纸、渗开略多；行笔中段持平；收笔墨汁将尽、晕开最少。
        val spreadRatio = spreadFactor(input.phase)
        // ⑩ 扩散半径：基准半径 × 吸墨系数 × 墨量 × 相位档 × 粗糙纤维松胀系数，再压到上限。
        val roughnessLoosen = 1.0 + config.roughness * config.roughnessLoosenRatio
        val rawRadius = config.baseRadius * config.absorbency * inkAmount *
            spreadRatio * roughnessLoosen
        val diffusionRadius = min(rawRadius, config.maxDiffusionRadius)
        // ⑪ 抖动点列：角度与径向偏移全部走种子序列；径向振幅随粗糙度放大，粗纸毛边更碎。
        val jitterPoints = generateJitter(seed, config, diffusionRadius)
        // ⑫ 干透判定：墨量低于阈值说明墨已被纤维吃透，湿边加深带不再成立，走 Dried 态；
        //    剖面与抖动列仍如实回显，便于上层按干墨口径描边，不静默抹掉整段。
        if (inkAmount < config.dryInkThreshold) {
            val profile = InkBleedProfileSnapshot(
                inkAmount = inkAmount,
                diffusionRadius = diffusionRadius,
                jitterPoints = jitterPoints,
                wetEdgeBand = WetEdgeBand(width = 0.0, concentration = 0.0),
                phase = input.phase,
                absorbency = config.absorbency,
                roughness = config.roughness,
                spreadRatio = spreadRatio,
            )
            return InkBleedResult.Dried(profile = profile, reason = DriedReason.LOW_INK_AMOUNT)
        }
        // ⑬ 湿边加深带：宽度随扩散半径给比例，浓度随墨量给基调；两者夹在非负区间内。
        val wetBand = WetEdgeBand(
            width = (diffusionRadius * config.wetWidthRatio).coerceAtLeast(0.0),
            concentration = (inkAmount * config.wetConcentrationBase).coerceIn(0.0, 1.0),
        )
        val profile = InkBleedProfileSnapshot(
            inkAmount = inkAmount,
            diffusionRadius = diffusionRadius,
            jitterPoints = jitterPoints,
            wetEdgeBand = wetBand,
            phase = input.phase,
            absorbency = config.absorbency,
            roughness = config.roughness,
            spreadRatio = spreadRatio,
        )
        val samples = jitterPoints.mapIndexed { index, point ->
            BleedSample(
                index = index,
                inkAmount = inkAmount,
                diffusionRadius = diffusionRadius,
                spreadRatio = spreadRatio,
                radialRatio = point.radialRatio,
            )
        }
        return InkBleedResult.Bled(profile = profile, samples = samples)
    }

    /** 相位扩散档：落笔 > 中段 > 收笔；档位集中一处，函数体不散落魔法数。 */
    private fun spreadFactor(phase: StrokePhase): Double = when (phase) {
        StrokePhase.ONSET -> PHASE_ONSET_SPREAD
        StrokePhase.MIDDLE -> PHASE_MIDDLE_SPREAD
        StrokePhase.RETRACT -> PHASE_RETRACT_SPREAD
    }

    /**
     * 确定性抖动点列：每个采样点给一个边缘方位角与径向偏移比例；径向偏移 ∈ [-1,1]，
     * 振幅 = 毛刺基准振幅 × 粗糙度。同种子序列逐项一致，不引用平台随机源。
     */
    private fun generateJitter(
        seed: Long,
        config: InkBleedProfileConfig,
        radius: Double,
    ): List<BleedJitterPoint> {
        val rng = DeterministicRng(seed)
        val out = ArrayList<BleedJitterPoint>(config.jitterSampleCount)
        val amplitude = config.roughnessBurrAmplitude * config.roughness
        repeat(config.jitterSampleCount) {
            val angle = rng.nextUnit() * TWO_PI
            val radial = (rng.nextUnit() * 2.0 - 1.0) * amplitude
            out.add(
                BleedJitterPoint(
                    angleRadians = angle,
                    radialRatio = radial,
                    roughnessRatio = config.roughness,
                    edgeRadius = radius * (1.0 + radial),
                )
            )
        }
        return out
    }

    /** 确定性 xorshift32 序列；只要求序列确定可复现，不要求密码学强度（同 W39 口径）。 */
    private class DeterministicRng(seed: Long) {
        private var state: Long = seed and RNG_STATE_MASK

        fun nextUnit(): Double {
            var s = state
            s = s xor (s shl 13)
            s = s xor (s ushr 17)
            s = s xor (s shl 5)
            s = s and RNG_STATE_MASK
            // 状态撞到 0 会永久卡死，复位到非零初态，保证序列永远可推进。
            if (s == 0L) s = RNG_RESET_NONZERO
            state = s
            return s.toDouble() / (RNG_STATE_MASK.toDouble() + 1.0)
        }
    }

    private companion object {
        /** 两轮圆周角；抖动方位角满圈铺，不绑真实笔刷方向。 */
        const val TWO_PI: Double = 2.0 * PI
        /** 落笔扩散档：墨汁刚落纸，纤维尚未吃透，渗开略多。 */
        const val PHASE_ONSET_SPREAD: Double = 1.18
        /** 行笔中段扩散档：随行随渗，取基准档。 */
        const val PHASE_MIDDLE_SPREAD: Double = 1.0
        /** 收笔扩散档：墨汁将尽，晕开最少；须小于落笔档（单测钉死次序）。 */
        const val PHASE_RETRACT_SPREAD: Double = 0.72
        const val RNG_STATE_MASK: Long = 0xFFFFFFFFL
        const val RNG_RESET_NONZERO: Long = 0x9E3779B9L
    }
}

/** 笔画在一段晕染推演中的相位：落笔顺 / 行笔中段 / 收笔。 */
enum class StrokePhase {
    /** 落笔：笔锋刚触纸，墨汁先落，渗开档最高。 */
    ONSET,

    /** 行笔中段：墨量与扩散随行随渗，取基准档。 */
    MIDDLE,

    /** 收笔：墨汁将尽，晕开档最低。 */
    RETRACT,
}

/**
 * 一段笔画的晕染输入（不可变；坐标系单位由接线层约定，内核不解释像素 / 逻辑单位）。
 * @param speed 行笔速度（坐标单位 / 秒），必须 > 0。
 * @param pressure 压感 ∈ [0,1]；null 表示无压感笔（手指 / 鼠标），走速度反推墨量模型。
 * @param phase 落 / 行 / 收相位，决定扩散档与收笔晕开差异。
 */
data class BleedStrokeInput(
    val speed: Double,
    val pressure: Double? = null,
    val phase: StrokePhase = StrokePhase.MIDDLE,
)

/**
 * 边缘毛刺抖动点（只读快照）：方位角 + 径向偏移比例 + 按粗糙度回显的毛边强度。
 * @param angleRadians 边缘方位角（弧度），满圈均匀分布。
 * @param radialRatio 径向偏移比例 ∈ [-1,1]；正为外扩、负为内收，振幅随粗糙度放大。
 * @param roughnessRatio 推演时回显的纸面粗糙度 ∈ [0,1]，供上层按毛边强度分层着色。
 * @param edgeRadius 该点处的外缘半径 = 扩散半径 × (1 + 径向偏移)；下限由内核保非负口径交上层。
 */
data class BleedJitterPoint(
    val angleRadians: Double,
    val radialRatio: Double,
    val roughnessRatio: Double,
    val edgeRadius: Double,
)

/**
 * 湿边加深带：湿墨在外缘洇出的一圈深浅过渡参数。
 * @param width 湿边带宽度（坐标单位）；干透态归零。
 * @param concentration 湿边加深浓度 ∈ [0,1]；干透态归零。
 */
data class WetEdgeBand(
    val width: Double,
    val concentration: Double,
)

/**
 * 单点晕染回读样本：与抖动点列逐位对齐，供上层沿边缘摆放毛边与湿边梯度。
 * @param index 在抖动点列中的下标。
 * @param inkAmount 该段墨量档位 ∈ [0,1]。
 * @param diffusionRadius 该段边缘扩散半径（坐标单位）。
 * @param spreadRatio 相位扩散档（落笔 > 中段 > 收笔）。
 * @param radialRatio 该点径向偏移比例，与 [BleedJitterPoint.radialRatio] 同源回显。
 */
data class BleedSample(
    val index: Int,
    val inkAmount: Double,
    val diffusionRadius: Double,
    val spreadRatio: Double,
    val radialRatio: Double,
)

/**
 * 一段笔画推演完成后的只读晕染剖面：墨量 / 扩散半径 / 抖动点列 / 湿边带 + 输入档位回显；
 * 上层拿不到内核可变状态。
 */
data class InkBleedProfileSnapshot(
    val inkAmount: Double,
    val diffusionRadius: Double,
    val jitterPoints: List<BleedJitterPoint>,
    val wetEdgeBand: WetEdgeBand,
    val phase: StrokePhase,
    val absorbency: Double,
    val roughness: Double,
    val spreadRatio: Double,
)

/**
 * 晕染参数与阈值集中配置；阈值 / 系数钉在这一处，函数体内不散落魔法数，调参只动本类。
 */
data class InkBleedProfileConfig(
    /** 吸墨系数（纸纤维吃墨能力，归一化 > 0）；越大边缘扩散越远。 */
    val absorbency: Double = DEFAULT_ABSORBENCY,
    /** 纸面粗糙度 ∈ [0,1]；越大边缘毛刺振幅越高。 */
    val roughness: Double = DEFAULT_ROUGHNESS,
    /** 扩散半径天花板（坐标单位）；≥ 0，0 表示禁止外扩。 */
    val maxDiffusionRadius: Double = DEFAULT_MAX_RADIUS,
    /** 抖动点列采样数；≥ 1。 */
    val jitterSampleCount: Int = DEFAULT_JITTER_COUNT,
    /** 墨量速度模型系数：与 W39 `speed × 0.3` 同口径，越大速度减墨越敏感。 */
    val inkSpeedScale: Double = DEFAULT_SPEED_SCALE,
    /** 有压感时压感主项权重；与速度副项互补。 */
    val pressureInkWeight: Double = DEFAULT_PRESSURE_WEIGHT,
    /** 有压感时速度反推副项权重。 */
    val speedInkWeight: Double = DEFAULT_SPEED_WEIGHT,
    /** 基准扩散半径（坐标单位）；吸墨 / 墨量 / 相位档在其上缩放。 */
    val baseRadius: Double = DEFAULT_BASE_RADIUS,
    /** 粗糙纤维松胀比例：粗糙度叠在半径上的松胀增益系数。 */
    val roughnessLoosenRatio: Double = DEFAULT_ROUGHNESS_LOOSEN,
    /** 毛边基准振幅（径向比例上限）；实际振幅 = 本值 × 粗糙度。 */
    val roughnessBurrAmplitude: Double = DEFAULT_BURR_AMPLITUDE,
    /** 湿边带宽度占扩散半径比例。 */
    val wetWidthRatio: Double = DEFAULT_WET_WIDTH_RATIO,
    /** 湿边加深浓度基调；实际浓度 = 墨量 × 本值。 */
    val wetConcentrationBase: Double = DEFAULT_WET_CONCENTRATION,
    /** 干透墨量阈值：低于此值判 Dried，湿边带归零。 */
    val dryInkThreshold: Double = DEFAULT_DRY_THRESHOLD,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkBleedProfileConfig = InkBleedProfileConfig()

        const val DEFAULT_ABSORBENCY: Double = 0.6
        const val DEFAULT_ROUGHNESS: Double = 0.4
        const val DEFAULT_MAX_RADIUS: Double = 24.0
        const val DEFAULT_JITTER_COUNT: Int = 16
        const val DEFAULT_SPEED_SCALE: Double = 0.3
        const val DEFAULT_PRESSURE_WEIGHT: Double = 0.7
        const val DEFAULT_SPEED_WEIGHT: Double = 0.3
        const val DEFAULT_BASE_RADIUS: Double = 6.0
        const val DEFAULT_ROUGHNESS_LOOSEN: Double = 0.25
        const val DEFAULT_BURR_AMPLITUDE: Double = 0.35
        const val DEFAULT_WET_WIDTH_RATIO: Double = 0.22
        const val DEFAULT_WET_CONCENTRATION: Double = 0.55
        const val DEFAULT_DRY_THRESHOLD: Double = 0.08
    }
}

/** 晕染推演结果（sealed 四态）：正常晕开 / 干透 / 不可受理 / 数据不足，禁 null、禁裸抛。 */
sealed class InkBleedResult {

    /** 正常晕开：墨量在干透阈值以上，附只读剖面与逐点回读样本。 */
    data class Bled(
        val profile: InkBleedProfileSnapshot,
        val samples: List<BleedSample>,
    ) : InkBleedResult()

    /**
     * 已干透：墨量低于阈值，湿边加深带不再成立；剖面与抖动列仍如实回显，
     * [reason] 说明干透原因，上层按干墨口径描边。
     */
    data class Dried(
        val profile: InkBleedProfileSnapshot,
        val reason: DriedReason,
    ) : InkBleedResult()

    /** 不可受理：输入非法（速度 / 压感 / 吸墨 / 上限 / 采样数 / 档位越界），未产出剖面。 */
    data class Unsupported(
        val reason: InkBleedRejectionReason,
        val detail: String,
    ) : InkBleedResult()

    /** 数据不足：输入含 NaN / ±Infinity 等非有限值，无法参与计算；上层补值后重算。 */
    data class InsufficientData(
        val reason: InkBleedInsufficientReason,
        val detail: String,
    ) : InkBleedResult()
}

/** 干透原因枚举；目前只有墨量过低一档，预留后续分层（渗化超时等）扩展。 */
enum class DriedReason {
    /** 墨量低于干透阈值，湿墨已被纤维吃透。 */
    LOW_INK_AMOUNT,
}

/** 拒入原因枚举（纯 JVM，无平台类型）；每条对应一条独立校验分支。 */
enum class InkBleedRejectionReason {
    /** 行笔速度 ≤ 0，不构成一段可推演的笔画。 */
    SPEED_NON_POSITIVE,

    /** 压感落在 [0,1] 闭区间之外。 */
    PRESSURE_OUT_OF_RANGE,

    /** 吸墨系数 ≤ 0，扩散半径无正尺度。 */
    ABSORBENCY_NON_POSITIVE,

    /** 纸面粗糙度落在 [0,1] 闭区间之外。 */
    ROUGHNESS_OUT_OF_RANGE,

    /** 扩散半径上限为负，天花板语义不成立。 */
    MAX_RADIUS_NEGATIVE,

    /** 抖动序列采样数 ≤ 0，边缘毛刺列为空。 */
    JITTER_COUNT_NON_POSITIVE,
}

/** 数据不足原因枚举；与拒入区分：输入类型合法但值不可参与数值计算。 */
enum class InkBleedInsufficientReason {
    /** 速度 / 压感 / 配置项含 NaN 或 ±Infinity。 */
    NON_FINITE_INPUT,
}
