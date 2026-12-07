package io.legado.app.core.host.glowweight

/**
 * 双权重排序 Host：min-max 归一化后按方案加权，输出名次与贡献分解。
 * 纯函数：同一灯盏列表、同一方案重复排序结果一致；除零与空表均有兜底。
 */
class GlowWeightHost {

    /**
     * 全量排序。
     *
     * 归一化口径：透光率越高越好；耗纸量越低越好，故省纸段取耗纸归一值的补。
     * 得分 = 透光权重 × 透光归一 + 省纸权重 × 省纸归一。
     */
    fun rank(lamps: List<GlowLamp>, scheme: WeightScheme): List<ScoreEntry> {
        if (lamps.isEmpty()) {
            return emptyList()
        }
        val lightValues = lamps.map { sanitizeLight(it.transmittance) }
        val paperValues = lamps.map { sanitizePaper(it.paperCost) }
        val lightMin = lightValues.minOrNull() ?: 0.0
        val lightMax = lightValues.maxOrNull() ?: 0.0
        val paperMin = paperValues.minOrNull() ?: 0.0
        val paperMax = paperValues.maxOrNull() ?: 0.0

        val entries = lamps.mapIndexed { index, lamp ->
            val lightNorm = normalize(lightValues[index], lightMin, lightMax)
            val paperNorm = normalize(paperValues[index], paperMin, paperMax)
            val paperSave = 1.0 - paperNorm

            val lightTerm = scheme.lightWeight * lightNorm
            val paperTerm = scheme.paperWeight * paperSave
            val score = lightTerm + paperTerm

            val shares = splitShares(lightTerm, paperTerm, scheme)
            ScoreEntry(
                rank = 0,
                score = score,
                lightShare = shares.first,
                paperShare = shares.second,
                lamp = lamp
            )
        }

        // 名次按得分降序；并列时按灯名升序破并列，保证同输入名次确定。
        val ordered = entries.sortedWith(
            compareByDescending<ScoreEntry> { it.score }.thenBy { it.lamp.label }
        )
        return ordered.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }

    /**
     * TopK 截取：k ≤ 0 返回空表；k 超过灯盏数时返回全量，不抛异常。
     */
    fun topK(lamps: List<GlowLamp>, scheme: WeightScheme, k: Int): List<ScoreEntry> {
        if (k <= 0) {
            return emptyList()
        }
        return rank(lamps, scheme).take(k)
    }

    /**
     * min-max 归一化到 0..1。
     * 极差为零（全表同值）时回落 0.5：既不偏向透光也不偏向省纸，
     * 避免分母为零；这是除零保护，不是数据缺失。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        val span = max - min
        if (span <= 0.0) {
            return 0.5
        }
        val clipped = value.coerceIn(min, max)
        return (clipped - min) / span
    }

    /**
     * 贡献占比拆分：透光段、省纸段各自占总分比例。
     * 总分接近零时按权重占比平分，避免零分条目占比失真为零；
     * 两段占比之和恒为 1（容差内）。
     */
    private fun splitShares(
        lightTerm: Double,
        paperTerm: Double,
        scheme: WeightScheme
    ): Pair<Double, Double> {
        val total = lightTerm + paperTerm
        if (total <= 0.0) {
            val wSum = scheme.lightWeight + scheme.paperWeight
            if (wSum <= 0.0) {
                return 0.5 to 0.5
            }
            return scheme.lightWeight / wSum to scheme.paperWeight / wSum
        }
        return lightTerm / total to paperTerm / total
    }

    /** 透光率清洗：非有限值按最差（0）处理，不把 NaN 带进归一化。 */
    private fun sanitizeLight(value: Double): Double =
        if (value.isFinite()) value.coerceIn(0.0, 1.0) else 0.0

    /** 耗纸量清洗：非有限值按最费纸（1）处理，省纸段自然排后。 */
    private fun sanitizePaper(value: Double): Double =
        if (value.isFinite()) value.coerceIn(0.0, 1.0) else 1.0

    /**
     * 归一化视图：复用排序的归一与加权口径，补充分段信息。
     * 视图顺序与排序名次一致，便于榜单逐条对照通透度与省纸度。
     */
    fun views(lamps: List<GlowLamp>, scheme: WeightScheme): List<LampView> {
        if (lamps.isEmpty()) {
            return emptyList()
        }
        val lightValues = lamps.map { sanitizeLight(it.transmittance) }
        val paperValues = lamps.map { sanitizePaper(it.paperCost) }
        val lightMin = lightValues.minOrNull() ?: 0.0
        val lightMax = lightValues.maxOrNull() ?: 0.0
        val paperMin = paperValues.minOrNull() ?: 0.0
        val paperMax = paperValues.maxOrNull() ?: 0.0
        val ordered = rank(lamps, scheme)
        return ordered.map { entry ->
            val index = lamps.indexOf(entry.lamp)
            val lightNorm = normalize(lightValues[index], lightMin, lightMax)
            val paperSave = 1.0 - normalize(paperValues[index], paperMin, paperMax)
            LampView(
                label = entry.lamp.label,
                lightNorm = lightNorm,
                paperSave = paperSave,
                score = entry.score,
                band = ScoreBand.ofScore(entry.score)
            )
        }
    }

    /**
     * 候选筛选：透光率达标且耗纸不超线才入选。
     * 阈值取模型层常量；非有限值按最差清洗后再判，不抛异常。
     */
    fun eligible(lamps: List<GlowLamp>): List<GlowLamp> {
        return lamps.filter {
            sanitizeLight(it.transmittance) >= ELIGIBLE_MIN_LIGHT &&
                sanitizePaper(it.paperCost) <= ELIGIBLE_MAX_PAPER
        }
    }

    /** 条目得分分段：对外落段口径统一走 ScoreBand，避免各处自写阈值。 */
    fun bandOf(entry: ScoreEntry): ScoreBand = ScoreBand.ofScore(entry.score)

    /**
     * 候选内 TopK：先按阈值筛候选，再在候选里排序取前 K。
     * 候选为空时返回空表；K ≤ 0 同样返回空表，不抛异常。
     */
    fun eligibleTopK(lamps: List<GlowLamp>, scheme: WeightScheme, k: Int): List<ScoreEntry> {
        if (k <= 0) {
            return emptyList()
        }
        return topK(eligible(lamps), scheme, k)
    }

    /**
     * 两方案名次差：省纸方案名次减去均衡方案名次。
     * 正值表示省纸方案里排名靠后（更费纸），负值表示排名靠前（更省纸）。
     */
    fun rankDelta(lamps: List<GlowLamp>): Map<String, Int> {
        if (lamps.isEmpty()) {
            return emptyMap()
        }
        val balanced = rank(lamps, WeightScheme.BALANCED).associateBy { it.lamp.label }
        val saving = rank(lamps, WeightScheme.PAPER_SAVING).associateBy { it.lamp.label }
        return lamps.associate { lamp ->
            val a = balanced[lamp.label]?.rank ?: 0
            val b = saving[lamp.label]?.rank ?: 0
            lamp.label to (b - a)
        }
    }
}
