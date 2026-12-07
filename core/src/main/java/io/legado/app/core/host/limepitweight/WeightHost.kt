package io.legado.app.core.host.limepitweight

// Host 层：拆出合法 / 非法批次 → 批内归一化 → 加权打分 → 排序与占比分解。
// 约定：非法批次不进排名；归一化只在合法批内取极值，避免坏值拉偏全批。

/** 被拒收的批次条目：保留原批次与校验码，供留档复盘。 */
data class WeightRejected(
    val item: WeightItem,
    val code: WeightCode
)

/** 一次排序的完整结果：排名表、拒收表与所用方案一并返回。 */
data class WeightRankResult(
    val scheme: WeightScheme,
    val accepted: List<WeightRank>,
    val rejected: List<WeightRejected>,
    val totalInput: Int
)

/** 双权重排序主机；无外部状态，同入参同方案重复排序结果一致（幂等）。 */
class WeightHost {

    /** 校验单条批次；编号空串不判非法，由排名阶段补默认号。 */
    fun validate(item: WeightItem): WeightCode = WeightMath.check(item)

    /** 可用方案目录：按枚举顺序返回，供方案切换菜单复用。 */
    fun schemes(): List<WeightScheme> = WeightScheme.values().toList()

    /**
     * 批量排序。
     * 步骤：先拆合法 / 非法；合法批内取成革率与工时极值做归一化；
     * 逐条打分并拆占比；按分数降序、编号升序排定；截取 TopK。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): WeightRankResult {
        val rejected = mutableListOf<WeightRejected>()
        val acceptedItems = mutableListOf<WeightItem>()
        items.forEach { item ->
            val code = validate(item)
            if (code == WeightCode.OK) acceptedItems.add(item) else rejected.add(WeightRejected(item, code))
        }
        if (acceptedItems.isEmpty()) {
            return WeightRankResult(scheme, emptyList(), rejected, items.size)
        }
        val yieldMin = acceptedItems.minOf { it.yieldRatio }
        val yieldMax = acceptedItems.maxOf { it.yieldRatio }
        val hoursMin = acceptedItems.minOf { it.laborHours }
        val hoursMax = acceptedItems.maxOf { it.laborHours }
        val ranked = acceptedItems.map { item ->
            val yNorm = WeightMath.normalizeYield(item.yieldRatio, yieldMin, yieldMax)
            val lNorm = WeightMath.normalizeLabor(item.laborHours, hoursMin, hoursMax)
            val yContrib = WeightMath.yieldContribution(yNorm, scheme)
            val lContrib = WeightMath.laborContribution(lNorm, scheme)
            val total = WeightMath.score(yNorm, lNorm, scheme)
            val shares = WeightMath.shares(total, yContrib, lContrib)
            WeightRank(
                id = resolveId(item),
                rank = 0,
                score = total,
                yieldContrib = yContrib,
                laborContrib = lContrib,
                yieldShare = shares.first,
                laborShare = shares.second,
                rawYield = item.yieldRatio,
                rawHours = item.laborHours
            )
        }.sortedWith(
            compareByDescending<WeightRank> { it.score }
                .thenBy { it.id }
        )
        val numbered = ranked.mapIndexed { index, rank -> rank.copy(rank = index + 1) }
        val safeK = if (topK < 0) 0 else topK
        val top = numbered.take(safeK)
        return WeightRankResult(scheme, top, rejected, items.size)
    }

    /**
     * 两套方案对照：同一批合法批次分别排序，返回两套排名编号表。
     * 用途：看方案切换会不会改变批次先后；不合并、不改写原表。
     */
    fun compareSchemes(items: List<WeightItem>): Map<WeightScheme, List<String>> {
        val out = mutableMapOf<WeightScheme, List<String>>()
        schemes().forEach { scheme ->
            out[scheme] = rank(items, scheme, Int.MAX_VALUE).accepted.map { it.id }
        }
        return out
    }

    /** 方案间名次变动条数：同一编号在两套表中的位次差绝对值之和的条目数口径。 */
    fun rankFlipCount(items: List<WeightItem>, first: WeightScheme, second: WeightScheme): Int {
        val firstOrder = rank(items, first, Int.MAX_VALUE).accepted
        val secondOrder = rank(items, second, Int.MAX_VALUE).accepted
        val firstPos = firstOrder.mapIndexed { i, r -> r.id to i }.toMap()
        val secondPos = secondOrder.mapIndexed { i, r -> r.id to i }.toMap()
        var flips = 0
        firstPos.forEach { (id, pos) ->
            val other = secondPos[id] ?: return@forEach
            if (other != pos) flips += 1
        }
        return flips
    }

    /** 单条贡献分解（不参与排序）：供详情页直接引用同口径结果。 */
    fun decompose(item: WeightItem, scheme: WeightScheme, peers: List<WeightItem>): WeightRank? {
        if (validate(item) != WeightCode.OK) return null
        val legal = peers.filter { validate(it) == WeightCode.OK }
        if (legal.isEmpty()) return null
        val yieldMin = legal.minOf { it.yieldRatio }
        val yieldMax = legal.maxOf { it.yieldRatio }
        val hoursMin = legal.minOf { it.laborHours }
        val hoursMax = legal.maxOf { it.laborHours }
        val yNorm = WeightMath.normalizeYield(item.yieldRatio, yieldMin, yieldMax)
        val lNorm = WeightMath.normalizeLabor(item.laborHours, hoursMin, hoursMax)
        val yContrib = WeightMath.yieldContribution(yNorm, scheme)
        val lContrib = WeightMath.laborContribution(lNorm, scheme)
        val total = WeightMath.score(yNorm, lNorm, scheme)
        val shares = WeightMath.shares(total, yContrib, lContrib)
        return WeightRank(
            id = resolveId(item),
            rank = 0,
            score = total,
            yieldContrib = yContrib,
            laborContrib = lContrib,
            yieldShare = shares.first,
            laborShare = shares.second,
            rawYield = item.yieldRatio,
            rawHours = item.laborHours
        )
    }

    /** 编号兜底：空串补 “批次-序号” 之外的固定默认号，保证排名表编号确定。 */
    private fun resolveId(item: WeightItem): String =
        if (item.id.isBlank()) "未编号" else item.id

    /** 拒收原因码分布：按码计数，供复盘哪类坏值最多。 */
    fun rejectedTally(result: WeightRankResult): Map<WeightCode, Int> {
        val tally = mutableMapOf<WeightCode, Int>()
        result.rejected.forEach { entry ->
            tally[entry.code] = (tally[entry.code] ?: 0) + 1
        }
        return tally
    }
}
