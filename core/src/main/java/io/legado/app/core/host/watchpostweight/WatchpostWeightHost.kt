package io.legado.app.core.host.watchpostweight

/**
 * 烽燧线路双权重排序 Host。
 * 适用条件：纯函数、无平台依赖；非法线路标记 valid=false 排在队尾，不抛异常、不给 null。
 * 口径：距离与时延先按批内最大值归一，再按方案权重折算贡献，总分越高越优先。
 */
object WatchpostWeightHost {

    /** 校验单条线路：标识非空，距离与时延为有限值且不为负。 */
    private fun isValid(route: WeightRoute): Boolean {
        if (route.id.isBlank()) return false
        if (!route.distanceKm.isFinite() || route.distanceKm < 0.0) return false
        if (!route.delaySeconds.isFinite() || route.delaySeconds < 0.0) return false
        return true
    }

    /**
     * 全量排序：有效线路按总分降序，并列时按 id 升序保证确定性；非法线路排尾、名次 0。
     * 为什么并列按 id 升序：排序结果必须可复现，不能依赖输入顺序或哈希遍历。
     */
    fun rank(routes: List<WeightRoute>, scheme: WeightScheme): List<ScoredRoute> {
        val validRoutes = routes.filter { isValid(it) }
        val maxDist = validRoutes.maxOfOrNull { it.distanceKm } ?: 0.0
        val maxDelay = validRoutes.maxOfOrNull { it.delaySeconds } ?: 0.0
        val scored = routes.map { route ->
            if (isValid(route)) {
                scoreOne(route, scheme, maxDist, maxDelay)
            } else {
                ScoredRoute(route.id, scheme.label, -1.0, 0.0, 0.0, 0, valid = false)
            }
        }
        val ordered = scored.filter { it.valid }
            .sortedWith(compareByDescending<ScoredRoute> { it.totalScore }.thenBy { it.id })
            .mapIndexed { index, r -> r.copy(rank = index + 1) }
        val tail = scored.filter { !it.valid }
        return ordered + tail
    }

    /** 取前 K 名；K 非正时返回空表，非法线路不会混入榜单。 */
    fun topK(routes: List<WeightRoute>, scheme: WeightScheme, k: Int): List<ScoredRoute> {
        if (k <= 0) return emptyList()
        return rank(routes, scheme).filter { it.valid }.take(k)
    }

    /**
     * 单条打分与贡献分解。
     * 归一化以批内最大值为分母：max 为 0 时归一值取 0，避免除零。
     * distPart = 距离权重 ×(1-距离归一)，delayPart 同理；总分即两部分之和。
     */
    private fun scoreOne(
        route: WeightRoute,
        scheme: WeightScheme,
        maxDist: Double,
        maxDelay: Double
    ): ScoredRoute {
        val distNorm = if (maxDist > 0.0) route.distanceKm / maxDist else 0.0
        val delayNorm = if (maxDelay > 0.0) route.delaySeconds / maxDelay else 0.0
        val distPart = scheme.wDist * (1.0 - distNorm)
        val delayPart = scheme.wDelay * (1.0 - delayNorm)
        return ScoredRoute(
            id = route.id,
            scheme = scheme.label,
            totalScore = distPart + delayPart,
            distPart = distPart,
            delayPart = delayPart,
            rank = 0,
            valid = true
        )
    }

    /** 两套方案清单，供展示层切换。 */
    fun schemes(): List<WeightScheme> = WeightScheme.values().toList()

    /** 方案名清单，供切换控件枚举展示。 */
    fun schemeNames(): List<String> = schemes().map { it.label }

    /** 默认方案：调用方未指定方案时回退等权均衡，保证排序入口必有方案。 */
    fun defaultScheme(): WeightScheme = WeightScheme.EQUAL

    /**
     * 单条线路归一化与分解：先除批内最大值，再按方案权重折算两部分贡献。
     * 适用条件：maxDist/maxDelay 为同批有效线路的最大值；外部复算分解时复用此口径。
     */
    fun normalize(
        route: WeightRoute,
        scheme: WeightScheme,
        maxDist: Double,
        maxDelay: Double
    ): NormalizedRoute {
        val distNorm = if (maxDist > 0.0) route.distanceKm / maxDist else 0.0
        val delayNorm = if (maxDelay > 0.0) route.delaySeconds / maxDelay else 0.0
        val distPart = scheme.wDist * (1.0 - distNorm)
        val delayPart = scheme.wDelay * (1.0 - delayNorm)
        return NormalizedRoute(
            id = route.id,
            distNorm = distNorm,
            delayNorm = delayNorm,
            distPart = distPart,
            delayPart = delayPart,
            totalScore = distPart + delayPart
        )
    }

    /** 得分落档：0.7 以上首选，0.4 以上可用，其余勉强；负分归勉强。 */
    fun bandOf(score: Double): ScoreBand =
        ScoreBand.values().firstOrNull { score >= it.minScore } ?: ScoreBand.WEAK

    /**
     * 两方案名次对照：同一线路在等权与时延优先两套榜单中的名次差。
     * 名次从 1 起；非法线路不参与对照。
     */
    fun compareRanks(routes: List<WeightRoute>): List<SchemeMatch> {
        val equal = rank(routes, WeightScheme.EQUAL).filter { it.valid }
        val latency = rank(routes, WeightScheme.LATENCY_FIRST).filter { it.valid }
        val equalRank = equal.withIndex().associate { it.value.id to it.index + 1 }
        val latencyRank = latency.withIndex().associate { it.value.id to it.index + 1 }
        val matches = ArrayList<SchemeMatch>()
        for (id in equalRank.keys) {
            val e = equalRank.getValue(id)
            val l = latencyRank[id] ?: 0
            matches.add(SchemeMatch(id, e, l, e - l))
        }
        return matches.sortedBy { it.id }
    }

    /** 线路健全度标签：合法为"可用"，非法标注具体短板，供排障直接读。 */
    fun sanityLabel(route: WeightRoute): String {
        if (route.id.isBlank()) return "标识缺失"
        if (!route.distanceKm.isFinite() || route.distanceKm < 0.0) return "距离非法"
        if (!route.delaySeconds.isFinite() || route.delaySeconds < 0.0) return "时延非法"
        return "可用"
    }

    /** 榜首线路标识；空批返回空串，调用方不必判空。 */
    fun bestRoute(routes: List<WeightRoute>, scheme: WeightScheme): String =
        rank(routes, scheme).firstOrNull { it.valid }?.id ?: ""

    /** 指定线路名次；非法或未命中返回 0。 */
    fun rankOf(id: String, routes: List<WeightRoute>, scheme: WeightScheme): Int =
        rank(routes, scheme).firstOrNull { it.id == id && it.valid }?.rank ?: 0

    /** 有效线路中的末位；空批返回 null，由调用方给兜底评语。 */
    fun worstValid(routes: List<WeightRoute>, scheme: WeightScheme): ScoredRoute? =
        rank(routes, scheme).filter { it.valid }.lastOrNull()
}
