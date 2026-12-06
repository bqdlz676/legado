package io.legado.app.core.sky.anomaly.omen

/**
 * 异象归约规则内核（批号 W617 · 确定性、可复现、留痕）。
 *
 * 〔口径冻结〕
 * - 规则顺序固定：流星 → 彗星 → 客星 → 交食 → 色泽 → 佐证人数 → 云掩折半；
 *   每条命中追加一条中文留痕，[OmenOutcome.trace] 顺序即规则序，同输入必同输出。
 * - 打分只做整数加权；阈值集中在 [OmenRules] 常量区，供单测逐例核对。
 * - 全缺记录直接落 [OmenLevel.NO_RECORD]，不进入打分；越界入参先夹回合法域再判定。
 * - 本件不出谶语短句（谶语归 [OmenOracle]），只给等级、分数与规则留痕。
 */
data class OmenOutcome(
    val level: OmenLevel,
    val score: Int,
    val trace: List<String>,
    val hasData: Boolean,
    val reason: String,
)

/** 打分权重与定级阈值单一来源；纯函数，无可变全局。 */
object OmenRules {

    /** 定级阈值：≥6 星变，≥3 大异，≥1 小异，否则平和。 */
    const val CRITICAL_SCORE: Int = 6
    const val GRAVE_SCORE: Int = 3
    const val MINOR_SCORE: Int = 1

    /** 流星分档门槛：≥5 为久坠，2..4 为多见，1 为一见。 */
    private const val METEOR_LONG_SHOOT: Int = 5
    private const val METEOR_SEVERAL: Int = 2

    /** 佐证人数门槛：≥3 记众目共见。 */
    private const val CROWD_WITNESS: Int = 3

    /** 云掩折半门槛：云盖超过七成，所见异象存疑，分数折半。 */
    private const val CLOUD_DIM: Double = 0.7

    /**
     * 归约入口：观测记录 → 异象等级 + 分数 + 留痕。
     * 纯函数：同一条 [OmenWitness] 多次调用结果逐字一致。
     */
    fun evaluate(witness: OmenWitness): OmenOutcome {
        // 闸门：全缺记录不打分，直接落无记录兜底；reason 恒非空。
        if (OmenWitness.isEmpty(witness)) {
            return OmenOutcome(
                level = OmenLevel.NO_RECORD,
                score = 0,
                trace = emptyList(),
                hasData = false,
                reason = "暂无星象记录",
            )
        }

        val trace = mutableListOf<String>()
        var score = 0

        // 规则①：流星数（负数夹 0；分档加权，留痕带颗数）。
        val meteors = witness.meteorCount.coerceAtLeast(0)
        when {
            meteors >= METEOR_LONG_SHOOT -> {
                score += 4
                trace.add("流星夜坠 $meteors 颗，迹大流久")
            }
            meteors >= METEOR_SEVERAL -> {
                score += 2
                trace.add("流星 $meteors 颗，接连而过")
            }
            meteors == 1 -> {
                score += 1
                trace.add("流星一见")
            }
        }

        // 规则②：彗星见，古占为除旧布新之变，权重高。
        if (witness.cometVisible) {
            score += 4
            trace.add("彗星扫天，芒尾彰露")
        }

        // 规则③：客星（新星）现，非常之星。
        if (witness.novaFlash) {
            score += 3
            trace.add("客星现于天，不在常宿")
        }

        // 规则④：交食；日食权重高于月食；类别越界按无交食兜底。
        when (witness.eclipseKind) {
            2 -> {
                score += 4
                trace.add("日食，光明所掩")
            }
            1 -> {
                score += 3
                trace.add("月食，蟾魄有亏")
            }
            else -> Unit
        }

        // 规则⑤：色泽；黄色温润为吉兆，反向对冲一分，其余异色加分。
        when (witness.colorTint.trim()) {
            "赤" -> {
                score += 2
                trace.add("星色赤如火")
            }
            "黑" -> {
                score += 2
                trace.add("星色黑如晦")
            }
            "白" -> {
                score += 1
                trace.add("星色白如霜")
            }
            "黄" -> {
                score -= 1
                trace.add("星色黄温润，其占稍吉")
            }
            else -> Unit
        }

        // 规则⑥：佐证人数；三人以上记众目共见，增一分可信度。
        val witnesses = witness.witnessCount.coerceAtLeast(0)
        if (witnesses >= CROWD_WITNESS) {
            score += 1
            trace.add("$witnesses 人同见，佐证有素")
        }

        // 规则⑦：云掩折半；先夹回 [0,1] 再判门槛，折半只降分不改留痕。
        val cover = witness.cloudCover.coerceIn(0.0, 1.0)
        if (cover > CLOUD_DIM) {
            score = score / 2
            trace.add("浓云掩星，所记存疑")
        }

        val level = levelOf(score)
        return OmenOutcome(
            level = level,
            score = score,
            trace = trace.toList(),
            hasData = true,
            reason = "按流星、彗星、客星、交食、色泽、佐证与云掩加权归约为「${level.label}」",
        )
    }

    /** 分数 → 等级；阈值之上取更重一档，保证定级单调不降。 */
    fun levelOf(score: Int): OmenLevel = when {
        score >= CRITICAL_SCORE -> OmenLevel.OMEN_CRITICAL
        score >= GRAVE_SCORE -> OmenLevel.OMEN_GRAVE
        score >= MINOR_SCORE -> OmenLevel.OMEN_MINOR
        else -> OmenLevel.CALM
    }
}
