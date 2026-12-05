package io.legado.app.core.a2.markov2

import kotlin.math.abs

/**
 * 一阶马尔可夫链内核：转移计数、行归一、平滑口径、链合法性校验。
 *
 * 纯计算：无 IO、无线程、无可变全局；构造后计数表不可变，实例内不跨对象共享状态。
 * 本层只做状态转移统计；文本切词、采样生成、持久化归上层。
 *
 * 阶数口径：一阶，上下文即前一个 token；未见目标状态在行内占位展开，概率按所选平滑
 * 口径兜底，避免整行塌成 0。
 */
class MarkovChain2(
    sequence: List<String>,
    private val smooth: MarkovSmooth2 = MarkovSmooth2.NONE,
    addK: Double = 1.0,
) {
    private val states: List<String>
    private val counts: Map<String, Map<String, Long>>
    private val rowTotals: Map<String, Long>
    private val k: Double
    private val buildMark: MarkovMark2

    init {
        if (sequence.isEmpty()) {
            states = emptyList()
            counts = emptyMap()
            rowTotals = emptyMap()
            k = 0.0
            buildMark = MarkovMark2.INVALID
        } else {
            val distinct = LinkedHashSet<String>()
            sequence.forEach { distinct.add(it) }
            states = distinct.toList()

            val raw = HashMap<String, MutableMap<String, Long>>()
            for (i in 0 until sequence.size - 1) {
                val a = sequence[i]
                val b = sequence[i + 1]
                raw.getOrPut(a) { LinkedHashMap() }.merge(b, 1L) { x, y -> x + y }
            }
            counts = raw.mapValues { it.value.toMap() }
            rowTotals = counts.mapValues { entry -> entry.value.values.sum() }

            var mark = MarkovMark2.PLAIN
            var effK = addK
            if (addK < 0.0) {
                effK = 0.0
                mark = MarkovMark2.CLAMPED
            } else if (addK > K_MAX_K) {
                effK = K_MAX_K
                mark = MarkovMark2.CLAMPED
            }
            if (sequence.size == 1 && mark == MarkovMark2.PLAIN) {
                mark = MarkovMark2.ASSUMED
            }
            k = effK
            buildMark = mark
        }
    }

    /** 词表状态（按首次出现顺序）。 */
    fun states(): List<String> = states

    /** 构造回执三态：空序列 INVALID；单 token ASSUMED；加 k 越界 CLAMPED；其余 PLAIN。 */
    fun mark(): MarkovMark2 = buildMark

    /** 实测转移次数；词表外状态回 0。 */
    fun transitionCount(from: String, to: String): Long {
        if (from !in states || to !in states) return 0L
        return counts[from]?.get(to) ?: 0L
    }

    /** 整行转移回执；词表外源状态回 INVALID 空行。 */
    fun row(from: String): MarkovRow2 {
        if (states.isEmpty() || from !in states) {
            return MarkovRow2(from, 0L, emptyList(), 0.0, MarkovMark2.INVALID)
        }
        val total = rowTotals[from] ?: 0L
        val v = states.size
        val cells = states.map { to ->
            val c = counts[from]?.get(to) ?: 0L
            val p = when (smooth) {
                MarkovSmooth2.NONE -> if (total == 0L) 0.0 else c.toDouble() / total
                MarkovSmooth2.LAPLACE -> (c + 1).toDouble() / (total + v)
                MarkovSmooth2.ADD_K -> (c + k) / (total + k * v)
            }
            TransitionCell2(from, to, c, p, if (total == 0L) MarkovMark2.ASSUMED else MarkovMark2.PLAIN)
        }
        val sum = cells.sumOf { it.probability }
        val rowMark = if (total == 0L) MarkovMark2.ASSUMED else MarkovMark2.PLAIN
        return MarkovRow2(from, total, cells, sum, rowMark)
    }

    /** 单点转移概率；词表外源 / 目标回 0.0。 */
    fun probability(from: String, to: String): Double {
        if (from !in states || to !in states) return 0.0
        return row(from).cells.first { it.to == to }.probability
    }

    /**
     * 按转移概率降序取前 limit 条；同概率按目标状态字典序升序兜底，保证输出稳定。
     * limit <0 夹到 0；词表外源状态回空表。
     */
    fun predict(from: String, limit: Int): List<TransitionCell2> {
        if (from !in states) return emptyList()
        val capped = limit.coerceAtLeast(0)
        return row(from).cells
            .sortedWith(compareByDescending<TransitionCell2> { it.probability }.thenBy { it.to })
            .take(capped)
    }

    /**
     * 链合法性校验：空链直接不通过；出度非零行概率和须在容差内归 1；
     * 出度为零的状态记为吸收态提示，不判非法。
     */
    fun legality(): ChainLegality2 {
        if (states.isEmpty()) {
            return ChainLegality2(valid = false, stateCount = 0, edgeCount = 0,
                reasons = listOf("chain empty: no state observed"))
        }
        val reasons = mutableListOf<String>()
        var valid = true
        var edges = 0
        for (st in states) {
            val r = row(st)
            if (r.outgoing == 0L) {
                reasons.add("state '$st' has no outgoing transition")
            } else if (abs(r.rowProbabilitySum - 1.0) > LEGALITY_TOL) {
                valid = false
                reasons.add("state '$st' row probability sums to ${r.rowProbabilitySum}, not 1")
            }
            edges += r.cells.count { it.count > 0 }
        }
        if (edges == 0) {
            valid = false
            reasons.add("no transition edge observed: chain cannot advance")
        }
        return ChainLegality2(valid = valid, stateCount = states.size, edgeCount = edges, reasons = reasons)
    }

    private companion object {
        /** 加 k 上界：超出夹回，避免调用方误传巨大权重压垮概率行。 */
        const val K_MAX_K: Double = 100.0

        /** 概率行归一模容差：浮点累加误差在此内视为 1。 */
        const val LEGALITY_TOL: Double = 1e-9
    }
}
