package io.legado.app.core.host.restshedweight

/**
 * 驿亭双权重排序宿主：待客数与里程间距两段加权合成总分，输出名次与逐条贡献分解。
 * 归一化口径：待客段按本批最大待客数折算；间距段用临近度 1/(1+间距)，
 * 临近度天然落在 (0,1]，不依赖本批最大间距，单条入参也能算。
 *
 * 收口取舍：待客段按本批最大待客数归一、基准为零记 0，避免除零；间距段临近度天然落 (0,1]，单条入参也能算；非法条目进表但记错误码、不入 TopK，不抛异常；TopK 非正返回空表；段占比在总分为 0 时记 0 禁除零；同分按 id 升序兜底，结果稳定可复现；档位阈值等号按 ≥ 归较高档。
 */
class RestshedWeightHost {

    /** 全量排序：返回带名次与两段分解的完整列表，非法条目排末尾且名次记 0。 */
    fun rankAll(entries: List<RestshedWeightEntry>, scheme: WeightScheme): List<RestshedWeightRanked> {
        // 先求本批最大待客数：待客归一化的基准；全为零时待客段一律记 0
        val maxGuests = entries.filter(::isValidEntry).maxOfOrNull { it.guests } ?: 0
        val validRanked = entries.filter(::isValidEntry).map { entry ->
            val guestScore = guestScore(entry.guests, maxGuests)
            val closeness = closeness(entry.distanceLi)
            val guestContrib = scheme.guestWeight * guestScore
            val distanceContrib = scheme.distanceWeight * closeness
            RestshedWeightRanked(
                id = entry.id,
                guests = entry.guests,
                distanceLi = entry.distanceLi,
                scheme = scheme,
                totalScore = guestContrib + distanceContrib,
                guestContrib = guestContrib,
                distanceContrib = distanceContrib,
                rank = 0,
                errorCode = RestshedWeightRanked.ERROR_OK
            )
        }.sortedWith(compareByDescending<RestshedWeightRanked> { it.totalScore }.thenBy { it.id })
        // 名次从 1 起按排序后顺序写入；同分按 id 升序兜底，保证结果稳定可复现
        val withRank = validRanked.mapIndexed { index, ranked ->
            ranked.copy(rank = index + 1)
        }
        val invalidRanked = entries.filterNot(::isValidEntry).map {
            RestshedWeightRanked.invalid(it, scheme)
        }
        return withRank + invalidRanked
    }

    /** TopK 截取：只取有效条目的前 k 名；k 非正时返回空表，不抛异常。 */
    fun topK(
        entries: List<RestshedWeightEntry>,
        scheme: WeightScheme,
        k: Int
    ): List<RestshedWeightRanked> {
        if (k <= 0) return emptyList()
        return rankAll(entries, scheme).filter { it.isValid() }.take(k)
    }

    /** 两条方案对照：返回各自头名 id，供统计层判断方案是否共识。 */
    fun compareTop(entries: List<RestshedWeightEntry>): Pair<String?, String?> {
        val balanced = topK(entries, WeightScheme.BALANCED, 1).firstOrNull()?.id
        val guestFirst = topK(entries, WeightScheme.GUEST_FIRST, 1).firstOrNull()?.id
        return balanced to guestFirst
    }

    /** 条目有效性：id 非空白、待客数非负、间距非负且为有限数值。 */
    fun isValidEntry(entry: RestshedWeightEntry): Boolean {
        if (entry.id.isBlank()) return false
        if (entry.guests < 0) return false
        if (entry.distanceLi < 0.0) return false
        if (entry.distanceLi.isNaN() || entry.distanceLi.isInfinite()) return false
        return true
    }

    /** 待客归一化：除以本批最大待客数；基准为零或入参为负时记 0。 */
    fun guestScore(guests: Int, maxGuests: Int): Double {
        if (maxGuests <= 0 || guests <= 0) return 0.0
        return guests.toDouble() / maxGuests
    }

    /** 临近度归一化：1/(1+间距)，间距为零得 1，间距越大越趋近 0，避免除零。 */
    fun closeness(distanceLi: Double): Double {
        if (distanceLi.isNaN() || distanceLi.isInfinite() || distanceLi < 0.0) return 0.0
        return 1.0 / (1.0 + distanceLi)
    }

    /** 方案权重和校验：两套方案待客段加间距段都应等于 1，供自检直引。 */
    fun weightSum(scheme: WeightScheme): Double = scheme.guestWeight + scheme.distanceWeight

    /** 段占比：单段贡献占总分比例；总分为零记 0.0，避免除零。 */
    fun segmentShare(contrib: Double, total: Double): Double {
        if (total <= 0.0) return 0.0
        return contrib / total
    }

    /** 得分档位：0.6 以上记高分，0.3 至 0.6 记中分，其余记低分。 */
    fun scoreBand(score: Double): String = when {
        !score.isFinite() || score < 0.0 -> "无效"
        score >= SCORE_HIGH -> "高分"
        score >= SCORE_MID -> "中分"
        else -> "低分"
    }

    /** 单条目失效原因：有效返空串，非法按最先命中的问题给一条原因。 */
    fun validationReason(entry: RestshedWeightEntry): String = when {
        entry.id.isBlank() -> "编号为空"
        entry.guests < 0 -> "待客数为负"
        entry.distanceLi < 0.0 -> "间距为负"
        entry.distanceLi.isNaN() || entry.distanceLi.isInfinite() -> "间距非数值"
        else -> ""
    }

    /** 批量失效原因：逐条收集，供旧数据扫描侧列出待修条目。 */
    fun invalidReasons(entries: List<RestshedWeightEntry>): List<String> {
        val out = ArrayList<String>()
        for (entry in entries) {
            val reason = validationReason(entry)
            if (reason.isNotEmpty()) out.add("${entry.id}: $reason")
        }
        return out
    }

    /** 方案说明：把权重系数拼成可读口径，供卡片标注当前方案。 */
    fun schemeDescription(scheme: WeightScheme): String =
        "${scheme.label}（待客 ${scheme.guestWeight} · 间距 ${scheme.distanceWeight}）"

    /** 单方案名次表：键为条目编号，值为名次；非法条目不入表。 */
    fun rankTable(
        entries: List<RestshedWeightEntry>,
        scheme: WeightScheme
    ): Map<String, Int> = rankAll(entries, scheme)
        .filter { it.isValid() }
        .associate { it.id to it.rank }

    /**
     * 两方案名次差：返回每条在待客优先方案相对均衡方案的名次前移量，
     * 正值表示待客优先方案下名次更靠前；两方案都缺失的条目不入表。
     */
    fun rankShift(entries: List<RestshedWeightEntry>): Map<String, Int> {
        val balanced = rankTable(entries, WeightScheme.BALANCED)
        val guestFirst = rankTable(entries, WeightScheme.GUEST_FIRST)
        val out = HashMap<String, Int>()
        for ((id, rankA) in balanced) {
            val rankB = guestFirst[id] ?: continue
            out[id] = rankA - rankB
        }
        return out
    }

    /** 得分截断：把合成分收束到 [0,1]，防止归一化抖动越界。 */
    fun clampScore(raw: Double): Double {
        if (raw.isNaN()) return 0.0
        if (raw < 0.0) return 0.0
        return if (raw > 1.0) 1.0 else raw
    }

    /** 按得分档位分组：高/中/低三档各列有效条目，非法条目不入组。 */
    fun entriesByBand(
        entries: List<RestshedWeightEntry>,
        scheme: WeightScheme
    ): Map<String, List<RestshedWeightRanked>> {
        val grouped = HashMap<String, MutableList<RestshedWeightRanked>>()
        for (item in rankAll(entries, scheme).filter { it.isValid() }) {
            val band = scoreBand(item.totalScore)
            val bucket = grouped.getOrPut(band) { ArrayList() }
            bucket.add(item)
        }
        return grouped
    }

    /** 头名条目：有效排序表第一条；空表返回空，由调用方判空。 */
    fun topEntry(
        entries: List<RestshedWeightEntry>,
        scheme: WeightScheme
    ): RestshedWeightRanked? = rankAll(entries, scheme).firstOrNull { it.isValid() }

    /** 条目编号列表：按当前方案名次导出，供排行榜侧直接渲染。 */
    fun rankedIds(entries: List<RestshedWeightEntry>, scheme: WeightScheme): List<String> =
        rankAll(entries, scheme).filter { it.isValid() }.map { it.id }

    companion object {
        // 高分线：合成总分达到此值视为优先推荐
        const val SCORE_HIGH: Double = 0.6
        // 中分线：合成总分达到此值视为可选，低于此值列为低分
        const val SCORE_MID: Double = 0.3
    }
}
