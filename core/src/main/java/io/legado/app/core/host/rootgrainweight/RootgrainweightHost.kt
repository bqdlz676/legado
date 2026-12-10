package io.legado.app.core.host.rootgrainweight

/**
 * 双权重排序 Host：按雕面面积与工时加权得分排根雕件，输出逐条贡献分解。
 * 口径：先在批次内 min-max 归一化，再加权求和；两套方案可切。
 *
 * 收口取舍：单件校验先于归一化，脏单件不参与 min-max 折算；全同值批次段分取中位 0.5 而不是压零，避免同质件被除零打成零分；档位从高档往低档反向比，主件门槛先卡；并列按 id 升序、同分组容差只吸收浮点误差，接近分不硬拉并列；TopK 超长度取全量、非正取空，不抛越界。
 */
class RootgrainweightHost {

    /**
     * 排序主入口。
     * 校验先于计算：空批次与脏单件都回错误码，不在脏数据上算归一化。
     */
    fun rank(
        pieces: List<RootgrainweightPiece>,
        scheme: RootgrainweightScheme
    ): RootgrainweightReport {
        if (pieces.isEmpty()) {
            return RootgrainweightReport(RootgrainweightCode.ERR_EMPTY, scheme, 0, emptyList())
        }
        val bad = pieces.firstOrNull { !pieceValid(it) }
        if (bad != null) {
            return RootgrainweightReport(RootgrainweightCode.ERR_PIECE, scheme, pieces.size, emptyList())
        }

        val normAreas = RootgrainweightNormalizer.minMax(pieces.map { it.areaMm2 })
        val normHours = RootgrainweightNormalizer.minMax(pieces.map { it.workHours })

        val ranked = pieces.mapIndexed { index, piece ->
            val nA = normAreas[index]
            val nH = normHours[index]
            val score = scheme.areaWeight * nA + scheme.hourWeight * nH
            val shares = splitShares(scheme, nA, nH, score)
            RootgrainweightRank(
                id = piece.id,
                rank = 0,
                score = score,
                normArea = nA,
                normHours = nH,
                areaShare = shares.first,
                hourShare = shares.second,
                areaMm2 = piece.areaMm2,
                workHours = piece.workHours,
                band = bandOf(score).label
            )
        }.sortedWith(compareByDescending<RootgrainweightRank> { it.score }.thenBy { it.id })
            .mapIndexed { index, rank -> rank.copy(rank = index + 1) }

        val areaValues = pieces.map { it.areaMm2 }
        val hourValues = pieces.map { it.workHours }
        val withPercentile = ranked.map { rank ->
            rank.copy(
                areaPercentile = RootgrainweightNormalizer.percentile(rank.areaMm2, areaValues),
                hourPercentile = RootgrainweightNormalizer.percentile(rank.workHours, hourValues)
            )
        }

        return RootgrainweightReport(RootgrainweightCode.OK, scheme, withPercentile.size, withPercentile)
    }

    /**
     * 批次均衡度：用极差相对均值的比衡量两维离散，避免面积与工时量纲不同直接比。
     * 面积离散更大判为料差主导，排单先分大料；工时离散更大判为工差主导，排单先分工深。
     */
    fun cohortBalance(pieces: List<RootgrainweightPiece>): RootgrainweightBalance {
        if (pieces.isEmpty()) {
            return RootgrainweightBalance(0.0, 0.0, false)
        }
        val areas = pieces.map { it.areaMm2 }
        val hours = pieces.map { it.workHours }
        val areaSpread = relativeSpread(areas)
        val hourSpread = relativeSpread(hours)
        return RootgrainweightBalance(
            areaSpread = areaSpread,
            hourSpread = hourSpread,
            areaDominated = areaSpread >= hourSpread
        )
    }

    /** 极差相对离散度：空序列记 0，均值为零时极差直接当离散度。 */
    private fun relativeSpread(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val range = (values.maxOrNull() ?: 0.0) - (values.minOrNull() ?: 0.0)
        val mean = values.sum() / values.size
        if (mean <= 0.0) return range
        return range / mean
    }

    /** 取前 K 名；K 非正取空，K 超长度取全量，不抛越界。 */
    fun topK(ranks: List<RootgrainweightRank>, k: Int): List<RootgrainweightRank> {
        if (k <= 0) return emptyList()
        return ranks.take(k)
    }

    /**
     * 得分归档：从高档往低档比，命中最低门槛即归该档。
     * 为什么反向比：主件门槛最高，先卡主件，落选再落辅件。
     */
    fun bandOf(score: Double): RootgrainweightBand = when {
        score >= RootgrainweightBand.A.minScore -> RootgrainweightBand.A
        score >= RootgrainweightBand.B.minScore -> RootgrainweightBand.B
        else -> RootgrainweightBand.C
    }

    /** 面积段领头件：归一化面积最高者；并列取编号靠前，结果确定。 */
    fun areaLeader(ranks: List<RootgrainweightRank>): RootgrainweightRank? =
        ranks.maxWithOrNull(compareByDescending<RootgrainweightRank> { it.normArea }.thenBy { it.id })

    /** 工时段领头件：归一化工时最高者；并列取编号靠前。 */
    fun hourLeader(ranks: List<RootgrainweightRank>): RootgrainweightRank? =
        ranks.maxWithOrNull(compareByDescending<RootgrainweightRank> { it.normHours }.thenBy { it.id })

    /**
     * 同分组：得分在容差内视为并列，供排单时知道哪些件可以同批下料。
     * 容差取 1e-9，只吸收浮点误差，不把接近分硬拉成并列。
     */
    fun tieGroups(ranks: List<RootgrainweightRank>): Map<Double, List<String>> {
        val groups = linkedMapOf<Double, MutableList<String>>()
        for (rank in ranks) {
            val key = groups.keys.firstOrNull { kotlin.math.abs(it - rank.score) <= 1e-9 }
                ?: rank.score
            groups.getOrPut(key) { mutableListOf() }.add(rank.id)
        }
        return groups.filterValues { it.size > 1 }
    }

    /**
     * 贡献分解：面积段贡献与工时段贡献各占总分多少。
     * 总分零时两段各记 0.5，避免除零；占比和在正常情况下为 1。
     */
    private fun splitShares(
        scheme: RootgrainweightScheme,
        nA: Double,
        nH: Double,
        score: Double
    ): Pair<Double, Double> {
        if (score <= 0.0) return 0.5 to 0.5
        val areaPart = scheme.areaWeight * nA
        val hourPart = scheme.hourWeight * nH
        return areaPart / score to hourPart / score
    }

    /** 单件校验：编号非空，面积与工时有限且非负。 */
    private fun pieceValid(piece: RootgrainweightPiece): Boolean {
        if (piece.id.isBlank()) return false
        if (!piece.areaMm2.isFinite() || piece.areaMm2 < 0.0) return false
        if (!piece.workHours.isFinite() || piece.workHours < 0.0) return false
        return true
    }
}
