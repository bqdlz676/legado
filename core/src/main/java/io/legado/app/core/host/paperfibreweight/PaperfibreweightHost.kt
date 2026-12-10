package io.legado.app.core.host.paperfibreweight

/**
 * 纸样双权重排序器：纯函数打分排序，不碰平台与 IO。
 * 非法纸样剔除出榜；TopK 按名次截断；贡献分解保留到每条目。
 */
class PaperfibreweightHost {

    /** 单样校验：编号非空、两项指标有限且落在 0 到 100；非法样不进榜单。 */
    fun validate(sample: PaperfibreSample): Int {
        if (sample.sampleId.isBlank()) {
            return PaperfibreCode.ERR_EMPTY_ID
        }
        if (!sample.inkDemand.isFinite() || !sample.fibreStrength.isFinite()) {
            return PaperfibreCode.ERR_NONFINITE
        }
        if (sample.inkDemand < PaperfibreRef.MIN_VALUE ||
            sample.inkDemand > PaperfibreRef.MAX_VALUE ||
            sample.fibreStrength < PaperfibreRef.MIN_VALUE ||
            sample.fibreStrength > PaperfibreRef.MAX_VALUE
        ) {
            return PaperfibreCode.ERR_RANGE
        }
        return PaperfibreCode.OK
    }

    /** 校验文案：按错误码给一句短说明，供剔除清单逐条标注原因。 */
    fun validateMessage(sample: PaperfibreSample): String {
        return explain(validate(sample))
    }

    /** 归一化：指标除参考上界折到 0..1；越界值先夹回区间，避免分数外溢。 */
    fun normalize(value: Double): Double {
        return value.coerceIn(PaperfibreRef.MIN_VALUE, PaperfibreRef.MAX_VALUE) / PaperfibreRef.REF_CAP
    }

    /** 归一化分量：返墨量归一值与纤维归一值，供分解图直接取用，不再重复除上界。 */
    fun normalizedParts(sample: PaperfibreSample): Pair<Double, Double> {
        return normalize(sample.inkDemand) to normalize(sample.fibreStrength)
    }

    /** 贡献分解：墨量分量与纤维分量分别算出；两者相加即总分，便于上层拆给雷达图。 */
    fun decompose(sample: PaperfibreSample, scheme: WeightScheme): Pair<Double, Double> {
        val (inkNorm, fibreNorm) = normalizedParts(sample)
        val inkPart = scheme.inkWeight * inkNorm
        val fibrePart = scheme.fibreWeight * fibreNorm
        return inkPart to fibrePart
    }

    /** 总分：墨量分量加纤维分量；权重和为 1，分数天然落在 0..1。 */
    fun scoreOf(sample: PaperfibreSample, scheme: WeightScheme): Double {
        val (inkPart, fibrePart) = decompose(sample, scheme)
        return inkPart + fibrePart
    }

    /** 墨量占比：墨量分量除以总分；总分归零时占比记 0，避免除零出 NaN。 */
    fun inkShareOf(inkPart: Double, fibrePart: Double): Double {
        val total = inkPart + fibrePart
        if (total <= 0.0) {
            return 0.0
        }
        return inkPart / total
    }

    /** TopK 截断：K 小于等于 0 返空榜；K 大于样数时返全榜，不抛越界。 */
    fun topK(entries: List<RankedEntry>, k: Int): List<RankedEntry> {
        if (k <= 0) {
            return emptyList()
        }
        return entries.take(k.coerceAtMost(entries.size))
    }

    /** 合格样过滤：总分不低于定标分数线的样才进推荐榜；空榜时返空列表。 */
    fun filterPassing(entries: List<RankedEntry>): List<RankedEntry> {
        return entries.filter { it.score >= PaperfibreRef.PASS_SCORE }
    }

    /** 有效样计数：校验通过的样数；供批量口径核对剔除比例。 */
    fun validSampleCount(samples: List<PaperfibreSample>): Int {
        return samples.count { validate(it) == PaperfibreCode.OK }
    }

    /** 可用方案序列：两套权重固定列出，上层切换器直接遍历，不必翻枚举。 */
    fun schemes(): List<WeightScheme> = WeightScheme.values().toList()

    /** 按文案取方案：上层传入方案标签时反查枚举；查不到兜底均衡方案，保证口径确定。 */
    fun schemeByLabel(label: String): WeightScheme {
        return WeightScheme.values().firstOrNull { it.label == label }
            ?: WeightScheme.BALANCED
    }

    /** 方案总数：固定两套，供切换器显示可选权重份数。 */
    fun schemeCount(): Int = WeightScheme.values().size

    /** 条目人读短句：编号、名次、总分与墨量占比拼成一行，供榜单卡片展示。 */
    fun describe(entry: RankedEntry): String {
        return "#${entry.rank} ${entry.sampleId}｜总分%.2f｜墨量占比%.0f%%"
            .format(entry.score, entry.inkShare * 100.0)
    }

    /** 主排序入口：先剔非法样，再按总分降序、编号升序做次排序，最后打名次并截 TopK。 */
    fun rank(
        samples: List<PaperfibreSample>,
        scheme: WeightScheme,
        k: Int
    ): PaperfibreRankResult {
        val valid = samples.filter { validate(it) == PaperfibreCode.OK }
        if (valid.isEmpty()) {
            return PaperfibreRankResult(
                entries = emptyList(),
                topK = emptyList(),
                schemeLabel = scheme.label,
                errorCode = PaperfibreCode.ERR_RANGE,
                message = explain(PaperfibreCode.ERR_RANGE)
            )
        }
        val ordered = valid.sortedWith(
            compareByDescending<PaperfibreSample> { scoreOf(it, scheme) }
                .thenBy { it.sampleId }
        )
        val entries = ordered.mapIndexed { index, sample ->
            val (inkPart, fibrePart) = decompose(sample, scheme)
            val score = inkPart + fibrePart
            RankedEntry(
                sampleId = sample.sampleId,
                score = score,
                inkPart = inkPart,
                fibrePart = fibrePart,
                inkShare = inkShareOf(inkPart, fibrePart),
                rank = index + 1
            )
        }
        return PaperfibreRankResult(
            entries = entries,
            topK = topK(entries, k),
            schemeLabel = scheme.label,
            errorCode = PaperfibreCode.OK,
            message = "ok"
        )
    }

    /** 错误码文案：非法路径也给确定短句，文案非空。 */
    fun explain(code: Int): String = when (code) {
        PaperfibreCode.ERR_NONFINITE -> "纸样指标非有限值"
        PaperfibreCode.ERR_RANGE -> "纸样指标越界或无有效样"
        PaperfibreCode.ERR_EMPTY_ID -> "纸样编号为空"
        PaperfibreCode.OK -> "正常"
        else -> "未知错误码"
    }
}
