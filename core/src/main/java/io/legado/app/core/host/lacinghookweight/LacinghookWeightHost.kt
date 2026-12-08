package io.legado.app.core.host.lacinghookweight

/**
 * 双权重排序宿主。
 * 纹样数与换板耗时双权重打分，输出全量排序与 TopK，并逐条给出归一化值、贡献额与占比；
 * 全程不抛异常。
 */
class LacinghookWeightHost {

    /**
     * 主入口：按指定方案排序并截取 TopK。
     * 适用条件：items 可为空；k 为非负整数，越界自动夹到合法区间。
     * 为什么清洗、归一与并列兜底收口在本方法：脏值归零、min-max 缩分与标识次序只随本入口固定，
     * 外部不就地改分量口径，保证同一份输入重复排序名次与入选名单一致，空清单回确定空结果。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, k: Int): WeightResult {
        if (items.isEmpty()) {
            return WeightResult(emptyList(), emptyList(), scheme.code, scheme.label,
                scheme.patternWeight, scheme.timeWeight, 0)
        }
        // 先清洗非法分量：负纹样数归零，非有限耗时回退 0.0，避免脏值进入归一化。
        val clean = items.map { sanitize(it) }
        val normPattern = normalize(clean.map { it.patterns.toDouble() })
        val normTime = normalize(clean.map { it.swapSeconds })

        val scored = clean.mapIndexed { index, item ->
            buildEntry(item, normPattern[index], normTime[index], scheme)
        }.sortedWith(
            // 得分降序；同分按标识升序，保证同一份输入每次排序结果稳定可复现。
            compareByDescending<RankedEntry> { it.score }.thenBy { it.id }
        ).mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        val safeK = k.coerceIn(0, scored.size)
        val topK = if (safeK == 0) emptyList() else scored.take(safeK)
        return WeightResult(
            entries = scored,
            topK = topK,
            schemeCode = scheme.code,
            schemeLabel = scheme.label,
            patternWeight = scheme.patternWeight,
            timeWeight = scheme.timeWeight,
            totalCount = scored.size
        )
    }

    /**
     * 归一化：min-max 缩到 [0,1]。
     * 为什么这样算：双权重打分要求两个分量量纲一致，min-max 后高纹样、低耗时才有可比基线。
     * 退化条件：全体等值时分母为 0，不取 0（会让该段贡献整段消失），改取中性 0.5，
     * 让等值条目在两段上平分话语权，符合“无差异即中性”的口径。
     */
    private fun normalize(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val span = max - min
        if (!span.isFinite() || span <= 0.0) {
            return values.map { NEUTRAL }
        }
        return values.map { ((it - min) / span).coerceIn(0.0, 1.0) }
    }

    /**
     * 构造单条排序条目与贡献分解。
     * 耗时是成本项：归一化后取反向（1 - normTime）计入得分，越省时贡献越高；
     * 上报的耗时段占比仍按反向贡献拆分，便于审计得分来源。
     * 贡献分母为 0 时两段各记 0.5，避免除零与空占比。
     */
    private fun buildEntry(
        item: WeightItem,
        normPattern: Double,
        normTime: Double,
        scheme: WeightScheme
    ): RankedEntry {
        val patternContrib = scheme.patternWeight * normPattern
        val timeContrib = scheme.timeWeight * (1.0 - normTime)
        val score = patternContrib + timeContrib
        val denom = patternContrib + timeContrib
        val patternShare: Double
        val timeShare: Double
        if (denom <= 0.0) {
            patternShare = NEUTRAL
            timeShare = NEUTRAL
        } else {
            patternShare = patternContrib / denom
            timeShare = timeContrib / denom
        }
        return RankedEntry(
            rank = 0,
            id = item.id,
            score = score,
            normPattern = normPattern,
            normTime = normTime,
            patternContrib = patternContrib,
            timeContrib = timeContrib,
            patternShare = patternShare,
            timeShare = timeShare,
            rawPatterns = item.patterns,
            rawSwapSeconds = item.swapSeconds
        )
    }

    /** 取 TopK 标识列表，供名单比对与上层直接渲染；空结果返回空列表。 */
    fun topKIds(result: WeightResult): List<String> {
        return result.topK.map { it.id }
    }

    /**
     * 查指定标识的名次；未入选全量表返回 -1。
     * 为什么单独提供：上层常按标识反查排名，避免遍历方自己写排序假设。
     */
    fun rankOf(result: WeightResult, id: String): Int {
        return result.entries.firstOrNull { it.id == id }?.rank ?: -1
    }

    /** 两条目得分比较：前者高返回正，持平返回 0，后者高返回负，供外部稳定排序复用。 */
    fun compareScore(left: RankedEntry, right: RankedEntry): Int {
        return left.score.compareTo(right.score)
    }

    /** 判断标识是否在 TopK 名单内；空结果一律返回 false。 */
    fun isInTopK(result: WeightResult, id: String): Boolean {
        return result.topK.any { it.id == id }
    }

    /** 全量条目数：与 totalCount 同源，供上层不取结果对象时快速读取。 */
    fun entryCount(result: WeightResult): Int {
        return result.entries.size
    }

    /** 对外暴露清洗后的条目：供复用同一套脏值口径，避免调用方各自实现归零规则。 */
    fun cleanItem(item: WeightItem): WeightItem {
        return sanitize(item)
    }

    /** 清洗单条入参：纹样数负整数归零；耗时非有限或负值回退 0.0，保留原始标识。 */
    private fun sanitize(item: WeightItem): WeightItem {
        val safePatterns = if (item.patterns < 0) 0 else item.patterns
        val safeSwap = if (!item.swapSeconds.isFinite() || item.swapSeconds < 0.0) {
            0.0
        } else {
            item.swapSeconds
        }
        return WeightItem(item.id, safePatterns, safeSwap)
    }

    companion object {
        /** 中性归一化值：全体等值或贡献为 0 时使用。 */
        private const val NEUTRAL = 0.5
    }
}
