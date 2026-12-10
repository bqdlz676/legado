package io.legado.app.core.host.hourglassweight

/**
 * 双权重排序 Host：剔非法 → 双段归一 → 加权打分 → 平局决胜 → TopK 夹取。
 * 全程纯数值计算，不抛异常；非法条目带原因进入 dropped 清单。
 */
class WeightHost {

    /**
     * 排序主入口。
     * 先剔非法再归一加权，剔除件单独留档不进排序，避免坏值拉偏本组极值基准与总分。
     * @param records 待排漏壶记录
     * @param scheme 权重方案（均衡 / 精度优先）
     * @param topK 期望取回的前几名；越界自动夹到有效条目数内
     */
    fun evaluate(
        records: List<WeightRecord>,
        scheme: WeightScheme,
        topK: Int
    ): WeightConclusion {
        // 空输入直接出 EMPTY 结论，避免在空表上做归一极值查找。
        if (records.isEmpty()) {
            return WeightConclusion(
                code = WeightCode.EMPTY,
                scheme = scheme,
                entries = emptyList(),
                topK = emptyList(),
                dropped = emptyList(),
                precisionWeight = scheme.precisionWeight,
                durationWeight = scheme.durationWeight
            )
        }

        // 逐条校验：合法条目入桶，非法条目记原因剔除，两类各自成表。
        val valid = ArrayList<WeightRecord>()
        val dropped = ArrayList<DroppedRecord>()
        for (record in records) {
            val reason = rejectReason(record)
            if (reason == null) {
                valid.add(record)
            } else {
                dropped.add(DroppedRecord(record.id.ifBlank { "未命名" }, reason))
            }
        }

        // 全非法：结论记 ALL_INVALID，有效表与 TopK 均为空，只回剔除清单。
        if (valid.isEmpty()) {
            return WeightConclusion(
                code = WeightCode.ALL_INVALID,
                scheme = scheme,
                entries = emptyList(),
                topK = emptyList(),
                dropped = dropped,
                precisionWeight = scheme.precisionWeight,
                durationWeight = scheme.durationWeight
            )
        }

        // 本组极值：精度取误差最小/最大，时长取最短/最长；退化常数在归一函数内兜底。
        val minErr = valid.minOf { it.accuracyError }
        val maxErr = valid.maxOf { it.accuracyError }
        val minDur = valid.minOf { it.durationHours }
        val maxDur = valid.maxOf { it.durationHours }

        // 逐条打分：精度段与时长段分别归一后按方案权重合成总分，并分解两段贡献占比。
        val entries = valid.map { record ->
            val p = WeightGuard.normalizePrecision(record.accuracyError, minErr, maxErr)
            val d = WeightGuard.normalizeDuration(record.durationHours, minDur, maxDur)
            val pPart = scheme.precisionWeight * p
            val dPart = scheme.durationWeight * d
            val composite = pPart + dPart
            val share = WeightGuard.shares(pPart, dPart, composite)
            WeightEntry(
                id = record.id,
                precisionScore = p,
                durationScore = d,
                composite = composite,
                precisionShare = share.first,
                durationShare = share.second,
                scheme = scheme
            )
        }

        // 排序：总分降序；平局先比精度分，再比时长分，最后按标识字典序，保证结果唯一可复现。
        val sorted = entries.sortedWith(
            compareByDescending<WeightEntry> { it.composite }
                .thenByDescending { it.precisionScore }
                .thenByDescending { it.durationScore }
                .thenBy { it.id }
        )

        // TopK 夹取：负数按 0 处理，超过有效条数按有效条数处理，不抛越界异常。
        val k = topK.coerceIn(0, sorted.size)
        val top = sorted.subList(0, k)

        return WeightConclusion(
            code = WeightCode.OK,
            scheme = scheme,
            entries = sorted,
            topK = top,
            dropped = dropped,
            precisionWeight = scheme.precisionWeight,
            durationWeight = scheme.durationWeight
        )
    }

    /** 取方案权重对：返回 (精度权重, 时长权重)，供注记展示双段配比。 */
    fun weightsOf(scheme: WeightScheme): Pair<Double, Double> =
        scheme.precisionWeight to scheme.durationWeight

    /** 方案中文名转写；复用模型层 label，保持文案单一来源。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label()

    /** 按标识取回排序条目；不存在返回 null，由调用方判空，不抛异常。 */
    fun findById(entries: List<WeightEntry>, id: String): WeightEntry? =
        entries.firstOrNull { it.id == id }

    /** 生成本组归一化极值区间；有效表为空时各界回 0。 */
    fun normalRange(records: List<WeightRecord>): WeightNormalRange {
        val valid = records.filter { WeightGuard.isValid(it) }
        if (valid.isEmpty()) {
            return WeightNormalRange(0.0, 0.0, 0.0, 0.0)
        }
        return WeightNormalRange(
            minError = valid.minOf { it.accuracyError },
            maxError = valid.maxOf { it.accuracyError },
            minDuration = valid.minOf { it.durationHours },
            maxDuration = valid.maxOf { it.durationHours }
        )
    }

    /** 非法原因排查：返回 null 表示合法；顺序为先标识、再误差、再时长。 */
    private fun rejectReason(record: WeightRecord): String? {
        if (record.id.isBlank()) return "标识为空"
        if (!record.accuracyError.isFinite() || record.accuracyError < 0.0) {
            return "计时误差非有限或为负"
        }
        if (!record.durationHours.isFinite() || record.durationHours < 0.0) {
            return "连续时长非有限或为负"
        }
        return null
    }
}
