package io.legado.app.core.text.layout.texture

/**
 * 单层质感：一种 [TextureKind]、一层强度、一个像素尺度。本件只把 kind 路由到各自的
 * 频率 / 八度 / 映射曲线后取标量场，不画、不持缓冲；多层叠加归 [TextureStack]。
 *
 * 〔路由口径〕四种质感不是换贴图，而是同一套 [FractalNoise] 配不同频幅曲线：
 * 纸纤维要低频柔和连续，墨边要高频锐化毛刺，金粒要中频细明暗，印章要低频成块斑驳。
 * 〔钳制口径〕strength 越 [0,1]（含非有限）钳回端点；scalePx 非有限或 ≤0 钳到 1.0；
 * 任一被收即置 [clamped]，钳后值不回写调用方偏好。
 */
data class TextureLayer(
    val kind: TextureKind,
    val strength: Double,
    val scalePx: Double,
    val clamped: Boolean,
) {

    /**
     * 取该层在 (x, y, seed) 处标量，落 [-strength, strength]；强度兜零时返 0.0。
     * 曲线先在单位 [-1,1] 上成型，最后再乘强度：软阈值类曲线会把区间重新居中，
     * 若在已缩放值上做曲线会越出层强度，故缩放压到曲线之后。
     */
    fun sampleAt(x: Double, y: Double, seed: Long): Double {
        if (strength <= 0.0) return 0.0
        val freq = kind.freqScale / scalePx
        val unit = FractalNoise.sample(
            x = x * freq,
            y = y * freq,
            seed = seed,
            octaves = kind.octaves,
            lacunarity = LACUNARITY,
            gain = kind.gain,
            amplitude = 1.0,
        ).value
        return mapCurve(kind, unit) * strength
    }

    companion object {

        /** 各 kind 共用倍频；频差主要由 freqScale 与 scalePx 拉开。 */
        private const val LACUNARITY: Double = 2.0

        /**
         * 由请求值拼质感层：先钳强度与尺度，再留痕。非有限强度按越界处理：
         * +Inf 落上端点 1.0，−Inf / NaN 落 0.0，不让 NaN 进乘法。
         */
        fun of(kind: TextureKind, strength: Double, scalePx: Double): TextureLayer {
            val strengthClamped = !strength.isFinite() || strength !in 0.0..1.0
            val safeStrength = when {
                !strength.isFinite() -> if (strength > 1.0) 1.0 else 0.0
                strength < 0.0 -> 0.0
                strength > 1.0 -> 1.0
                else -> strength
            }
            val scaleClamped = !scalePx.isFinite() || scalePx <= 0.0
            val safeScale = if (scaleClamped) 1.0 else scalePx
            return TextureLayer(
                kind = kind,
                strength = safeStrength,
                scalePx = safeScale,
                clamped = strengthClamped || scaleClamped,
            )
        }

        /**
         * 映射曲线：全部保号、有界于 [-1,1]，叠在幅度缩放上不越出层强度。
         *  - PAPER_FIBER：线性，纤维起伏连续柔和；
         *  - INK_EDGE：三次锐化，细节压到边缘附近，模拟墨边毛刺；
         *  - GOLD_GRAIN：轻三阶扰动，金线明暗起伏细而不脏；
         *  - SEAL_MOTTLE：smoothstep 软阈值，噪声分成明暗块，模拟印泥斑驳。
         */
        private fun mapCurve(kind: TextureKind, v: Double): Double = when (kind) {
            TextureKind.PAPER_FIBER -> v
            TextureKind.INK_EDGE -> v * v * v
            TextureKind.GOLD_GRAIN -> v * (0.7 + 0.3 * v * v)
            TextureKind.SEAL_MOTTLE -> {
                val t = v * 0.5 + 0.5
                val soft = t * t * (3.0 - 2.0 * t)
                soft * 2.0 - 1.0
            }
        }
    }
}

/**
 * 质感种类：纸纤维 / 墨边毛刺 / 金粒明暗 / 印章斑驳。
 *
 * @property octaves 该 kind 默认叠加八度。
 * @property freqScale 相对像素尺度的频率系数；越小块头越大。
 * @property gain 每层权重衰减。
 */
enum class TextureKind(
    val octaves: Int,
    val freqScale: Double,
    val gain: Double,
) {
    /** 纸面纤维：低频、多层、弱衰减，起伏连绵。 */
    PAPER_FIBER(octaves = 3, freqScale = 0.9, gain = 0.55),

    /** 墨迹边缘：高频、少层、锐化曲线，只留边缘毛刺。 */
    INK_EDGE(octaves = 2, freqScale = 2.1, gain = 0.45),

    /** 金线颗粒：中频、轻扰动，明暗细起伏。 */
    GOLD_GRAIN(octaves = 2, freqScale = 1.4, gain = 0.50),

    /** 印章斑驳：低频、多层、软阈值，块头大而不均匀。 */
    SEAL_MOTTLE(octaves = 4, freqScale = 0.6, gain = 0.60),
}
