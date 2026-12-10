package io.legado.app.core.host.plumbdropweight

/**
 * 双权重排序宿主：按可弹线长与耗墨量给斗具打分，输出 TopK 与逐条贡献分解。
 * 两项指标方向相反：线长越高越好，耗墨越低越好；先各自归一，再加权求和。
 * 不接平台依赖；样本为零或字段非法时返回空 TopK 与非法编号清单，不抛异常。
 */
class PlumbdropweightHost {

    /**
     * 排序主入口：过滤非法条目后归一、打分、降序取 TopK。
     * 非法口径：编号为空、线长或耗墨非有限、任一项为负，都进 invalidIds 不参评。
     */
    fun rank(
        items: List<PlumbdropweightItem>,
        scheme: PlumbdropweightScheme,
        topK: Int
    ): PlumbdropweightRanking {
        val valid = mutableListOf<PlumbdropweightItem>()
        val invalidIds = mutableListOf<String>()
        for (item in items) {
            val lengthOk = item.paintableLength.isFinite() && item.paintableLength >= 0.0
            val inkOk = item.inkConsumption.isFinite() && item.inkConsumption >= 0.0
            if (item.id.isBlank() || !lengthOk || !inkOk) {
                invalidIds.add(item.id.ifBlank { "未编号" })
            } else {
                valid.add(item)
            }
        }

        val maxLength = valid.maxOrNullLength()
        val maxInk = valid.maxOrNullInk()
        val scored = valid.map { scoreItem(it, scheme, maxLength, maxInk) }
        val ordered = scored.sortedWith(
            compareByDescending<PlumbdropweightScored> { it.score }.thenBy { it.id }
        )
        val take = if (topK <= 0) 0 else topK
        val top = ordered.take(take)

        return PlumbdropweightRanking(
            top = top,
            total = items.size,
            invalidIds = invalidIds.toList(),
            schemeLabel = scheme.label,
            requestedTopK = topK
        )
    }

    /**
     * 单条打分：线长归一到批次最大值，耗墨用“省墨率”反向后归一。
     * 省墨率 = 1 - 耗墨/最大耗墨；最大值为零时整体退回 0，避免除零与负占比。
     * 贡献占比 = 该权重分量 ÷ 总分；总分为零时两个占比都落 0，不出现 0/0。
     */
    private fun scoreItem(
        item: PlumbdropweightItem,
        scheme: PlumbdropweightScheme,
        maxLength: Double,
        maxInk: Double
    ): PlumbdropweightScored {
        val normLine = if (maxLength > PlumbdropweightConst.ZERO_GUARD) {
            item.paintableLength / maxLength
        } else {
            0.0
        }
        val normInkInv = if (maxInk > PlumbdropweightConst.ZERO_GUARD) {
            val raw = 1.0 - item.inkConsumption / maxInk
            raw.coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val linePart = scheme.lineWeight * normLine
        val inkPart = scheme.inkWeight * normInkInv
        val score = linePart + inkPart
        val lineShare = if (score > PlumbdropweightConst.ZERO_GUARD) linePart / score else 0.0
        val inkShare = if (score > PlumbdropweightConst.ZERO_GUARD) inkPart / score else 0.0
        return PlumbdropweightScored(
            id = item.id,
            score = score,
            lineShare = lineShare,
            inkShare = inkShare,
            paintableLength = item.paintableLength,
            inkConsumption = item.inkConsumption,
            schemeLabel = scheme.label
        )
    }

    /** 批次最大线长；空批次落 0，不调用 maxOf 触发空集合异常。 */
    private fun List<PlumbdropweightItem>.maxOrNullLength(): Double {
        if (isEmpty()) return 0.0
        return maxOf { it.paintableLength }
    }

    /** 批次最大耗墨；空批次落 0，作为省墨率归一的分母保护。 */
    private fun List<PlumbdropweightItem>.maxOrNullInk(): Double {
        if (isEmpty()) return 0.0
        return maxOf { it.inkConsumption }
    }

    /**
     * 同一批条目换方案再排：用于对照两套权重下名次是否翻转。
     * 为什么独立成方法：调用方要的是对照结果，不是重写一遍 rank 入参。
     */
    fun switchScheme(
        items: List<PlumbdropweightItem>,
        from: PlumbdropweightScheme,
        to: PlumbdropweightScheme,
        topK: Int
    ): PlumbdropweightRanking {
        return rank(items, to, topK)
    }

    /**
     * 输出全量打分表（不取 TopK）：供复核查看每条斗具的归一值与得分。
     * 非法条目不进表，编号留痕由 Ranking.invalidIds 承担。
     */
    fun fullTable(items: List<PlumbdropweightItem>, scheme: PlumbdropweightScheme): List<PlumbdropweightScored> {
        val valid = items.filter { isUsable(it) }
        val maxLength = valid.maxOrNullLength()
        val maxInk = valid.maxOrNullInk()
        return valid.map { scoreItem(it, scheme, maxLength, maxInk) }
    }

    /**
     * 两条斗具对照：返回得分差与胜方。
     * 得分高者胜；并列时编号靠前的一方记为胜方，差值落零。
     */
    fun compareTwo(
        first: PlumbdropweightItem,
        second: PlumbdropweightItem,
        scheme: PlumbdropweightScheme
    ): PlumbdropweightComparison {
        val batch = listOf(first, second)
        val scored = fullTable(batch, scheme)
        val left = scored.firstOrNull { it.id == first.id }
        val right = scored.firstOrNull { it.id == second.id }
        if (left == null || right == null) {
            return PlumbdropweightComparison(first.id, second.id, 0.0, scheme.label)
        }
        val margin = left.score - right.score
        return when {
            margin > 0.0 -> PlumbdropweightComparison(left.id, right.id, margin, scheme.label)
            margin < 0.0 -> PlumbdropweightComparison(right.id, left.id, -margin, scheme.label)
            else -> PlumbdropweightComparison(left.id, right.id, 0.0, scheme.label)
        }
    }

    /**
     * 归一明细：返回每条的线长归一与省墨归一中间值。
     * 适用条件：复核贡献分解时调用，原始条目仍由入参持有，这里不改写。
     */
    fun normalizedRows(items: List<PlumbdropweightItem>): List<PlumbdropweightNormalized> {
        val valid = items.filter { isUsable(it) }
        val maxLength = valid.maxOrNullLength()
        val maxInk = valid.maxOrNullInk()
        return valid.map { item ->
            val normLine = if (maxLength > PlumbdropweightConst.ZERO_GUARD) {
                item.paintableLength / maxLength
            } else {
                0.0
            }
            val normInkInv = if (maxInk > PlumbdropweightConst.ZERO_GUARD) {
                (1.0 - item.inkConsumption / maxInk).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            PlumbdropweightNormalized(
                id = item.id,
                normLine = normLine,
                normInkInv = normInkInv,
                paintableLength = item.paintableLength,
                inkConsumption = item.inkConsumption
            )
        }
    }

    /** 方案权重一览：返回线长权重与耗墨权重，供注记标明当前口径。 */
    fun schemeWeights(scheme: PlumbdropweightScheme): Pair<Double, Double> {
        return scheme.lineWeight to scheme.inkWeight
    }

    /** 只取 TopK 编号序列：注记排版要名次时不必展开整条打分结果。 */
    fun topIds(items: List<PlumbdropweightItem>, scheme: PlumbdropweightScheme, topK: Int): List<String> {
        return rank(items, scheme, topK).top.map { it.id }
    }

    /** 条目是否可参评：编号非空、两项量纲有限且非负，与 rank 内过滤口径一致。 */
    private fun isUsable(item: PlumbdropweightItem): Boolean {
        val lengthOk = item.paintableLength.isFinite() && item.paintableLength >= 0.0
        val inkOk = item.inkConsumption.isFinite() && item.inkConsumption >= 0.0
        return item.id.isNotBlank() && lengthOk && inkOk
    }
}
