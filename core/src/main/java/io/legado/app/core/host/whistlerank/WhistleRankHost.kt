package io.legado.app.core.host.whistlerank

/**
 * 双权重排序主机：校验剔除、归一化加权、落榜与贡献分解。
 * 设计约束：同一批次同一方案两次排序结果一致；
 * 非法件只进 invalidIds，不参与计分；空批次返回空结果，不抛异常。
 */
class WhistleRankHost {

    /**
     * 排序主入口。
     * 流程：先剔非法 → 两段归一化 → 加权求和 → 总分降序、编号升序兜底 → 取 TopK。
     * 为什么先剔非法：非法件的归一化值无意义，混入排名会拉偏总分分布。
     */
    fun rank(entries: List<RankEntry>, scheme: WeightScheme, topK: Int): RankResult {
        val valid = mutableListOf<RankEntry>()
        val invalid = mutableListOf<String>()
        for (entry in entries) {
            if (isValid(entry)) {
                valid.add(entry)
            } else {
                invalid.add(entry.id)
            }
        }
        val ordered = valid.sortedWith(
            compareByDescending<RankEntry> { scoreOf(it, scheme) }
                .thenBy { it.id }
        )
        val rows = ordered.mapIndexed { index, entry -> buildRow(entry, scheme, index + 1) }
        val k = if (topK <= 0) 0 else topK
        val top = if (k >= rows.size) rows else rows.subList(0, k)
        return RankResult(
            schemeName = scheme.name,
            rows = rows,
            topK = top,
            invalidIds = invalid
        )
    }

    /** 两套方案并行对照：键为方案名，便于上层并排展示名次差异。 */
    fun rankWithBoth(entries: List<RankEntry>, topK: Int): Map<String, RankResult> {
        return WeightScheme.all().associate { scheme ->
            scheme.name to rank(entries, scheme, topK)
        }
    }

    /** 非法件理由表：只收录被剔除件，键为编号，值为校验理由。 */
    fun invalidReasons(entries: List<RankEntry>): Map<String, String> {
        val reasons = HashMap<String, String>()
        for (entry in entries) {
            val reason = RankValidator.invalidReason(entry)
            if (reason != null) {
                reasons[entry.id.ifBlank { "未命名" }] = reason
            }
        }
        return reasons.toMap()
    }

    /** 单件分段明细：与排序行同源，便于回显孔段与壁段各得多少分。 */
    fun breakdown(entry: RankEntry, scheme: WeightScheme): ScoreBreakdown {
        val hRaw = holeRaw(entry.holeCount)
        val wRaw = wallRaw(entry.wallStdMm)
        val holeSegment = scheme.holeWeight * hRaw
        val wallSegment = scheme.wallWeight * wRaw
        return ScoreBreakdown(
            id = entry.id,
            holeRaw = hRaw,
            wallRaw = wRaw,
            holeSegment = holeSegment,
            wallSegment = wallSegment,
            totalScore = holeSegment + wallSegment
        )
    }

    /** 榜首行；空批次返回 null，调用方需判空。 */
    fun topRow(result: RankResult): RankRow? {
        return result.rows.firstOrNull()
    }

    /** 按方案名取预置方案；未知名返回 null，避免上层拼错名后静默用错权重。 */
    fun schemeByName(name: String): WeightScheme? {
        return WeightScheme.all().firstOrNull { it.name == name }
    }

    /** 对外暴露合法性判据，供上层预筛与测试断言复用。 */
    fun isValid(entry: RankEntry): Boolean {
        return RankValidator.invalidReason(entry) == null
    }

    /** 孔段归一化：孔数除以参考上限，超出截断为满分。 */
    private fun holeRaw(holeCount: Int): Double {
        val raw = holeCount.toDouble() / RankBounds.REFERENCE_HOLES.toDouble()
        return raw.coerceIn(0.0, 1.0)
    }

    /** 壁段归一化：标准差越大一致性越差；达到失效值即零分。 */
    private fun wallRaw(wallStdMm: Double): Double {
        val raw = 1.0 - wallStdMm / RankBounds.STD_FAIL_MM
        return raw.coerceIn(0.0, 1.0)
    }

    /** 单件总分：两段加权分之和，供排序键与行记录复用同一口径。 */
    private fun scoreOf(entry: RankEntry, scheme: WeightScheme): Double {
        val holeSegment = scheme.holeWeight * holeRaw(entry.holeCount)
        val wallSegment = scheme.wallWeight * wallRaw(entry.wallStdMm)
        return holeSegment + wallSegment
    }

    /**
     * 构造单行记录。贡献占比 = 该段加权分 / 两段加权分之和；
     * 总分（两段皆零）为零时占比记零，不做除零。
     */
    private fun buildRow(entry: RankEntry, scheme: WeightScheme, rank: Int): RankRow {
        val holeSegment = scheme.holeWeight * holeRaw(entry.holeCount)
        val wallSegment = scheme.wallWeight * wallRaw(entry.wallStdMm)
        val total = holeSegment + wallSegment
        val holeShare = if (total > 0.0) holeSegment / total else RankBounds.MIN_SHARE
        val wallShare = if (total > 0.0) wallSegment / total else RankBounds.MIN_SHARE
        return RankRow(
            id = entry.id,
            rank = rank,
            totalScore = total,
            holeSegment = holeSegment,
            wallSegment = wallSegment,
            holeShare = holeShare,
            wallShare = wallShare
        )
    }
}
