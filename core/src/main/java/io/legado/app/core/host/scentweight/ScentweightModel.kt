package io.legado.app.core.host.scentweight

/**
 * 双权重排序纯计算模型：按留香时长与工时两套指标给囊品打分排序，输出 TopK 与逐条贡献分解。
 *
 * 为什么先做批内归一化：留香（小时）与工时（分钟）量纲不同，直接加权会被大数值绑架；
 * 各自批内压到 0–1 再加权，两套权重方案才可切可比。纯 JVM，无平台依赖，空批/零极差不除零。
 */

/** 权重方案：BALANCED 均衡（留香 0.5 / 工时 0.5）；DURATION_FIRST 留香优先（0.75 / 0.25）。 */
enum class WeightScheme(
    /** 留香时长权重：越大越看重留香久。 */
    val durationWeight: Double,
    /** 工时权重：越大越看重省时；工时为反向指标，打分时先取反向归一。 */
    val laborWeight: Double,
) {
    BALANCED(0.5, 0.5),
    DURATION_FIRST(0.75, 0.25),
}

/**
 * 待评囊品。
 *
 * @property id 囊品标识；@property durationHours 留香时长（小时，越长越好）；
 * @property laborMinutes 制作工时（分钟，越短越好）。
 */
data class ScentItem(
    val id: String,
    val durationHours: Double,
    val laborMinutes: Double,
)

/**
 * 打分后的囊品（含贡献分解）。
 *
 * @property durationScore 留香段归一化分（0–1）；@property laborScore 工时段归一化分（0–1）；
 * @property score 加权总分；@property durationShare 留香段占总分比例；
 * @property laborShare 工时段占总分比例；@property rank 名次，1 起。
 */
data class ScoredItem(
    val item: ScentItem,
    val durationScore: Double,
    val laborScore: Double,
    val score: Double,
    val durationShare: Double,
    val laborShare: Double,
    val rank: Int,
) {

    /** 两段贡献之和：总分非零时应趋近 1，供校验侧核对分解闭合。 */
    fun shareSum(): Double = durationShare + laborShare

    /** 贡献明细映射：键名稳定，供壳层逐条展示两段占比。 */
    fun contributionReport(): Map<String, Double> = mapOf(
        "durationScore" to durationScore,
        "laborScore" to laborScore,
        "score" to score,
        "durationShare" to durationShare,
        "laborShare" to laborShare,
    )

    /** 是否进入前 K：名次 ≤ K 即入选；K ≤ 0 时一律不入选。 */
    fun isWithinTop(k: Int): Boolean = k > 0 && rank <= k
}

/**
 * 排序结论（不可变；列表均为空兜底，禁止 null）。
 *
 * @property scheme 本次使用的权重方案；@property ranked 全量打分排序结果；
 * @property topK 前 K 名；@property invalidIds 被剔除的非法囊品标识；
 * @property batchSize 入参总条数；@property validCount 进入打分的合法条数。
 */
data class RankingResult(
    val scheme: WeightScheme = WeightScheme.BALANCED,
    val ranked: List<ScoredItem> = emptyList(),
    val topK: List<ScoredItem> = emptyList(),
    val invalidIds: List<String> = emptyList(),
    val batchSize: Int = 0,
    val validCount: Int = 0,
) {

    /** 上榜标识列表：与 topK 同序，供壳层直接铺榜单。 */
    fun topIdList(): List<String> = topK.map { it.item.id }

    /** 全量名次标识列表：与 ranked 同序，供壳层对照名次表。 */
    fun rankedIds(): List<String> = ranked.map { it.item.id }

    /** 非法条数：与 invalidIds 同值，便于报告侧只读整数。 */
    fun invalidCount(): Int = invalidIds.size
}

/** 纯计算模型：无状态、不读钟、不做 IO。 */
object ScentweightModel {

    /** 单条合法性：时长与工时均须有限且非负；NaN 与负值剔出排序。 */
    fun isValid(item: ScentItem): Boolean =
        item.durationHours.isFinite() && item.laborMinutes.isFinite() &&
            item.durationHours >= 0.0 && item.laborMinutes >= 0.0

    /**
     * 正向归一化：(value - min) / (max - min)；极差为 0 时取中性 0.5，
     * 避免全批同值时除零，也不把同值误判成最差/最好。
     */
    fun normalize(value: Double, min: Double, max: Double): Double {
        val spread = max - min
        if (spread <= 0.0) return 0.5
        val clipped = value.coerceIn(min, max)
        return (clipped - min) / spread
    }

    /** 工时反向归一：越短越好，故用 1 减正向归一；零极差同样取中性 0.5。 */
    fun laborScore(labor: Double, min: Double, max: Double): Double =
        1.0 - normalize(labor, min, max)

    /** 方案文案键：供壳层标明本次排序按哪套权重。 */
    fun schemeLabel(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "scentweight.scheme.balanced"
        WeightScheme.DURATION_FIRST -> "scentweight.scheme.duration.first"
    }

    /** 方案权重拆对：留香权重与工时权重成对返回，供校验侧核对两套方案配比。 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> =
        scheme.durationWeight to scheme.laborWeight

    /** 留香极差：合法条目最小/最大留香，空批回 0–0，不抛异常。 */
    fun durationRange(valid: List<ScentItem>): Pair<Double, Double> {
        if (valid.isEmpty()) return 0.0 to 0.0
        return valid.minOf { it.durationHours } to valid.maxOf { it.durationHours }
    }

    /** 工时极差：合法条目最小/最大工时，空批回 0–0，供效率对照。 */
    fun laborRange(valid: List<ScentItem>): Pair<Double, Double> {
        if (valid.isEmpty()) return 0.0 to 0.0
        return valid.minOf { it.laborMinutes } to valid.maxOf { it.laborMinutes }
    }

    /** 榜首标识列表：按名次取 TopK 标识，空批返回空表，供壳层排榜单。 */
    fun topIds(result: RankingResult): List<String> = result.topK.map { it.item.id }

    /** 批次是否全合法：空批视为全合法（无可剔条目），供壳层送审前快速预检。 */
    fun allValid(items: List<ScentItem>): Boolean = items.all { isValid(it) }

    /** 分数极差：末位分与榜首分之差，空批回 0–0，供壳层看整批区分度。 */
    fun scoreRange(ranked: List<ScoredItem>): Pair<Double, Double> {
        if (ranked.isEmpty()) return 0.0 to 0.0
        return ranked.minOf { it.score } to ranked.maxOf { it.score }
    }

    /** 榜首条目：优先取 TopK 首条，空批回占位条目，不返回 null。 */
    fun topItem(result: RankingResult): ScoredItem = result.topK.firstOrNull()
        ?: result.ranked.firstOrNull()
        ?: ScoredItem(ScentItem("", 0.0, 0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0)

    /** 单条性价比：留香时长 / 工时；工时为零回 0，避免除零，只作参考指标。 */
    fun efficiency(item: ScentItem): Double {
        if (item.laborMinutes <= 0.0) return 0.0
        return item.durationHours / item.laborMinutes
    }

    /** 方案总数：恒为两套，供校验侧核对方案清单长度。 */
    fun schemeCount(): Int = WeightScheme.values().size

    /** 条目标识清单：按入参顺序返回，供壳层列送审囊品。 */
    fun itemLabels(items: List<ScentItem>): List<String> = items.map { it.id }

    /** 合法条目清单：剔出非法后按原序返回，供壳层看送审余量。 */
    fun validItems(items: List<ScentItem>): List<ScentItem> = items.filter { isValid(it) }

    /** 非法标识清单：与排序结论口径一致，单列送预检用。 */
    fun invalidItemIds(items: List<ScentItem>): List<String> =
        items.filterNot { isValid(it) }.map { it.id }

    /** 方案标签清单：两套方案文案键一次列出，供壳层铺方案切换选项。 */
    fun schemeLabels(): List<String> = WeightScheme.values().map { schemeLabel(it) }

    /** 评分是否入围：分数大于 0 视为可上榜，零分条目不入选展示。 */
    fun hasScore(item: ScoredItem): Boolean = item.score > 0.0

    /** 合法条目平均留香：空批回 0，避免除零；供壳层看整批留香水位。 */
    fun averageDuration(valid: List<ScentItem>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.durationHours } / valid.size
    }

    /** 合法条目平均工时：空批回 0；与平均留香并列展示批面效率。 */
    fun averageLabor(valid: List<ScentItem>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.laborMinutes } / valid.size
    }

    /**
     * 批量打分排序。
     *
     * @param items 全批囊品；@param scheme 权重方案；@param k 取前 K，K ≤ 0 时不取 TopK。
     * 口径：非法条目先剔出并记 invalidIds；余量为空时返回空结论，不抛异常。
     */
    fun rank(items: List<ScentItem>, scheme: WeightScheme, k: Int): RankingResult {
        val valid = items.filter { isValid(it) }
        val invalidIds = items.filterNot { isValid(it) }.map { it.id }
        if (valid.isEmpty()) {
            return RankingResult(
                scheme = scheme,
                invalidIds = invalidIds,
                batchSize = items.size,
                validCount = 0,
            )
        }
        val minDuration = valid.minOf { it.durationHours }
        val maxDuration = valid.maxOf { it.durationHours }
        val minLabor = valid.minOf { it.laborMinutes }
        val maxLabor = valid.maxOf { it.laborMinutes }
        val scored = valid.map { item ->
            val dScore = normalize(item.durationHours, minDuration, maxDuration)
            val lScore = laborScore(item.laborMinutes, minLabor, maxLabor)
            val raw = scheme.durationWeight * dScore + scheme.laborWeight * lScore
            val total = if (raw <= 0.0) 0.0 else raw
            // 贡献占比：总分非零时按两段加权贡献拆；总分零则两段均记 0，避免 0/0。
            val dShare = if (total > 0.0) scheme.durationWeight * dScore / total else 0.0
            val lShare = if (total > 0.0) scheme.laborWeight * lScore / total else 0.0
            ScoredItem(
                item = item,
                durationScore = dScore,
                laborScore = lScore,
                score = total,
                durationShare = dShare,
                laborShare = lShare,
                rank = 0,
            )
        }
        val ordered = scored.sortedByDescending { it.score }.mapIndexed { index, s ->
            s.copy(rank = index + 1)
        }
        val topN = if (k > 0) ordered.take(k) else emptyList()
        return RankingResult(
            scheme = scheme,
            ranked = ordered,
            topK = topN,
            invalidIds = invalidIds,
            batchSize = items.size,
            validCount = valid.size,
        )
    }

    /** 批面报告：平均留香、平均工时、合法/非法条数与榜首标识，一次汇总供壳层展示。 */
    fun report(result: RankingResult): WeightReport {
        val topId = result.topK.firstOrNull()?.item?.id ?: result.ranked.firstOrNull()?.item?.id ?: ""
        return WeightReport(
            scheme = result.scheme,
            batchSize = result.batchSize,
            validCount = result.validCount,
            invalidCount = result.invalidIds.size,
            averageDuration = averageDuration(result.ranked.map { it.item }),
            averageLabor = averageLabor(result.ranked.map { it.item }),
            topId = topId,
        )
    }
}

/** 批面排序报告（不可变；均值为 Double，计数为整数，禁止 null）。 */
data class WeightReport(
    val scheme: WeightScheme = WeightScheme.BALANCED,
    val batchSize: Int = 0,
    val validCount: Int = 0,
    val invalidCount: Int = 0,
    val averageDuration: Double = 0.0,
    val averageLabor: Double = 0.0,
    val topId: String = "",
) {

    /** 合法占比：批数为零回 0，避免除零；供壳层看送审合格率。 */
    fun validRatio(): Double = if (batchSize == 0) 0.0 else validCount.toDouble() / batchSize

    /** 非法占比：与 validRatio 互补，批数为零同样回 0。 */
    fun invalidRatio(): Double = if (batchSize == 0) 0.0 else invalidCount.toDouble() / batchSize
}
