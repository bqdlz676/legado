package io.legado.app.ui.tag

/**
 * WB311 · 标签云计划纯函数归约器（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[TagCloudState] 只钉出口形状与阈值；本件把可计算规则收成一组无状态纯函数——
 * 同名标签权重 Long 累加（溢出即拒）、权重在正权重样本内归一到字号档、正权重按权重降序
 * （并列按名升序、再按原序号升序，确定性不依赖本地排序）取前 N、零权重标签剔除不展示。
 * 同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态；不就地修改入参。
 *
 * 闸门次序：档数闸 → 上限闸 → 空集闸 → 空白名 / 负权重闸 → 同名累加（溢出闸）→ 剔零 →
 * 分档排序截断。任一闸门不过整批拒绝、不落半批。
 */
object TagCloudPlanner {

    /**
     * 纯函数计算：条目清单 + 展示上限 + 字号档数 → 计划态或拒绝态；不碰平台 / 网络 / 存储，
     * 不抛业务异常。
     *
     * @param entries 待归并标签条目；顺序即并列兜底的稳定序。
     * @param maxDisplay 最大展示条数；≤ 0 走 [TagCloudRejectReason.INVALID_LIMIT]。
     * @param tierCount 字号档数；≤ 0 或超硬顶走 [TagCloudRejectReason.INVALID_TIER_COUNT]。
     * @return 计划态或拒绝态；拒绝态不挂前快照（首帧前无旧态可回退）。
     */
    fun plan(
        entries: List<TagCloudEntry>,
        maxDisplay: Int,
        tierCount: Int,
    ): TagCloudState {
        // ① 档数闸：非正数或超硬顶不构成可分档的计划，不就近夹取。
        if (tierCount <= 0 || tierCount > TagCloudLimits.MAX_TIER_COUNT) {
            return TagCloudState.Rejected(
                reason = TagCloudRejectReason.INVALID_TIER_COUNT,
                detail = "字号档数非法：$tierCount（须在 1..${TagCloudLimits.MAX_TIER_COUNT} 内）",
            )
        }

        // ② 上限闸：非正数不构成可截断的计划，拒绝交上层显式传值。
        if (maxDisplay <= 0) {
            return TagCloudState.Rejected(
                reason = TagCloudRejectReason.INVALID_LIMIT,
                detail = "展示上限为非正值：$maxDisplay（须 > 0）；不猜默认上限",
            )
        }

        // ③ 空集闸：入参一条标签都没有。
        if (entries.isEmpty()) {
            return TagCloudState.Rejected(
                reason = TagCloudRejectReason.EMPTY_ENTRIES,
                detail = "标签条目集为空，无可归并标签",
            )
        }

        // ④ 脏数据闸：空白名 / 负权重，命中第一条即拒，不生成空键归组。
        for ((index, entry) in entries.withIndex()) {
            val name = entry.name.trim()
            if (name.isEmpty()) {
                return TagCloudState.Rejected(
                    reason = TagCloudRejectReason.BLANK_NAME,
                    detail = "第 ${index + 1} 条标签名 trim 后为空白，无法按键稳定归并与排序",
                )
            }
            if (entry.weight < 0L) {
                return TagCloudState.Rejected(
                    reason = TagCloudRejectReason.NEGATIVE_WEIGHT,
                    detail = "标签「$name」权重为负：${entry.weight}（脏数据须上游清洗，不钳零兜底）",
                )
            }
        }

        // ⑤ 同名累加：trim 后名归并；Long 累加先判溢出，越界整批拒绝，不截尾吞掉。
        val merged = LinkedHashMap<String, MergedEntry>()
        for ((index, entry) in entries.withIndex()) {
            val name = entry.name.trim()
            val existing = merged[name]
            if (existing == null) {
                merged[name] = MergedEntry(weight = entry.weight, originIndex = index)
            } else if (existing.weight > 0L && entry.weight > 0L &&
                existing.weight > Long.MAX_VALUE - entry.weight
            ) {
                return TagCloudState.Rejected(
                    reason = TagCloudRejectReason.WEIGHT_OVERFLOW,
                    detail = "标签「$name」权重累加溢出：${existing.weight} + ${entry.weight} 越过 Long 上界",
                )
            } else {
                merged[name] = existing.copy(weight = existing.weight + entry.weight)
            }
        }

        val mergedCount = merged.size
        val zeroWeightCount = merged.values.count { it.weight == 0L }
        val positive = merged.entries
            .filter { it.value.weight > 0L }
            .map { (name, entry) -> ScoredEntry(name, entry.weight, entry.originIndex) }

        // ⑥ 全零权重：确定序走计划态空清单，显式 allZeroWeight，与空集拒绝区分。
        if (positive.isEmpty()) {
            return TagCloudState.Planned(
                entries = emptyList(),
                mergedCount = mergedCount,
                zeroWeightCount = zeroWeightCount,
                truncatedCount = 0,
                allZeroWeight = true,
                tierCount = tierCount,
            )
        }

        // ⑦ 分档：正权重样本极差归一；极差为 0 落中位档，不抽签。
        val minWeight = positive.minOf { it.weight }
        val maxWeight = positive.maxOf { it.weight }
        val ranked = positive.sortedWith(
            compareByDescending<ScoredEntry> { it.weight }
                .thenBy { it.name }
                .thenBy { it.originIndex },
        ).map { entry ->
            PlannedTag(
                name = entry.name,
                weight = entry.weight,
                tierIndex = tierOf(entry.weight, minWeight, maxWeight, tierCount),
                rank = 0,
            )
        }

        // ⑧ 截断：超上限只截尾部，被截条数回读；不聚合「其他」片，标签身份必须保留。
        val kept = if (ranked.size > maxDisplay) ranked.subList(0, maxDisplay) else ranked
        val plan = kept.mapIndexed { i, tag -> tag.copy(rank = i + 1) }
        val truncatedCount = ranked.size - plan.size

        return TagCloudState.Planned(
            entries = plan,
            mergedCount = mergedCount,
            zeroWeightCount = zeroWeightCount,
            truncatedCount = truncatedCount,
            allZeroWeight = false,
            tierCount = tierCount,
        )
    }

    /** 累加条目私有收口：权重与首次出现序号。 */
    private data class MergedEntry(
        val weight: Long,
        val originIndex: Int,
    )

    /** 排序中间条目私有收口：携带归并名、权重与原序号。 */
    private data class ScoredEntry(
        val name: String,
        val weight: Long,
        val originIndex: Int,
    )

    /**
     * 档位求解：极差均分成档；极差为 0（全同权重 / 单标签）落中位档；单档表落 0 档。
     * 桶号按归一比例在档数内均匀铺开，coerceIn 守住边界，不抽签。
     */
    private fun tierOf(weight: Long, min: Long, max: Long, tierCount: Int): Int {
        if (tierCount == 1) return 0
        if (max == min) return (tierCount - 1) / 2
        val ratio = ((weight - min).toDouble() / (max - min).toDouble()).coerceIn(0.0, 1.0)
        val bucket = (ratio * tierCount).toInt()
        return bucket.coerceIn(0, tierCount - 1)
    }
}
