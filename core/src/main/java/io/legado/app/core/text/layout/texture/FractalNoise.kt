package io.legado.app.core.text.layout.texture

/**
 * 分形噪声：把 [ValueNoise] 按八度逐层叠频叠幅（octaves / lacunarity / gain），
 * 先按各层权重归一到 [-1,1]，再乘可注入幅度。本件只算标量场，不画纹理、不持缓冲。
 *
 * 〔八度口径〕octaves <1 钳到 1、>6 钳到 6；低八度细节被高频盖掉，高八度在低端机
 * 上采样次数翻倍，故硬封顶 6，超限留痕不静默。
 * 〔频幅口径〕lacunarity ≤1（含非有限）钳到 2：每八度频率不抬升就退化成单层噪声；
 * gain 越 (0,1)（含非有限）钳到 0.5 中档：gain≤0 会让第二层起权重塌成零，
 * gain≥1 会让高频层不减反增、叠加后越界。
 * 〔幅度口径〕amplitude 非有限或 ≤0 兜 0.0，不把 NaN 带进乘法；归一在前、缩放在后，
 * 输出恒落 [-amplitude, amplitude]。
 */
object FractalNoise {

    /** 八度下限；低于 1 没有叠加意义。 */
    const val OCTAVES_MIN: Int = 1

    /** 八度上限；封顶防低端机采样爆炸。 */
    const val OCTAVES_MAX: Int = 6

    /** lacunarity 越界兜底：经典倍频。 */
    private const val LACUNARITY_FALLBACK: Double = 2.0

    /** gain 越界兜底：中档衰减，避免塌权重或反增。 */
    private const val GAIN_FALLBACK: Double = 0.5

    /**
     * 取分形叠加标量。
     *
     * @param x 采样 x 坐标；非有限由底层噪声兜 0。
     * @param y 采样 y 坐标。
     * @param seed 确定性种子；同坐标同种子必等。
     * @param octaves 叠加层数（钳 [1,6]）。
     * @param lacunarity 频率倍率（合法 >1；越界钳 2.0）。
     * @param gain 每层权重衰减（合法 (0,1)；越界钳 0.5）。
     * @param amplitude 输出幅度缩放；≤0 或非有限兜 0.0。
     */
    fun sample(
        x: Double,
        y: Double,
        seed: Long,
        octaves: Int,
        lacunarity: Double,
        gain: Double,
        amplitude: Double,
    ): FractalSample {
        var clamped = false

        val safeOctaves = when {
            octaves < OCTAVES_MIN -> {
                clamped = true
                OCTAVES_MIN
            }
            octaves > OCTAVES_MAX -> {
                clamped = true
                OCTAVES_MAX
            }
            else -> octaves
        }

        val safeLacunarity = when {
            !lacunarity.isFinite() || lacunarity <= 1.0 -> {
                clamped = true
                LACUNARITY_FALLBACK
            }
            else -> lacunarity
        }

        val safeGain = when {
            !gain.isFinite() || gain <= 0.0 || gain >= 1.0 -> {
                clamped = true
                GAIN_FALLBACK
            }
            else -> gain
        }

        val safeAmplitude = when {
            !amplitude.isFinite() || amplitude <= 0.0 -> {
                clamped = true
                0.0
            }
            else -> amplitude
        }

        var weightedSum = 0.0
        var weightSum = 0.0
        var freq = 1.0
        var weight = 1.0
        repeat(safeOctaves) {
            weightedSum += ValueNoise.at(x * freq, y * freq, seed).value * weight
            weightSum += weight
            freq *= safeLacunarity
            weight *= safeGain
        }
        val normalized = if (weightSum > 0.0) weightedSum / weightSum else 0.0
        return FractalSample(normalized * safeAmplitude, clamped)
    }
}

/**
 * 单次分形采样回执。
 *
 * @property value 归一后乘幅度的标量，落 [-amplitude, amplitude]；幅度兜零时为 0.0。
 * @property clamped 八度 / 频率倍率 / 衰减 / 幅度任一被钳制过。
 */
data class FractalSample(
    val value: Double,
    val clamped: Boolean,
)
