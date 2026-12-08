package io.legado.app.core.host.vatchamberblank

/**
 * 六种兜底场景宿主：坏输入一律归一化成确定对象，禁 null、禁抛异常。
 * 为什么每场景一个工厂方法：归一化口径按场景分列，便于测试逐条锁死，也避免一个大 when 互相串味。
 */
class VatChamberBlankHost {

    /**
     * 兜底主入口：按场景分派到对应归一化分支，再挂边界复核报告；返回值字段全部非空有限。
     * 为什么分派与复核收口在这一个入口：各场景归一化限值与边界回查只此一处串起来，
     * 避免场景分支各自校验造成口径漂移，上层拿到的结果字段必然在档。
     */
    fun triage(input: BlankInput): BlankResult {
        val result = when (input.kind) {
            BlankKind.EMPTY_VAT -> emptyVat(input.feedKg, input.kojiRatio, input.agingDays)
            BlankKind.ZERO_FEED -> zeroFeed(input.vatCapacity, input.kojiRatio, input.agingDays)
            BlankKind.NEGATIVE_RATIO -> negativeRatio(input.vatCapacity, input.feedKg, input.agingDays)
            BlankKind.ALL_NAN -> allNan()
            BlankKind.OVER_MAX -> overMax(input.vatCapacity, input.feedKg, input.kojiRatio, input.agingDays)
            BlankKind.UNDER_MIN -> underMin(input.vatCapacity, input.feedKg, input.kojiRatio, input.agingDays)
        }
        return withReport(result)
    }

    /**
     * 批量兜底：逐条归一化，单条坏值不波及整批；空清单返空列表。
     * 为什么逐条隔离：上层导入历史批次时，一条越界记录不应让整批兜底结果落空。
     */
    fun normalizeAll(inputs: List<BlankInput>): List<BlankResult> {
        if (inputs.isEmpty()) {
            return emptyList()
        }
        return inputs.map { triage(it) }
    }

    /** 批次汇总：处理条数、降级条数、一次入档条数与分场景计数，口径与逐条结果一致。 */
    fun summarize(results: List<BlankResult>): BlankBatchReport {
        val processed = results.size
        val degraded = results.count { it.degraded }
        val clean = processed - degraded
        val byKind = results.groupingBy { it.kind }.eachCount()
        return BlankBatchReport(
            processed = processed,
            degraded = degraded,
            clean = clean,
            byKind = byKind
        )
    }

    /**
     * 场景默认入参：为每种兜底场景给一套安全原始值，供空态演示与测试夹具复用。
     * 为什么按场景给默认值：不同场景的坏点不同，统一一套默认值会掩盖场景间口径差异。
     */
    fun defaultInput(kind: BlankKind): BlankInput {
        return when (kind) {
            BlankKind.EMPTY_VAT -> BlankInput(kind, 0.0, FEED_MIN, RATIO_MIN, 0L)
            BlankKind.ZERO_FEED -> BlankInput(kind, VAT_MIN, FEED_MIN, RATIO_MIN, 0L)
            BlankKind.NEGATIVE_RATIO -> BlankInput(kind, VAT_MIN, FEED_MIN, -0.1, 0L)
            BlankKind.ALL_NAN -> BlankInput(kind, Double.NaN, Double.NaN, Double.NaN, 0L)
            BlankKind.OVER_MAX -> BlankInput(kind, VAT_MAX, FEED_MAX, RATIO_MAX, AGING_MAX_DAYS)
            BlankKind.UNDER_MIN -> BlankInput(kind, VAT_MIN, FEED_MIN, RATIO_MIN, 0L)
        }
    }

    /** 边界是否全部入档：四字段复核全过才算归一化干净，供清单筛选用。 */
    fun isWithinBounds(result: BlankResult): Boolean {
        return result.report.fieldCount == BOUNDARY_FIELD_TOTAL
    }

    /**
     * 分场景汇总：按场景分组计数并算降级占比，按场景名排序保证输出顺序确定可复现。
     * 为什么占比单列：同一坏输入在不同批次里反复出现时，占比比绝对条数更能定位高发场景。
     */
    fun kindSummaries(results: List<BlankResult>): List<KindSummary> {
        if (results.isEmpty()) {
            return emptyList()
        }
        return results.groupBy { it.kind }.map { (kind, group) ->
            val count = group.size
            val degraded = group.count { it.degraded }
            val share = if (count == 0) 0.0 else degraded.toDouble() / count
            KindSummary(kind = kind, count = count, degradedShare = share)
        }.sortedBy { it.kind.name }
    }

    /** 空酿缸：缸容归下限，投料与曲比取安全值，陈酿天数钳到合法区间。 */
    fun emptyVat(feedKg: Double, ratio: Double, agingDays: Long): BlankResult {
        return BlankResult(
            kind = BlankKind.EMPTY_VAT,
            capacity = VAT_MIN,
            feedKg = safeDouble(feedKg, FEED_MIN),
            ratio = safeDouble(ratio, RATIO_MIN),
            agingDays = clampAging(agingDays),
            degraded = true,
            note = "空酿缸：缸容归下限，其余参数取安全值",
            errorCode = BlankErrorCode.FALLBACK_APPLIED,
            report = emptyReport()
        )
    }

    /** 零投料：投料强制归零，缸容与曲比保留安全值；零投料本身不构成发酵批次。 */
    fun zeroFeed(capacity: Double, ratio: Double, agingDays: Long): BlankResult {
        return BlankResult(
            kind = BlankKind.ZERO_FEED,
            capacity = safeDouble(capacity, VAT_MIN),
            feedKg = FEED_MIN,
            ratio = safeDouble(ratio, RATIO_MIN),
            agingDays = clampAging(agingDays),
            degraded = true,
            note = "零投料：投料量归零，按空批次兜底",
            errorCode = BlankErrorCode.FALLBACK_APPLIED,
            report = emptyReport()
        )
    }

    /** 负曲比：曲比钳到下限零，缸容与投料保留安全值；负曲比无工艺意义，不参与测算。 */
    fun negativeRatio(capacity: Double, feedKg: Double, agingDays: Long): BlankResult {
        return BlankResult(
            kind = BlankKind.NEGATIVE_RATIO,
            capacity = safeDouble(capacity, VAT_MIN),
            feedKg = safeDouble(feedKg, FEED_MIN),
            ratio = RATIO_MIN,
            agingDays = clampAging(agingDays),
            degraded = true,
            note = "负曲比：曲比钳到下限零",
            errorCode = BlankErrorCode.FALLBACK_APPLIED,
            report = emptyReport()
        )
    }

    /** 参数全 NaN：三参数全部回默认安全值，陈酿天数归零；不保留任何非有限原值。 */
    fun allNan(): BlankResult {
        return BlankResult(
            kind = BlankKind.ALL_NAN,
            capacity = VAT_MIN,
            feedKg = FEED_MIN,
            ratio = RATIO_MIN,
            agingDays = 0L,
            degraded = true,
            note = "参数全 NaN：全部回默认安全值",
            errorCode = BlankErrorCode.FALLBACK_APPLIED,
            report = emptyReport()
        )
    }

    /** 极巨超上限：三项参数分别钳到各自上限，天数钳到天数上限；未超限的部分原样保留。 */
    fun overMax(capacity: Double, feedKg: Double, ratio: Double, agingDays: Long): BlankResult {
        return BlankResult(
            kind = BlankKind.OVER_MAX,
            capacity = safeDouble(capacity, VAT_MAX).coerceAtMost(VAT_MAX),
            feedKg = safeDouble(feedKg, FEED_MAX).coerceAtMost(FEED_MAX),
            ratio = safeDouble(ratio, RATIO_MAX).coerceAtMost(RATIO_MAX),
            agingDays = clampAging(agingDays).coerceAtMost(AGING_MAX_DAYS),
            degraded = true,
            note = "极巨输入：超上限部分钳到上限",
            errorCode = BlankErrorCode.FALLBACK_APPLIED,
            report = emptyReport()
        )
    }

    /** 极微低于下限：三项参数分别钳到各自下限；未低于下限的部分原样保留。 */
    fun underMin(capacity: Double, feedKg: Double, ratio: Double, agingDays: Long): BlankResult {
        return BlankResult(
            kind = BlankKind.UNDER_MIN,
            capacity = safeDouble(capacity, VAT_MIN).coerceAtLeast(VAT_MIN),
            feedKg = safeDouble(feedKg, FEED_MIN).coerceAtLeast(FEED_MIN),
            ratio = safeDouble(ratio, RATIO_MIN).coerceAtLeast(RATIO_MIN),
            agingDays = clampAging(agingDays).coerceAtLeast(0L),
            degraded = true,
            note = "极微输入：低于下限部分钳到下限",
            errorCode = BlankErrorCode.FALLBACK_APPLIED,
            report = emptyReport()
        )
    }

    /** 边界复核：逐字段回查是否入档，在档字段计数；归一化后理论上四字段全部入档。 */
    private fun withReport(result: BlankResult): BlankResult {
        val capacityOk = result.capacity in VAT_MIN..VAT_MAX
        val feedOk = result.feedKg in FEED_MIN..FEED_MAX
        val ratioOk = result.ratio in RATIO_MIN..RATIO_MAX
        val agingOk = result.agingDays in 0L..AGING_MAX_DAYS
        val fieldCount = listOf(capacityOk, feedOk, ratioOk, agingOk).count { it }
        return result.copy(
            report = BoundaryReport(capacityOk, feedOk, ratioOk, agingOk, fieldCount)
        )
    }

    /** 占位报告：工厂方法先挂空报告，统一由 withReport 回填，避免两处各写一遍边界口径。 */
    private fun emptyReport(): BoundaryReport {
        return BoundaryReport(false, false, false, false, 0)
    }

    /** 场景中文名查表：展示层直接取用，不在界面代码里再写一套场景译名映射。 */
    fun kindLabel(kind: BlankKind): String {
        return KIND_LABEL[kind] ?: "未知兜底"
    }

    /** 非有限值兜底：NaN 与无穷回默认值；有限值原样返回，不做区间钳制（钳制交场景分支）。 */
    private fun safeDouble(value: Double, default: Double): Double {
        return if (value.isNaN() || value.isInfinite()) default else value
    }

    /** 天数钳制：负值归零，超长陈酿钳到天数上限；Long 不涉浮点，无除零问题。 */
    private fun clampAging(agingDays: Long): Long {
        return agingDays.coerceIn(0L, AGING_MAX_DAYS)
    }

    companion object {
        /** 缸容下限（升）：与形制包口径一致，兜底归限值不再另造常数。 */
        const val VAT_MIN: Double = 1.0
        /** 缸容上限（升）。 */
        const val VAT_MAX: Double = 100000.0
        /** 投料下限（千克）。 */
        const val FEED_MIN: Double = 0.0
        /** 投料上限（千克）。 */
        const val FEED_MAX: Double = 10000.0
        /** 曲比下限。 */
        const val RATIO_MIN: Double = 0.0
        /** 曲比上限。 */
        const val RATIO_MAX: Double = 0.5
        /** 陈酿天数上限：十年为兜底口径，超出按超长期窖藏另案。 */
        const val AGING_MAX_DAYS: Long = 3650L
        /** 边界复核字段总数：缸容、投料、曲比、天数四项，与 BoundaryReport 字段一一对应。 */
        const val BOUNDARY_FIELD_TOTAL: Int = 4
        /** 场景中文名映射：与 BlankKind 枚举一一对应，展示层不再另造译名。 */
        val KIND_LABEL: Map<BlankKind, String> = mapOf(
            BlankKind.EMPTY_VAT to "空酿缸",
            BlankKind.ZERO_FEED to "零投料",
            BlankKind.NEGATIVE_RATIO to "负曲比",
            BlankKind.ALL_NAN to "参数全NaN",
            BlankKind.OVER_MAX to "极巨超上限",
            BlankKind.UNDER_MIN to "极微低于下限"
        )
    }
}
