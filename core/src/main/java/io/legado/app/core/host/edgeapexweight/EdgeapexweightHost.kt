package io.legado.app.core.host.edgeapexweight

/**
 * 双权重排序宿主（edgeapexweight）。
 * 打分口径：得分 = 锐度正贡献 − 损耗负贡献；两条权重方案切档只改权重系数，
 * 归一化与排序流程不变，保证同一批记录在两方案下可比。
 */
object EdgeapexweightHost {

    // 脏值判定：NaN 或无穷大不进归一化，按 0 处理而不是抛异常。
    private fun isDirty(x: Double): Boolean = x.isNaN() || x.isInfinite()

    // 锐度增益归一化到 0–1：先判脏值回 0，再截到合法区间，最后除以满分。
    private fun normalizeGain(gain: Double): Double {
        if (isDirty(gain)) return 0.0
        val clamped = gain.coerceIn(WEAK_GAIN_MIN, WEAK_GAIN_MAX)
        return clamped / WEAK_GAIN_MAX
    }

    // 损耗归一化到 0–1：损耗本身就是比例，脏值回 0，越界截到 0–1。
    private fun normalizeWear(wear: Double): Double {
        if (isDirty(wear)) return 0.0
        return wear.coerceIn(WEAK_WEAR_MIN, WEAK_WEAR_MAX)
    }

    // 单条打分：返回条目分解，rank 先置 0，整体排完再统一编号。
    private fun scoreOne(
        record: GrindRecord,
        scheme: WeightScheme
    ): WeightedEntry {
        // 归一化后的锐度与损耗，区间都在 0–1。
        val normGain = normalizeGain(record.sharpnessGain)
        val normWear = normalizeWear(record.stoneWear)
        // 锐度段贡献：正权重乘归一化增益，越大越好。
        val sharpContrib = scheme.sharpWeight * normGain
        // 损耗段贡献：负权重乘归一化损耗，记为正数方便做占比分解，
        // 得分计算时再作为减项。
        val wearContrib = scheme.wearWeight * normWear
        // 得分：正贡献减负贡献；可能为负，负条目排在榜单末尾。
        val score = sharpContrib - wearContrib
        // 两段占比：合计为 1；两段都为 0 时各记 0.5，避免除零与空占比。
        val totalContrib = sharpContrib + wearContrib
        val sharpShare: Double
        val wearShare: Double
        if (totalContrib <= 0.0) {
            sharpShare = 0.5
            wearShare = 0.5
        } else {
            sharpShare = sharpContrib / totalContrib
            wearShare = wearContrib / totalContrib
        }
        return WeightedEntry(
            label = record.label,
            score = score,
            sharpContrib = sharpContrib,
            wearContrib = wearContrib,
            sharpShare = sharpShare,
            wearShare = wearShare,
            rank = 0
        )
    }

    /**
     * 对一批记录按指定方案排序并取 TopK。
     * k 小于等于 0 时返回空表；得分并列时锐度贡献高的排前，
     * 再并列按 label 字典序，保证排序结果确定可复现。
     */
    fun rank(records: List<GrindRecord>, scheme: WeightScheme, k: Int): WeightTopK {
        // k 非法：不截断也不排序，返回空榜，避免 take 负数抛异常。
        if (k <= 0) return WeightTopK(scheme, k, emptyList())
        // 逐条打分；空记录自然得空榜。
        val scored = records.map { scoreOne(it, scheme) }
        // 排序：得分降序 → 锐度贡献降序 → label 升序，三级键消除并列歧义。
        val sorted = scored.sortedWith(
            compareByDescending<WeightedEntry> { it.score }
                .thenByDescending { it.sharpContrib }
                .thenBy { it.label }
        )
        // 截断到 k，并按名次回填 rank，名次从 1 开始。
        val top = sorted.take(k).mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }
        return WeightTopK(scheme = scheme, k = k, entries = top)
    }

    // 两方案对照：同批记录分别出榜，供上层比较方案取向差异。
    fun compareSchemes(records: List<GrindRecord>): Map<WeightScheme, WeightTopK> {
        val balanced = rank(records, WeightScheme.BALANCED, records.size)
        val saving = rank(records, WeightScheme.SAVING_STONE, records.size)
        return mapOf(
            WeightScheme.BALANCED to balanced,
            WeightScheme.SAVING_STONE to saving
        )
    }

    // 单条得分直取入口：便于测试与单件复盘，字段同榜单条目。
    fun scoreRecord(record: GrindRecord, scheme: WeightScheme): WeightedEntry =
        scoreOne(record, scheme)

    // 全量榜单：不截断，按同一套排序键排好并回填名次；空记录返回空表。
    fun fullTable(records: List<GrindRecord>, scheme: WeightScheme): List<WeightedEntry> {
        val scored = records.map { scoreOne(it, scheme) }
        return scored.sortedWith(
            compareByDescending<WeightedEntry> { it.score }
                .thenByDescending { it.sharpContrib }
                .thenBy { it.label }
        ).mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }

    // 净余量：锐度贡献减损耗贡献，与得分同口径，单列出来供工艺复盘引用。
    fun netMargin(entry: WeightedEntry): Double =
        entry.sharpContrib - entry.wearContrib

    // 按名次取标签：名次越界回空串，不抛异常。
    fun labelAtRank(entries: List<WeightedEntry>, rank: Int): String {
        if (rank <= 0) return ""
        return entries.firstOrNull { it.rank == rank }?.label ?: ""
    }

    // 推荐方案：批次平均损耗偏高时切省石优先，否则用均衡；
    // 阈值取 0.5 损耗比例中点，低于中点视为磨石压力可控。
    fun recommendedScheme(records: List<GrindRecord>): WeightScheme {
        if (records.isEmpty()) return WeightScheme.BALANCED
        val avgWear = records.map { normalizeWear(it.stoneWear) }.average()
        return if (avgWear >= 0.5) WeightScheme.SAVING_STONE else WeightScheme.BALANCED
    }

    // 并列判定：两条目得分差在容差以内视为同档并列。
    fun isTied(a: WeightedEntry, b: WeightedEntry): Boolean =
        kotlin.math.abs(a.score - b.score) <= RANK_TIE_TOLERANCE

    // 正分条目筛选：得分大于 0 的工序，列入值得保留的磨次清单。
    fun positiveEntries(entries: List<WeightedEntry>): List<WeightedEntry> =
        entries.filter { it.score > 0.0 }

    // 方案权重差：省石优先相对均衡多压的损耗权重，供解释方案取向。
    fun wearWeightDelta(): Double =
        WeightScheme.SAVING_STONE.wearWeight - WeightScheme.BALANCED.wearWeight

    // 按标签取方案：标签匹配枚举 label，未知标签回落均衡方案。
    fun schemeByLabel(label: String): WeightScheme = when (label) {
        WeightScheme.SAVING_STONE.label -> WeightScheme.SAVING_STONE
        else -> WeightScheme.BALANCED
    }

    // 记录归一化副本：增益与损耗截到合法区间，脏值按 0；标签原样保留。
    fun clampRecord(record: GrindRecord): GrindRecord = GrindRecord(
        label = record.label,
        sharpnessGain = normalizeGain(record.sharpnessGain) * WEAK_GAIN_MAX,
        stoneWear = normalizeWear(record.stoneWear)
    )

    // 两条目得分差：a 减 b，供名次接近时量化差距。
    fun scoreDelta(a: WeightedEntry, b: WeightedEntry): Double = a.score - b.score

    // 高损耗条目筛选：归一化损耗贡献达到阈值的条目，列入护石关注清单。
    fun highWearEntries(entries: List<WeightedEntry>): List<WeightedEntry> =
        entries.filter { it.wearContrib >= HIGH_WEAR_THRESHOLD * WeightScheme.BALANCED.wearWeight }

    // 名次对照清单：共同标签逐条拼两方案名次，缺标签的一侧名次记 0。
    fun rankPairs(
        balanced: List<WeightedEntry>,
        saving: List<WeightedEntry>
    ): List<RankPair> {
        val left = balanced.associateBy { it.label }
        val right = saving.associateBy { it.label }
        return (left.keys + right.keys).distinct().map { label ->
            val b = left[label]?.rank ?: 0
            val s = right[label]?.rank ?: 0
            RankPair(label = label, balancedRank = b, savingRank = s, sameRank = b == s)
        }
    }
}
