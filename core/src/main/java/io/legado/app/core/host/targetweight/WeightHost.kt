package io.legado.app.core.host.targetweight

/**
 * 射手双权重排序执行层（weight 包）。
 * 纯函数、无平台依赖；空册返回空条目结果，不抛、不 null。
 */
class WeightHost {

    /**
     * 按指定方案排序并截 TopK。
     * 归一化在同册内完成：张力以册内最大值为分母，环数以满环 10 为分母；
     * 这样不同弓力的一册人可比，跨册比较不在本层口径内。
     */
    fun rank(shooters: List<Shooter>, scheme: WeightScheme, topK: Int): RankingResult {
        val cleaned = shooters.map { sanitize(it) }
        if (cleaned.isEmpty()) {
            return RankingResult(emptyList(), scheme, topK, 0)
        }
        val maxTension = cleaned.maxOfOrNull { it.tensionKgf } ?: 0.0
        val scored = cleaned.map { shooter ->
            val normT = normalizeTension(shooter.tensionKgf, maxTension)
            val normR = normalizeRing(shooter.ringScore)
            val tensionShare = scheme.tensionWeight * normT
            val ringShare = scheme.ringWeight * normR
            val total = tensionShare + ringShare
            WeightEntry(
                rank = 0,
                shooter = shooter,
                totalScore = round4(total),
                tensionShare = round4(tensionShare),
                ringShare = round4(ringShare)
            )
        }
        val sorted = scored.sortedWith(compareByDescending<WeightEntry> { it.totalScore }.thenBy { it.shooter.id })
        val numbered = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        val effectiveK = resolveK(topK, cleaned.size)
        val top = numbered.take(effectiveK)
        return RankingResult(entries = top, scheme = scheme, requestedTopK = topK, cohortSize = cleaned.size)
    }

    /**
     * 两套方案对同一册的名次对照。用于看出换权重后谁上浮、谁回落；
     * 对照按射手 id 对齐，缺项记 -1。
     */
    fun schemeFaceoff(shooters: List<Shooter>): Map<String, Pair<Int, Int>> {
        val first = rank(shooters, WeightScheme.TENSION_FORWARD, 0)
        val second = rank(shooters, WeightScheme.RING_FORWARD, 0)
        val firstRank = first.entries.associate { it.shooter.id to it.rank }
        val secondRank = second.entries.associate { it.shooter.id to it.rank }
        return shooters.associate { shooter ->
            shooter.id to (
                (firstRank[shooter.id] ?: -1) to (secondRank[shooter.id] ?: -1)
            )
        }
    }

    /**
     * 双方案对照明细行。名次之外再带两套总分，便于台账直接画对照榜。
     */
    fun schemeFaceoffRows(shooters: List<Shooter>): List<SchemeFaceoffRow> {
        val tension = rank(shooters, WeightScheme.TENSION_FORWARD, 0)
        val ring = rank(shooters, WeightScheme.RING_FORWARD, 0)
        val tensionMap = tension.entries.associate { it.shooter.id to it }
        val ringMap = ring.entries.associate { it.shooter.id to it }
        return shooters.map { shooter ->
            val t = tensionMap[shooter.id]
            val r = ringMap[shooter.id]
            SchemeFaceoffRow(
                shooterId = shooter.id,
                tensionRank = t?.rank ?: -1,
                ringRank = r?.rank ?: -1,
                tensionScore = t?.totalScore ?: 0.0,
                ringScore = r?.totalScore ?: 0.0
            )
        }
    }

    /**
     * 入册记录清洗：环数夹回 0–10，张力兜为非负有限值。
     * 清洗不改名不改 id，保证后续名次兜底与对照对齐用同一标识。
     */
    fun sanitize(shooter: Shooter): Shooter {
        val safeTension = if (shooter.tensionKgf.isNaN() || shooter.tensionKgf.isInfinite() || shooter.tensionKgf < 0.0) {
            0.0
        } else {
            shooter.tensionKgf
        }
        val clampedRing = when {
            shooter.ringScore < WeightSpec.RING_MIN -> WeightSpec.RING_MIN
            shooter.ringScore > WeightSpec.RING_MAX -> WeightSpec.RING_MAX
            else -> shooter.ringScore
        }
        return shooter.copy(tensionKgf = safeTension, ringScore = clampedRing)
    }

    /**
     * 记录合法性注记。返回问题文案列表，空列表表示可直接入册；
     * 不抛异常，问题在台账层标注而不是阻断整批排序。
     */
    fun validate(shooter: Shooter): List<String> {
        val issues = mutableListOf<String>()
        if (shooter.ringScore < WeightSpec.RING_MIN || shooter.ringScore > WeightSpec.RING_MAX) {
            issues.add("环数 ${shooter.ringScore} 越界，夹回 ${WeightSpec.RING_MIN}–${WeightSpec.RING_MAX}")
        }
        if (shooter.tensionKgf.isNaN() || shooter.tensionKgf.isInfinite() || shooter.tensionKgf < 0.0) {
            issues.add("张力非法，兜为 0")
        }
        if (shooter.id.isBlank()) {
            issues.add("标识为空，平分兜底可能失序")
        }
        return issues
    }

    /**
     * 分量分解：返回 (张力分量, 环数分量)。与条目内字段同源，
     * 单独抽出是为了统计层核对分解闭合时不必拆开条目字段。
     */
    fun scoreBreakdown(entry: WeightEntry): Pair<Double, Double> {
        return entry.tensionShare to entry.ringShare
    }

    /**
     * 榜单题名行：名次加姓名，供台账榜单直接落字。
     * 题名只取入榜条目，截断后的未入册者不出现在题名里。
     */
    fun leaderTitles(result: RankingResult): List<String> {
        return result.entries.map { entry -> "${entry.rank}. ${entry.shooter.name}" }
    }

    /** 张力归一：册内最大值非正说明全册弓力为零，归一值全部记 0，避免除零 */
    private fun normalizeTension(tension: Double, maxTension: Double): Double {
        if (maxTension <= 0.0) return 0.0
        return tension / maxTension
    }

    /** 环数归一：满环除数固定，与册内其他人无关，保证环数口径稳定 */
    private fun normalizeRing(ring: Int): Double {
        return ring / WeightSpec.RING_DIVISOR
    }

    /** K 值兜底：≤0 取全册；超过册长截到册长；TopK 不造名次空位 */
    private fun resolveK(requested: Int, cohortSize: Int): Int {
        if (requested <= 0) return cohortSize
        return if (requested > cohortSize) cohortSize else requested
    }

    /** 四位修约：总分比较到千分位足够，分项保留同精度便于复核加总 */
    private fun round4(value: Double): Double {
        return Math.round(value * 10000.0) / 10000.0
    }
}
