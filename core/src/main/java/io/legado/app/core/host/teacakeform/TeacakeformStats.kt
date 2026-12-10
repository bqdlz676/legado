package io.legado.app.core.host.teacakeform

/**
 * 茶形规格汇总统计：累计解析次数、合法/非法分布、茶水比与耐泡次均值、最耐泡记录、
 * 茶水比档/耐泡档/紧密度档分布与总注水量。
 *
 * 为什么统计放在独立类而不是 Host 内字段：Host 保持单次解析的纯状态，跨多次 resolve 的
 * 累计量由 Stats 持有；清空/重置统计不影响下一次解析，两条生命周期互不绑架。
 * 全部为内存纯整数/浮点累计，不做 IO，不读时钟。
 */
class TeacakeformStats {

    /** 累计 resolve 条数（含非法）。 */
    var eventTotal: Int = 0
        private set

    /** 合法条数。 */
    var okCount: Int = 0
        private set

    /** 非法条数。 */
    var invalidCount: Int = 0
        private set

    /** 合法结果茶水比累计，用于求均值；非法不计入，避免零值拉低均值。 */
    private var ratioSum: Double = 0.0

    /** 合法结果耐泡次累计。 */
    private var brewSum: Int = 0

    /** 合法结果注水量累计（ml），用于看这批茶一共要备多少水。 */
    private var waterSum: Double = 0.0

    /** 出现过的最高耐泡次；无合法记录时为 0。 */
    var maxBrew: Int = 0
        private set

    /** 出现过的最低耐泡次；无合法记录为 0。 */
    var minBrew: Int = 0
        private set

    /** 出现过的最高茶水比；无合法记录为 0.0。 */
    var maxRatio: Double = 0.0
        private set

    /** 出现过的最低茶水比；无合法记录为 0.0。 */
    var minRatio: Double = 0.0
        private set

    /** 按归因码计数：错误码分布用于前端给“规格问题”分组提示。 */
    private val reasonCounts: MutableMap<FormReason, Int> = mutableMapOf()

    /** 按茶形类别计数：区分饼茶/散茶各自的解析量。 */
    private val kindCounts: MutableMap<FormKind, Int> = mutableMapOf()

    /** 茶水比档计数：浓/适中/淡。 */
    private val ratioBandCounts: MutableMap<String, Int> = mutableMapOf()

    /** 耐泡档计数：少/中/多。 */
    private val brewBandCounts: MutableMap<String, Int> = mutableMapOf()

    /** 紧密度档计数：松/中/紧/未知。 */
    private val tierCounts: MutableMap<CompactTier, Int> = mutableMapOf()

    private val hostProbe = TeacakeformHost()

    /**
     * 记录一条解析结果。幂等：同一条结果重复 record 会重复计数，调用方需自行避免重复上报；
     * 本类不做对象指纹去重，因为跨批次同值结果本就应当分别计入。
     */
    fun record(result: FormResult, kind: FormKind) {
        eventTotal += 1
        kindCounts[kind] = (kindCounts[kind] ?: 0) + 1
        reasonCounts[result.reason] = (reasonCounts[result.reason] ?: 0) + 1
        tierCounts[result.tier] = (tierCounts[result.tier] ?: 0) + 1
        if (result.valid) {
            okCount += 1
            ratioSum += result.ratio
            brewSum += result.brewCount
            waterSum += result.waterMl
            maxBrew = maxOf(maxBrew, result.brewCount)
            minBrew = if (minBrew == 0) result.brewCount else minOf(minBrew, result.brewCount)
            maxRatio = if (maxRatio == 0.0) result.ratio else maxOf(maxRatio, result.ratio)
            minRatio = if (minRatio == 0.0) result.ratio else minOf(minRatio, result.ratio)
            val rb = hostProbe.ratioBand(result.ratio)
            ratioBandCounts[rb] = (ratioBandCounts[rb] ?: 0) + 1
            val bb = hostProbe.brewBand(result.brewCount)
            brewBandCounts[bb] = (brewBandCounts[bb] ?: 0) + 1
        } else {
            invalidCount += 1
        }
    }

    /** 批量记录：与逐条 record 口径一致，省去调用方循环。 */
    fun recordBatch(results: List<Pair<FormResult, FormKind>>) {
        for ((result, kind) in results) record(result, kind)
    }

    /** 合法条目的平均茶水比；无合法记录时返回 0.0，不返 null、不抛除零异常。 */
    fun averageRatio(): Double = if (okCount == 0) 0.0 else ratioSum / okCount

    /** 合法条目的平均耐泡次，取整返回；无合法记录时为 0。 */
    fun averageBrew(): Int = if (okCount == 0) 0 else brewSum / okCount

    /** 合法条目平均注水量（ml）；无合法记录为 0.0。 */
    fun averageWaterMl(): Double = if (okCount == 0) 0.0 else waterSum / okCount

    /** 这批合法条目累计备水量（ml）；前端煮水提示直接取用。 */
    fun totalWaterMl(): Double = waterSum

    /** 耐泡次跨度：最高减最低；无合法记录为 0。 */
    fun brewSpread(): Int = if (okCount == 0) 0 else maxBrew - minBrew

    /** 某归因码出现次数；未出现返回 0。 */
    fun countOf(reason: FormReason): Int = reasonCounts[reason] ?: 0

    /** 某茶形类别出现次数；未出现返回 0。 */
    fun countOfKind(kind: FormKind): Int = kindCounts[kind] ?: 0

    /** 某茶水比档出现次数；未出现返回 0。 */
    fun countOfRatioBand(band: String): Int = ratioBandCounts[band] ?: 0

    /** 某耐泡档出现次数；未出现返回 0。 */
    fun countOfBrewBand(band: String): Int = brewBandCounts[band] ?: 0

    /** 某紧密度档出现次数；未出现返回 0。 */
    fun countOfTier(tier: CompactTier): Int = tierCounts[tier] ?: 0

    /** 合法占比：0.0–1.0；空记录为 0.0，供进度条/提示直接取用。 */
    fun validRatio(): Double = if (eventTotal == 0) 0.0 else okCount.toDouble() / eventTotal

    /** 是否有过任何解析记录。 */
    fun hasRecords(): Boolean = eventTotal > 0

    /** 重置全部累计：用于一批规格分析结束后开新一批，避免跨批污染均值。 */
    fun reset() {
        eventTotal = 0
        okCount = 0
        invalidCount = 0
        ratioSum = 0.0
        brewSum = 0
        waterSum = 0.0
        maxBrew = 0
        minBrew = 0
        maxRatio = 0.0
        minRatio = 0.0
        reasonCounts.clear()
        kindCounts.clear()
        ratioBandCounts.clear()
        brewBandCounts.clear()
        tierCounts.clear()
    }
}
