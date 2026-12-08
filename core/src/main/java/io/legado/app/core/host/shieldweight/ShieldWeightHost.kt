package io.legado.app.core.host.shieldweight

/** 混合权重默认片数占比：两套分量等权，未显式配权重时走中位折中。 */
private const val DEFAULT_BLEND_COUNT = 0.5

/** 混合权重默认重量占比：与片数权重互补，合计归一为一。 */
private const val DEFAULT_BLEND_MASS = 0.5

/**
 * shieldweight 计算宿主：按片数/重量双权重排序，输出名次与贡献分解。
 * 适用条件：条目片数与重量均为非负有限数；不合格条目剔除留痕，全程不抛异常。
 */
object ShieldWeightHost {

    /** 主入口：先分流合格/被拒，再求总量、算占比与分量、按总分降序定名次。 */
    fun rank(items: List<WeightItem>, scheme: WeightScheme): WeightBoard {
        return rankWithBlend(items, scheme, DEFAULT_BLEND_COUNT, DEFAULT_BLEND_MASS)
    }

    /** 可配混合权重入口：片数权重与重量权重在内部归一，调用方无需自己凑成一比一。 */
    fun rankWithBlend(
        items: List<WeightItem>,
        scheme: WeightScheme,
        blendCount: Double,
        blendMass: Double
    ): WeightBoard {
        // 第一步：逐条校验，不合格条目带原因进被拒表，不参与后续求和。
        val accepted = ArrayList<WeightItem>()
        val rejected = ArrayList<RejectedEntry>()
        for (item in items) {
            val reason = rejectReason(item)
            if (reason == null) {
                accepted.add(item)
            } else {
                rejected.add(RejectedEntry(item, reason))
            }
        }
        // 第二步：合格条目求片数与重量总量；全拒时两个总量均为零，占比统一回落为零。
        val totalCount = accepted.sumOf { it.count }
        val totalMass = accepted.sumOf { it.mass }
        // 第三步：混合权重归一；权重和非正时回退等权，避免除零或负权。
        val (wc, wm) = normalizeWeights(blendCount, blendMass)
        // 第四步：逐条算两套占比与分量，总分由分量相加得到，便于事后做贡献分解。
        val rows = accepted.map { item ->
            val countShare = shareOf(item.count, totalCount)
            val massShare = shareOf(item.mass, totalMass)
            val parts = splitParts(scheme, countShare, massShare, wc, wm)
            WeightRanked(
                id = item.id,
                score = parts.first + parts.second,
                countShare = countShare,
                massShare = massShare,
                countPart = parts.first,
                massPart = parts.second,
                rank = 0
            )
        }
        // 第五步：总分降序，平局按编号升序兜底；编号次序写死，保证重复排序结果一致。
        val ordered = rows.sortedWith(
            compareByDescending<WeightRanked> { it.score }
                .thenBy { it.id }
        )
        // 第六步：名次一起；名次只在排好序的表上赋，不占比列之外的语义。
        val ranked = ordered.mapIndexed { index, row -> row.copy(rank = index + 1) }
        return WeightBoard(
            scheme = scheme,
            totalCount = totalCount,
            totalMass = totalMass,
            ranked = ranked,
            rejected = rejected,
            blendCountWeight = wc,
            blendMassWeight = wm
        )
    }

    /** 取前 K 名：K 非正时返回空表；超出表长时截到表尾，不补占位条目。 */
    fun topK(board: WeightBoard, k: Int): List<WeightRanked> {
        if (k <= 0) return emptyList()
        return board.ranked.take(k)
    }

    /** 拒绝原因判定：先查非有限，再查负值；NaN 与无穷都归 NON_FINITE，不进入占比除法。 */
    private fun rejectReason(item: WeightItem): RejectReason? {
        if (item.count.isNaN() || item.mass.isNaN() || item.count.isInfinite() || item.mass.isInfinite()) {
            return RejectReason.NON_FINITE
        }
        if (item.count < 0.0 || item.mass < 0.0) {
            return RejectReason.NEGATIVE
        }
        return null
    }

    /** 占比工具：分量比总量；总量非正时返回零，避免除零与负总量污染占比。 */
    private fun shareOf(part: Double, total: Double): Double {
        if (total <= 0.0) return 0.0
        return part / total
    }

    /** 权重归一：两套权重除以权重和；权重和非正回退等权，保证归一后合计为一。 */
    private fun normalizeWeights(count: Double, mass: Double): Pair<Double, Double> {
        val sum = count + mass
        if (sum <= 0.0) return DEFAULT_BLEND_COUNT to DEFAULT_BLEND_MASS
        return count / sum to mass / sum
    }

    /** 分量拆分：COUNT 只留片数分量，MASS 只留重量分量，BLEND 按归一权重折加。 */
    private fun splitParts(
        scheme: WeightScheme,
        countShare: Double,
        massShare: Double,
        wc: Double,
        wm: Double
    ): Pair<Double, Double> {
        return when (scheme) {
            WeightScheme.COUNT -> countShare to 0.0
            WeightScheme.MASS -> 0.0 to massShare
            WeightScheme.BLEND -> wc * countShare to wm * massShare
        }
    }

    /** 榜首：排序表首条；空表返回 null，由上层决定展示文案。 */
    fun firstPlace(board: WeightBoard): WeightRanked? {
        return board.ranked.firstOrNull()
    }

    /** 贡献合计：表内所有条目总分之和；用于核对占比分解是否闭合。 */
    fun scoreSum(board: WeightBoard): Double {
        return board.ranked.sumOf { it.score }
    }

    /** 前 K 名便捷入口：先按默认方案排序，再截前 K；K 非正返回空表。 */
    fun rankTopK(items: List<WeightItem>, scheme: WeightScheme, k: Int): List<WeightRanked> {
        val board = rank(items, scheme)
        return topK(board, k)
    }

    /** 方案按中文名反查：未知名返回 null，避免上层把文案误当方案。 */
    fun schemeByLabel(label: String): WeightScheme? {
        return WeightScheme.values().firstOrNull { it.label == label }
    }

    /** 名次描述串：编号加名次加总分，供记记留痕；不含随机量，重复调用一致。 */
    fun describeRank(row: WeightRanked): String {
        return row.id + "#" + row.rank + "=" + row.score
    }

    /** 分量占比分解：片数分量与重量分量各占总分的比例；总分为零时各记零点五占位。 */
    fun splitShare(row: WeightRanked): Pair<Double, Double> {
        if (row.score <= 0.0) return 0.5 to 0.5
        return row.countPart / row.score to row.massPart / row.score
    }

    /** 片数方案便捷入口：等价于 rank(items, COUNT)，缩短调用方写法。 */
    fun rankByCount(items: List<WeightItem>): WeightBoard {
        return rank(items, WeightScheme.COUNT)
    }

    /** 重量方案便捷入口：等价于 rank(items, MASS)，与片数入口成对。 */
    fun rankByMass(items: List<WeightItem>): WeightBoard {
        return rank(items, WeightScheme.MASS)
    }

    /** 混合方案便捷入口：等权折加；需要配权重时走 rankWithBlend。 */
    fun rankByBlend(items: List<WeightItem>): WeightBoard {
        return rank(items, WeightScheme.BLEND)
    }

    /** 是否空板：合格表与被拒表均空；供上层区分"无条目"与"有条目全拒"。 */
    fun isEmptyBoard(board: WeightBoard): Boolean {
        return board.ranked.isEmpty() && board.rejected.isEmpty()
    }

    /** 按编号查名次：编号不在合格表返回 null；编号唯一，命中即首条。 */
    fun rankOf(board: WeightBoard, id: String): WeightRanked? {
        return board.ranked.firstOrNull { it.id == id }
    }

    /** 名次区间校验：名次落在一到表长之间为真；空表恒为假。 */
    fun validRank(board: WeightBoard, rank: Int): Boolean {
        return rank >= 1 && rank <= board.ranked.size
    }
}
