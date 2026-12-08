package io.legado.app.core.host.koiweight

/**
 * 群量排序宿主：个体数与轨迹长度双归一化后按模式加权，输出 TopK 与贡献分解。
 * 为什么先归一化再加权：两个维度量纲不同，原始值直接加权会被大数值维度压垮。
 * 适用条件：个体数与轨迹长度非负；非法输入以错误码返回空榜，不抛异常。
 */
class KoiWeightHost {

    /**
     * 主入口：校验 → 归一化 → 加权打分 → 排序截 TopK，一步出确定榜单。
     * 为什么校验与打分收口在本方法：两维归一化、加权与平票兜底只在此处推进，外部不就地改群组数值，
     * 保证同一批群组重复排序名次一致，坏值整批回空榜而不留半成品条目。
     */
    fun rank(groups: List<GroupTraits>, mode: WeightMode, topK: Int): WeightRank {
        // 空群组回错误码 1 与空榜单；适用条件：批次尚未录入任何群组。
        if (groups.isEmpty()) {
            return WeightRank(emptyList(), mode, 0, WeightCode.EMPTY, "群组为空")
        }
        // 轨迹长度非有限或标识为空即判 NON_FINITE；坏值会让归一化区间失真。
        val hasBad = groups.any { !it.trackLength.isFinite() || it.groupId.isBlank() }
        if (hasBad) {
            return WeightRank(emptyList(), mode, groups.size, WeightCode.NON_FINITE, "含非有限值或空标识")
        }
        // 个体数或轨迹长度为负即判 INVALID；负群量没有物理意义，不参与排序。
        val hasNeg = groups.any { it.memberCount < 0 || it.trackLength < 0 }
        if (hasNeg) {
            return WeightRank(emptyList(), mode, groups.size, WeightCode.INVALID, "数值为负")
        }
        val totalCount = groups.sumOf { it.memberCount }
        val totalLength = groups.sumOf { it.trackLength }
        val minCount = groups.minOf { it.memberCount }.toDouble()
        val maxCount = groups.maxOf { it.memberCount }.toDouble()
        val minLength = groups.minOf { it.trackLength }
        val maxLength = groups.maxOf { it.trackLength }
        val (alpha, beta) = weightsOf(mode)
        // 逐群组算归一化分量、综合得分与两套贡献占比；贡献分解分母为 0 时记 0。
        val entries = groups.map { group ->
            val countNorm = normalize(group.memberCount.toDouble(), minCount, maxCount)
            val lengthNorm = normalize(group.trackLength, minLength, maxLength)
            val score = alpha * countNorm + beta * lengthNorm
            val contributionCount = if (totalCount > 0) group.memberCount.toDouble() / totalCount else 0.0
            val contributionLength = if (totalLength > 0) group.trackLength / totalLength else 0.0
            WeightedEntry(
                group.groupId,
                score,
                countNorm,
                lengthNorm,
                contributionCount,
                contributionLength,
                group.memberCount,
                group.trackLength
            )
        }
        // 排序：得分降序，平票按 groupId 升序，保证同输入多次排序结果一致。
        val sorted = entries.sortedWith(
            compareByDescending<WeightedEntry> { it.score }.thenBy { it.groupId }
        )
        // TopK 截切：K ≤ 0 取空榜，K 超过总数取全量，越界不抛异常。
        val k = when {
            topK <= 0 -> 0
            topK >= sorted.size -> sorted.size
            else -> topK
        }
        val top = sorted.subList(0, k).toList()
        return WeightRank(top, mode, groups.size, WeightCode.OK, "排序完成")
    }

    /** 按模式取权重对：countWeight 配个体数，lengthWeight 配轨迹长度。 */
    fun weightsOf(mode: WeightMode): Pair<Double, Double> = when (mode) {
        WeightMode.COUNT_DOMINANT -> WeightPair.COUNT_DOMINANT
        WeightMode.LENGTH_DOMINANT -> WeightPair.LENGTH_DOMINANT
        WeightMode.BALANCED -> WeightPair.BALANCED
    }

    /**
     * Min-Max 归一化到 [0,1]；区间全同值时归一化记 0，不做除零。
     * 为什么全同记 0：此时维度内部无差异，记 0 表示该维度不贡献区分度，而不是崩给 NaN。
     */
    fun normalize(value: Double, min: Double, max: Double): Double {
        val range = max - min
        if (range <= 0.0) {
            return 0.0
        }
        return (value - min) / range
    }

    /** 榜单总个体数只读封装：与 rank 同口径，避免调用方二次累加出错。 */
    fun totalMembers(rank: WeightRank): Int = rank.topK.sumOf { it.memberCount }

    /** 榜单总轨迹长度只读封装：贡献分解之外的旁支汇总统一从这里取。 */
    fun totalTrackLength(rank: WeightRank): Double = rank.topK.sumOf { it.trackLength }

    /** 得分是否集中：榜首与榜尾分差小于阈值视为同质化，供分组分层参考。 */
    fun isHomogeneous(rank: WeightRank, threshold: Double = 0.1): Boolean {
        if (rank.topK.size < 2) {
            return true
        }
        val spread = rank.topK.first().score - rank.topK.last().score
        return spread <= threshold
    }

    /** 个体数单维排序：只按成员数降序，平票按 id 升序，用于对照双维结论。 */
    fun rankByCount(groups: List<GroupTraits>): List<GroupTraits> =
        groups.sortedWith(compareByDescending<GroupTraits> { it.memberCount }.thenBy { it.groupId })

    /** 轨迹长度单维排序：只按长度降序，平票按 id 升序，与 rankByCount 互为对照。 */
    fun rankByLength(groups: List<GroupTraits>): List<GroupTraits> =
        groups.sortedWith(compareByDescending<GroupTraits> { it.trackLength }.thenBy { it.groupId })

    /** 非法群组清单：成员数负、长度负、非有限或标识空白的条目，原样透出供上游修数据。 */
    fun invalidGroups(groups: List<GroupTraits>): List<GroupTraits> =
        groups.filter {
            it.memberCount < 0 || it.trackLength < 0 ||
                !it.trackLength.isFinite() || it.groupId.isBlank()
        }

    /** 单条得分分解：返回个体数分量与长度分量，供悬浮窗展示各维度贡献了多少。 */
    fun breakdown(entry: WeightedEntry, mode: WeightMode): Pair<Double, Double> {
        val (alpha, beta) = weightsOf(mode)
        return alpha * entry.countNorm to beta * entry.lengthNorm
    }

    /** 榜首群组 id 只读封装：空榜回空串，不返回 null 标识。 */
    fun topGroupId(rank: WeightRank): String = rank.topK.firstOrNull()?.groupId ?: ""

    /** 榜单得分极差：首尾分差，衡量群组间群量差距；不足两条回 0。 */
    fun scoreSpread(rank: WeightRank): Double {
        if (rank.topK.size < 2) {
            return 0.0
        }
        return rank.topK.first().score - rank.topK.last().score
    }

    /** 全量排序条目：不截 TopK，供需要完整榜单的导出场景使用。 */
    fun rankedEntries(groups: List<GroupTraits>, mode: WeightMode): List<WeightedEntry> =
        rank(groups, mode, groups.size).topK

    /** 榜单平均得分：全量条目的均分；空榜回 0，不抛异常。 */
    fun averageScore(groups: List<GroupTraits>, mode: WeightMode): Double =
        rankedEntries(groups, mode).map { it.score }.average()

    /** 个体数归一化只读封装：与主流程同一 Min-Max 口径，供单维对照使用。 */
    fun normalizeCount(value: Int, min: Int, max: Int): Double =
        normalize(value.toDouble(), min.toDouble(), max.toDouble())

    /** 长度归一化只读封装：与主流程同一 Min-Max 口径，区间全同回 0。 */
    fun normalizeLength(value: Double, min: Double, max: Double): Double = normalize(value, min, max)

    /** 榜首成员贡献占比：榜首成员数除以全量成员数；总量为 0 回 0。 */
    fun topMemberShare(groups: List<GroupTraits>): Double {
        val total = groups.sumOf { it.memberCount }
        if (total == 0) {
            return 0.0
        }
        val top = rankByCount(groups).firstOrNull() ?: return 0.0
        return top.memberCount.toDouble() / total
    }

    /** 得分分解表：每条目两套分量，供明细页逐行展示贡献来源。 */
    fun breakdownTable(
        groups: List<GroupTraits>,
        mode: WeightMode
    ): List<Pair<WeightedEntry, Pair<Double, Double>>> =
        rankedEntries(groups, mode).map { entry -> entry to breakdown(entry, mode) }

    /** 模式说明只读封装：与 WeightDesc 同口径，供 Host 对外暴露文案。 */
    fun modeDescription(mode: WeightMode): String = WeightDesc.of(mode)

    /** 全量群组是否全部合法：非法清单为空即整批可进排序，不空则先修数据。 */
    fun allValid(groups: List<GroupTraits>): Boolean = invalidGroups(groups).isEmpty()
}
