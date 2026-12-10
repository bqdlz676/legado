package io.legado.app.core.host.herbstep

// 宿主：校验药力指数、求全方均值与极差、按写死的边界切五阶；非法入口回退空态并附码，不抛异常
class HerbstepHost {

    private var state: HerbStepState = emptyState()

    fun state(): HerbStepState = state

    fun stats(): HerbStepStats = state.toStats()

    fun dispatch(action: HerbStepAction): HerbStepResult = when (action) {
        is HerbStepAction.Classify -> classify(action.spec)
        HerbStepAction.Reset -> reset()
    }

    // 主入口：空序列先判；逐条校验有限性与区间；任一不合法整案回退，记首个错误码
    fun classify(spec: HerbStepSpec): HerbStepResult {
        if (spec.items.isEmpty()) {
            return fail(HerbStepError.EMPTY_SEQUENCE)
        }
        val firstBad = spec.items.firstOrNull { validate(it) != HerbStepError.OK }
        if (firstBad != null) {
            return fail(validate(firstBad))
        }
        val next = analyze(spec.items)
        state = next
        return HerbStepResult(next, HerbStepError.OK)
    }

    private fun validate(item: HerbIntensity): HerbStepError {
        if (!item.intensity.isFinite()) {
            return HerbStepError.NON_FINITE_VALUE
        }
        if (item.intensity < LOWER || item.intensity > UPPER) {
            return HerbStepError.OUT_OF_RANGE
        }
        return HerbStepError.OK
    }

    private fun analyze(items: List<HerbIntensity>): HerbStepState {
        val mean = items.map { it.intensity }.average()
        val min = items.minOf { it.intensity }
        val max = items.maxOf { it.intensity }
        val entries = items.map { item ->
            TierEntry(
                name = item.name,
                intensity = item.intensity,
                tier = tierOf(item.intensity),
            )
        }
        val reports = items.map { item ->
            HerbValidationReport(
                name = item.name,
                valid = validate(item) == HerbStepError.OK,
                error = validate(item),
            )
        }
        val counts = HerbStepTier.values().associateWith { tier ->
            items.count { tierOf(it.intensity) == tier }
        }
        val profiles = tierProfiles(entries)
        val meanRank = entries.map { it.tier.rank }.average()
        return HerbStepState(
            itemCount = items.size,
            meanIntensity = mean,
            minIntensity = min,
            maxIntensity = max,
            spread = max - min,
            tier = tierOf(mean),
            meanRank = meanRank,
            entries = entries,
            tierProfiles = profiles,
            bands = bandTable(),
            reports = reports,
            invalidCount = reports.count { !it.valid },
            tierCounts = counts,
            error = HerbStepError.OK,
        )
    }

    // 落阶判定（边界写死，左闭右开，等值升入上一阶）：
    // [80,100] 峻；[60,80) 猛；[40,60) 平；[20,40) 缓；[0,20) 和
    // 适用条件：输入已校验为 0.0..100.0 的有限值；越界值不进本函数
    fun tierOf(score: Double): HerbStepTier = when {
        score >= JUN_LOWER -> HerbStepTier.JUN
        score >= MENG_LOWER -> HerbStepTier.MENG
        score >= PING_LOWER -> HerbStepTier.PING
        score >= HUAN_LOWER -> HerbStepTier.HUAN
        else -> HerbStepTier.HE
    }

    // 边界表：与 tierOf 同一份常数，避免判定与注记两套口径；最高阶上界取闭区间上界
    private fun bandTable(): List<TierBand> = listOf(
        TierBand(HerbStepTier.JUN, JUN_LOWER, UPPER, HerbStepTier.JUN.label),
        TierBand(HerbStepTier.MENG, MENG_LOWER, JUN_LOWER, HerbStepTier.MENG.label),
        TierBand(HerbStepTier.PING, PING_LOWER, MENG_LOWER, HerbStepTier.PING.label),
        TierBand(HerbStepTier.HUAN, HUAN_LOWER, PING_LOWER, HerbStepTier.HUAN.label),
        TierBand(HerbStepTier.HE, LOWER, HUAN_LOWER, HerbStepTier.HE.label),
    )

    // 阶剖面：逐阶聚合味数与阶内均值；空阶不生成条目，注记层只看实际出现的阶
    private fun tierProfiles(entries: List<TierEntry>): List<TierProfile> =
        HerbStepTier.values().mapNotNull { tier ->
            val group = entries.filter { it.tier == tier }
            if (group.isEmpty()) {
                return@mapNotNull null
            }
            TierProfile(
                tier = tier,
                count = group.size,
                meanIntensity = group.map { it.intensity }.average(),
            )
        }

    private fun reset(): HerbStepResult {
        state = emptyState()
        return HerbStepResult(state, HerbStepError.OK)
    }

    private fun fail(error: HerbStepError): HerbStepResult {
        state = emptyState(error)
        return HerbStepResult(state, error)
    }

    private fun emptyState(
        error: HerbStepError = HerbStepError.EMPTY_SEQUENCE,
    ): HerbStepState = HerbStepState(
        itemCount = 0,
        meanIntensity = 0.0,
        minIntensity = 0.0,
        maxIntensity = 0.0,
        spread = 0.0,
        tier = HerbStepTier.HE,
        meanRank = 0.0,
        entries = emptyList(),
        tierProfiles = emptyList(),
        bands = bandTable(),
        reports = emptyList(),
        invalidCount = 0,
        tierCounts = emptyMap(),
        error = error,
    )

    companion object {
        const val LOWER = 0.0
        const val UPPER = 100.0
        const val JUN_LOWER = 80.0
        const val MENG_LOWER = 60.0
        const val PING_LOWER = 40.0
        const val HUAN_LOWER = 20.0
    }
}
