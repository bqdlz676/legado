package io.legado.app.core.host.noonweight

/**
 * 加权亮度排序计算器（纯 JVM 可单测）：按所选权重方案算得分、排序、出 TopK 与贡献分解。
 *
 * 确定性约定：得分降序；得分并列时段名字典序升序兜底，保证同一份输入多次排序结果一致。
 * 贡献百分比 = 条目得分 / 总分 × 100；总分为 0 时各条贡献记 0，不做除零。
 */
class NoonweightHost {

    /**
     * 主入口：对一批段条目按方案加权排序。
     * @param topK 希望返回的前 K 名；小于 1 判非法，大于条目数时取全部。
     */
    fun rank(entries: List<WeightEntry>, scheme: WeightScheme, topK: Int): WeightResult {
        // 空列表先兜住：没有条目就没有排序对象，回 EMPTY 确定结果。
        if (entries.isEmpty()) {
            return WeightResult.invalid(WeightCode.EMPTY, scheme, "条目列表为空")
        }
        if (topK < 1) {
            return WeightResult.invalid(WeightCode.BAD_TOPK, scheme, "TopK 必须 ≥1: $topK")
        }

        // 逐条校验：时长非法优先于光强非法，错误类别分开便于定位上游边界问题。
        val faultCode = validate(entries)
        if (faultCode != WeightCode.OK) {
            return WeightResult.invalid(faultCode, scheme, WeightCode.message(faultCode))
        }

        val scored = entries.map { entry ->
            WeightItem(
                segment = entry.segment,
                minutes = entry.minutes,
                intensity = entry.intensity,
                score = scoreOf(entry, scheme),
                contributionPct = 0.0,
            )
        }
        val total = scored.sumOf { it.score }

        // 回填贡献百分比：总分大于 0 才按比例摊；总分 0 全部记 0，避免 NaN 扩散。
        val withShare = scored.map { item ->
            item.copy(contributionPct = shareOf(item.score, total))
        }

        // 排序：得分降序，并列按段名升序；链式比较器保证确定性，不依赖输入顺序。
        val ordered = withShare.sortedWith(deterministicComparator())
        val k = topK.coerceAtMost(ordered.size)
        val top = ordered.take(k)

        return WeightResult(
            code = WeightCode.OK,
            scheme = scheme,
            items = ordered,
            topK = top,
            totalScore = total,
            note = "方案 ${scheme.display}，条目 ${ordered.size}，取前 $k",
        )
    }

    /** 整批校验：先时长后光强，错误类别分开回传。 */
    private fun validate(entries: List<WeightEntry>): Int {
        val minutesFault = entries.firstOrNull { !it.minutesValid() }
        if (minutesFault != null) return WeightCode.BAD_MINUTES
        val intensityFault = entries.firstOrNull { !it.intensityValid() }
        if (intensityFault != null) return WeightCode.BAD_INTENSITY
        return WeightCode.OK
    }

    /** 按方案取得分；方案切换只改这一处，排序与贡献逻辑复用。 */
    private fun scoreOf(entry: WeightEntry, scheme: WeightScheme): Double = when (scheme) {
        // 时长权重：得分即分钟数，反映持续久暂。
        WeightScheme.DURATION -> entry.minutes.toDouble()
        // 光强权重：得分即平均光强，反映亮度高低。
        WeightScheme.INTENSITY -> entry.intensity
        // 双权重：乘积同时受时长与光强约束，任一趋零得分趋零。
        WeightScheme.DUAL -> entry.dualProduct()
    }

    /** 贡献百分比：总分大于 0 才折算，否则记 0；百分比钳在 0..100。 */
    private fun shareOf(score: Double, total: Double): Double {
        if (total <= 0.0 || score <= 0.0) return 0.0
        return (score / total * 100.0).coerceIn(0.0, 100.0)
    }

    /** 确定性比较器：得分降序，并列段名升序；两次排序结果必然一致。 */
    private fun deterministicComparator(): Comparator<WeightItem> =
        compareByDescending<WeightItem> { it.score }.thenBy { it.segment }

    /** 取榜首段名；结果非法或列表空时回退空串，避免外部取空。 */
    fun topSegment(result: WeightResult): String = result.topItem.segment

    /** 条目平均得分：总分为 0 时回 0，供统计判断权重是否集中。 */
    fun averageScore(result: WeightResult): Double {
        if (!result.isOk || result.items.isEmpty()) return 0.0
        return result.totalScore / result.items.size.toDouble()
    }

    /** 指定方案下的条目得分快照：方案对比时复用，不重排。 */
    fun scoresByScheme(entries: List<WeightEntry>, scheme: WeightScheme): List<Double> =
        entries.map { scoreOf(it, scheme) }

    /** 零分条目条数：得分非正即计入，供判断权重是否集中在少数段。 */
    fun zeroScoreCount(result: WeightResult): Int =
        if (!result.isOk) 0 else result.items.count { it.isZeroScore }

    /** 榜首得分条目：与 topItem 同源，取全量列表中的第一名。 */
    fun maxItem(result: WeightResult): WeightItem = result.topItem

    /** 全量条目段名快照：顺序与排序结果一致，供上层渲染列表。 */
    fun segmentNames(result: WeightResult): List<String> =
        result.items.map { it.segment }

    /** 方案是否为双权重：权重模块切换展示时复用该判据。 */
    fun isDualScheme(scheme: WeightScheme): Boolean = scheme == WeightScheme.DUAL

    /** 正分条目数：零分沉底不计入，供判断有效贡献段有几个。 */
    fun positiveScoreCount(result: WeightResult): Int =
        if (!result.isOk) 0 else result.items.count { it.scorePositive }

    /** 段名去重快照：同名段重复录入时保留首次出现顺序，不打乱排序。 */
    fun distinctSegments(result: WeightResult): List<String> =
        result.items.map { it.segment }.distinct()

    /** 榜首是否唯一领先：榜首得分严格高于第二名才算领先；不足两名记否。 */
    fun topIsUnique(result: WeightResult): Boolean {
        if (!result.isOk || result.items.size < 2) return false
        val top = result.items[0].score
        val second = result.items[1].score
        return top > second
    }

    /** 方案口径文案：空态与对比界面直接展示当前权重依据。 */
    fun schemeNote(scheme: WeightScheme): String = "当前方案：${scheme.display}"

    /** 条目时长总和：时长权重方案下即总分，供交叉核对。 */
    fun totalMinutes(entries: List<WeightEntry>): Int = entries.sumOf { it.minutes }

    /** 条目光强均值：光强权重方案的基准线，无条目回 0，不除零。 */
    fun meanIntensity(entries: List<WeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        return entries.sumOf { it.intensity } / entries.size.toDouble()
    }

    /** 是否存在零分条目：正分数小于条目数即有沉底段。 */
    fun hasZeroEntry(result: WeightResult): Boolean =
        result.isOk && positiveScoreCount(result) < result.items.size

    /** TopK 是否覆盖全量：条目数等于 TopK 数即无需再展开其余段。 */
    fun fullyShown(result: WeightResult): Boolean =
        result.isOk && result.items.size == result.topK.size

    /** 权重方案中文展示名：直接读枚举文案，避免上层拼字符串。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.display
}
