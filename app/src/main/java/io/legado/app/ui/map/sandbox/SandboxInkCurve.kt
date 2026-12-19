package io.legado.app.ui.map.sandbox

/**
 * 墨爆粒子三档分层（墨芯 / 墨晕 / 墨雾）。
 * index 留给上层按层排序或叠层使用，枚举本身不携带任何绘制逻辑。
 */
enum class InkLayer(val index: Int) {
    CORE(0),
    HALO(1),
    MIST(2),
}

/**
 * 单个采样点：生命进度映射出的透明度、半径倍率与横向抖动偏移。
 * 值对象，上层读到即可直接送绘制，自身不持有可变状态。
 */
data class InkSample(
    val alpha: Float,
    val radiusScale: Float,
    val jitter: Float,
    val layer: InkLayer,
)

/**
 * 墨爆粒子生命曲线（纯函数，纯 JVM）。
 *
 * 给定生命进度 0..1，输出透明度、半径倍率、抖动偏移；不做绘制、不引 Compose、
 * 不绑定任何现有粒子类，单测可用固定进度序列逐点回放。
 *
 * 节奏口径：线性衰减在深色底上读起来像「淡出的圆点」，墨爆必须是「炸开后墨迹
 * 先浓后渗散」——先聚成芯、再晕开、最后雾散，所以 alpha 分三段，半径先快涨后慢胀。
 */
object SandboxInkCurve {

    // ---- 曲线断点（闭区间端点，段内插值与单测锚点共用） ----

    // 快升段结束：alpha 由 0 升到 0.9 的位置。
    private const val RISE_END = 0.15f
    // 消散段开始：alpha 由 0.85 加速散尽的位置。
    private const val FADE_START = 0.55f
    // 半径快涨段结束：0.35 涨到 1.0 的位置，之后只缓胀。
    private const val RADIUS_RISE_END = 0.25f

    // 墨芯最浓一档：不上满，留墨色层次给后续晕开。
    private const val ALPHA_PEAK = 0.9f
    // 平顶段尾值：近墨芯处稍淡一档，过渡到消散段。
    private const val ALPHA_PLATEAU = 0.85f
    // 起爆半径倍率：墨粒先聚成芯，不直接铺满。
    private const val RADIUS_MIN = 0.35f
    // 散尽前半径上限：墨迹越渗越宽，但不无限胀大。
    private const val RADIUS_MAX = 1.35f

    // 各层抖动倍率：墨芯收敛、墨晕外扩、墨雾最散；alpha 与半径三层共用一条曲线。
    private const val JITTER_CORE = 1.0f
    private const val JITTER_HALO = 1.8f
    private const val JITTER_MIST = 2.6f

    /** 进度归一化：NaN 当 0，正无穷当 1，负无穷当 0，其余夹到 0..1；非有限值先兜底再截断。 */
    private fun normalize(progress: Float): Float {
        if (progress.isNaN()) return 0f
        if (progress.isInfinite()) return if (progress > 0f) 1f else 0f
        return progress.coerceIn(0f, 1f)
    }

    /** smoothstep：t*t*(3-2t)，段内 S 形过渡；端点恒为 0/1，段间衔接不显折线拐点。 */
    private fun smoothstep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /** 透明度三段：0~0.15 快升 0→0.9，0.15~0.55 近平顶 0.9→0.85，0.55~1 加速消散 0.85→0。 */
    private fun alphaRaw(p: Float): Float {
        return when {
            p < RISE_END -> {
                val t = p / RISE_END
                ALPHA_PEAK * smoothstep(t)
            }
            p < FADE_START -> {
                val t = (p - RISE_END) / (FADE_START - RISE_END)
                ALPHA_PEAK - (ALPHA_PEAK - ALPHA_PLATEAU) * smoothstep(t)
            }
            else -> {
                val t = (p - FADE_START) / (1f - FADE_START)
                ALPHA_PLATEAU * (1f - smoothstep(t))
            }
        }
    }

    /** 半径倍率：0~0.25 由 0.35 快涨到 1.0，之后缓涨到 1.35，全程非减。 */
    private fun radiusRaw(p: Float): Float {
        return when {
            p < RADIUS_RISE_END -> {
                val t = p / RADIUS_RISE_END
                RADIUS_MIN + (1.0f - RADIUS_MIN) * smoothstep(t)
            }
            else -> {
                val t = (p - RADIUS_RISE_END) / (1f - RADIUS_RISE_END)
                1.0f + (RADIUS_MAX - 1.0f) * t
            }
        }
    }

    /** 抖动倍率按层取：CORE 1.0 / HALO 1.8 / MIST 2.6；分层只改抖动幅度，不改 alpha 与半径。 */
    private fun jitterScale(layer: InkLayer): Float = when (layer) {
        InkLayer.CORE -> JITTER_CORE
        InkLayer.HALO -> JITTER_HALO
        InkLayer.MIST -> JITTER_MIST
    }

    /** 分层档位：0.45 前墨芯，0.45~0.8 墨晕，0.8 后墨雾；三档同帧并存才有墨色层次。 */
    fun layerOf(progress: Float): InkLayer {
        val p = normalize(progress)
        return when {
            p < 0.45f -> InkLayer.CORE
            p < 0.8f -> InkLayer.HALO
            else -> InkLayer.MIST
        }
    }

    /** 进度对应的透明度（三层共用同一曲线，直接取值）。 */
    fun alphaAt(progress: Float): Float = alphaRaw(normalize(progress))

    /** 进度对应的半径倍率（三层共用同一曲线，直接取值）。 */
    fun radiusScaleAt(progress: Float): Float = radiusRaw(normalize(progress))

    /**
     * 采样一个进度点。抖动用确定性伪随机（种子参与相位），不引随机源：
     * 同帧可复现、可回放，不随每帧随机数漂移，满足 60fps 下可回放要求。
     */
    fun sample(progress: Float, seed: Int, layer: InkLayer = InkLayer.CORE): InkSample {
        val p = normalize(progress)
        // 相位 = 进度两周波 + 种子相位偏移；乘 0.5 与进度做包络，进度归零时抖动归零。
        val phase = p * 6.2831855f * 2f + seed * 0.017f
        return InkSample(
            alpha = alphaRaw(p),
            radiusScale = radiusRaw(p),
            jitter = kotlin.math.sin(phase) * 0.5f * p * jitterScale(layer),
            layer = layer,
        )
    }

    /**
     * 零装箱采样：结果写进调用方预分配的 out（[0]=alpha，[1]=radiusScale，[2]=jitter）。
     * 绘制热路径每帧每粒每层原本 new 一个 InkSample；公式与 [sample] 完全同源（两份表达式须同步改；
     * 不复用同一内部函数是为了让旧 [sample] 不额外分配 FloatArray）。
     */
    fun sampleInto(progress: Float, seed: Int, layer: InkLayer, out: FloatArray) {
        val p = normalize(progress)
        // 相位 = 进度两周波 + 种子相位偏移；乘 0.5 与进度做包络，进度归零时抖动归零。
        val phase = p * 6.2831855f * 2f + seed * 0.017f
        out[0] = alphaRaw(p)
        out[1] = radiusRaw(p)
        out[2] = kotlin.math.sin(phase) * 0.5f * p * jitterScale(layer)
    }
}
