package io.legado.app.core.a2.entropy2

import kotlin.math.abs
import kotlin.math.ln

/**
 * 信息量内核：香农熵、条件熵、互信息、KL 散度；零概率按 0·log0=0 处置。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参不可变，出参为只读回执。概率口径集中在本件，
 * 调用方不自行拼对数公式，避免同一套分布在不同入口算出不同熵值。
 *
 * 零概率约定：p=0 的项对熵 / 散度贡献记 0；Q 零概率而 P 正时散度兜底为 +Inf 并标 CLAMPED。
 */
object Entropy2 {

    /** 质量和归一容差：偏离 1 在此内视为已归一。 */
    private const val TOL: Double = 1e-9

    /** 归一后的质量表回执。 */
    private data class Mass(
        val mass: List<Double>,
        val zeroCount: Int,
        val mark: EntropyMark2,
        val note: String,
    )

    private fun normalize(probs: List<Double>): Mass {
        if (probs.isEmpty()) return Mass(emptyList(), 0, EntropyMark2.ASSUMED, "empty mass")
        if (probs.any { it < 0.0 }) return Mass(emptyList(), 0, EntropyMark2.INVALID, "negative probability")
        val zeroCount = probs.count { it == 0.0 }
        val sum = probs.sum()
        if (abs(sum - 1.0) > TOL) {
            val scaled = probs.map { it / sum }
            return Mass(scaled, zeroCount, EntropyMark2.CLAMPED, "mass sum $sum renormalized to 1")
        }
        return Mass(probs, zeroCount, EntropyMark2.PLAIN, "mass sums to 1")
    }

    /** 香农熵；base=2 单位 bit，base=e 单位 nat。 */
    fun shannonEntropy(probs: List<Double>, base: Double = 2.0): EntropyResult2 {
        val effBase = if (base <= 0.0) 2.0 else base
        val baseClamped = base <= 0.0
        val mass = normalize(probs)
        when (mass.mark) {
            EntropyMark2.INVALID -> return EntropyResult2(0.0, effBase, 0, mass.zeroCount,
                EntropyMark2.INVALID, "negative probability rejected")
            EntropyMark2.ASSUMED -> return EntropyResult2(0.0, effBase, 0, 0,
                EntropyMark2.ASSUMED, "empty mass: entropy assumed 0")
            else -> Unit
        }
        var entropy = 0.0
        val lnBase = ln(effBase)
        for (m in mass.mass) {
            if (m > 0.0) entropy -= m * ln(m) / lnBase
        }
        val mark = if (mass.mark == EntropyMark2.CLAMPED || baseClamped) {
            EntropyMark2.CLAMPED
        } else {
            EntropyMark2.PLAIN
        }
        return EntropyResult2(entropy, effBase, mass.mass.size, mass.zeroCount, mark, mass.note)
    }

    /** 条件熵 H(Y|X)；联合表按行 = X、列 = Y。 */
    fun conditionalEntropy(joint: List<List<Double>>): EntropyResult2 {
        if (joint.isEmpty()) {
            return EntropyResult2(0.0, 2.0, 0, 0, EntropyMark2.ASSUMED, "empty joint")
        }
        val cols = joint.first().size
        if (joint.any { it.size != cols }) {
            return EntropyResult2(0.0, 2.0, 0, 0, EntropyMark2.INVALID, "ragged joint rows")
        }
        if (joint.flatten().any { it < 0.0 }) {
            return EntropyResult2(0.0, 2.0, 0, 0, EntropyMark2.INVALID, "negative joint probability")
        }
        val total = joint.flatten().sum()
        val clamped = abs(total - 1.0) > TOL
        val norm = if (clamped) joint.map { row -> row.map { it / total } } else joint

        var hCond = 0.0
        var zeroCount = 0
        for (row in norm) {
            val px = row.sum()
            if (px == 0.0) continue
            val rowNorm = row.map { it / px }
            zeroCount += rowNorm.count { it == 0.0 }
            var hRow = 0.0
            for (m in rowNorm) if (m > 0.0) hRow -= m * ln(m) / ln(2.0)
            hCond += px * hRow
        }
        val mark = if (clamped) EntropyMark2.CLAMPED else EntropyMark2.PLAIN
        return EntropyResult2(hCond, 2.0, cols * joint.size, zeroCount, mark,
            "H(Y|X) over ${joint.size} x-states")
    }

    /** 互信息 I(X;Y)=H(X)+H(Y)-H(X,Y)。 */
    fun mutualInformation(joint: List<List<Double>>): MiResult2 {
        if (joint.isEmpty()) {
            return MiResult2(0.0, 0.0, 0.0, 0.0, EntropyMark2.ASSUMED)
        }
        val head = conditionalEntropy(joint)
        if (head.mark == EntropyMark2.INVALID) {
            return MiResult2(0.0, 0.0, 0.0, 0.0, EntropyMark2.INVALID)
        }
        val cols = joint.first().size
        val total = joint.flatten().sum()
        val norm = joint.map { row -> row.map { it / total } }
        val px = norm.map { it.sum() }
        val py = (0 until cols).map { c -> norm.sumOf { it[c] } }
        val hX = entropyOf(px)
        val hY = entropyOf(py)
        val hXY = entropyOf(norm.flatten())
        val mi = hX + hY - hXY
        val mark = if (head.mark == EntropyMark2.CLAMPED) EntropyMark2.CLAMPED else EntropyMark2.PLAIN
        return MiResult2(mi, hX, hY, hXY, mark)
    }

    /** KL 散度 D(P‖Q)，单位 nat；Q 零概率而 P 正时回 +Inf。 */
    fun klDivergence(p: List<Double>, q: List<Double>): KlResult2 {
        if (p.size != q.size) {
            return KlResult2(0.0, 0, 0, 0, EntropyMark2.INVALID, "length mismatch")
        }
        if (p.any { it < 0.0 } || q.any { it < 0.0 }) {
            return KlResult2(0.0, p.size, p.count { it == 0.0 }, q.count { it == 0.0 },
                EntropyMark2.INVALID, "negative probability")
        }
        val zeroInP = p.count { it == 0.0 }
        val zeroInQ = q.count { it == 0.0 }
        var div = 0.0
        var infinite = false
        for (i in p.indices) {
            val pi = p[i]
            val qi = q[i]
            if (pi == 0.0) continue
            if (qi == 0.0) {
                infinite = true
                continue
            }
            div += pi * ln(pi / qi)
        }
        val mark = if (infinite) EntropyMark2.CLAMPED else EntropyMark2.PLAIN
        val note = if (infinite) "Q has zero where P positive: divergence +Inf" else "D(P||Q) in nats"
        return KlResult2(if (infinite) Double.POSITIVE_INFINITY else div, p.size,
            zeroInP, zeroInQ, mark, note)
    }

    /** 内部辅助：给定已归一质量表求二元熵（bit）。 */
    private fun entropyOf(mass: List<Double>): Double {
        var h = 0.0
        for (m in mass) if (m > 0.0) h -= m * ln(m) / ln(2.0)
        return h
    }
}
