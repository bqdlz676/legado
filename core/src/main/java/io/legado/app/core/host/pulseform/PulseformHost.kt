package io.legado.app.core.host.pulseform

// 宿主：只做校验、聚合与状态搬运，不引入平台依赖；所有非法入口都回退到空态并附错误码
// 收口取舍：空序列先判，任一报告不合法整案回退空态并记首个错误码；势能闭区间 [0,1]，端点等号合法、越界不截断；至数非负；至数分档左闭右开，4.0 / 6.0 边界归居中档；缺部缺候不补造剖面；并列主导候位按固定次序取先到者，同输入两次可复现；非法案字段恒有值、不给 null。
class PulseformHost {

    private var state: PulseformState = emptyState()

    fun state(): PulseformState = state

    fun stats(): PulseformStats = state.toStats()

    // 动作分发：Analyze 走校验聚合，Reset 回空；分发本身不出错
    fun dispatch(action: PulseformAction): PulseformResult = when (action) {
        is PulseformAction.Analyze -> submit(action.spec)
        PulseformAction.Reset -> reset()
    }

    // 主入口：空序列先判；再逐条出报告；任一报告不合法即整案回退空态并记首个错误码
    // 适用条件：调用方传整案序列；单条非法不污染已聚合的合法案，整案作废更符合古籍注记口径
    fun submit(spec: PulseformSpec): PulseformResult {
        if (spec.readings.isEmpty()) {
            return fail(PulseformError.EMPTY_SEQUENCE)
        }
        val reports = spec.readings.map { report(it) }
        val firstBad = reports.firstOrNull { !it.valid }
        if (firstBad != null) {
            return fail(firstBad.error)
        }
        val next = analyze(spec.readings, reports)
        state = next
        return PulseformResult(next, PulseformError.OK)
    }

    // 逐条校验顺序：先判有限性（NaN/Infinity 不参与数值比较），再判势能区间，最后判至数非负
    private fun validate(reading: PulseReading): PulseformError {
        if (!reading.value.isFinite()) {
            return PulseformError.NON_FINITE_VALUE
        }
        if (reading.value < VALUE_LOWER || reading.value > VALUE_UPPER) {
            return PulseformError.VALUE_OUT_OF_RANGE
        }
        if (reading.beats < 0) {
            return PulseformError.BEATS_NEGATIVE
        }
        return PulseformError.OK
    }

    private fun report(reading: PulseReading): PulseReadingReport {
        val error = validate(reading)
        return PulseReadingReport(
            siteLabel = reading.site.label,
            levelLabel = reading.level.label,
            value = reading.value,
            beats = reading.beats,
            valid = error == PulseformError.OK,
            error = error,
        )
    }

    // 聚合：至数取全案算术均值；三部、三候各出一份剖面；主导候位由三候均值决出
    private fun analyze(
        readings: List<PulseReading>,
        reports: List<PulseReadingReport>,
    ): PulseformState {
        val meanBeats = readings.map { it.beats }.average()
        val siteMean = averageBy(readings) { it.site }
        val levelMean = averageBy(readings) { it.level }
        val siteProfiles = siteProfiles(readings)
        val levelProfiles = levelProfiles(readings)
        val dominant = dominantLevel(levelMean)
        return PulseformState(
            readingCount = readings.size,
            meanBeats = meanBeats,
            beatBand = beatBandOf(meanBeats),
            dominantLevel = dominant,
            siteMeanValue = siteMean,
            levelMeanValue = levelMean,
            siteProfiles = siteProfiles,
            levelProfiles = levelProfiles,
            reports = reports,
            error = PulseformError.OK,
        )
    }

    // 三部剖面：逐部取样本数、势能均值、至数合计；部内无记录时不造剖面条目
    private fun siteProfiles(readings: List<PulseReading>): List<SiteProfile> =
        PulseSite.values().mapNotNull { site ->
            val group = readings.filter { it.site == site }
            if (group.isEmpty()) {
                return@mapNotNull null
            }
            SiteProfile(
                site = site,
                sampleCount = group.size,
                meanValue = group.map { it.value }.average(),
                totalBeats = group.sumOf { it.beats },
            )
        }

    // 三候剖面：逐候取样本数与势能均值；候内无记录时不出条目
    private fun levelProfiles(readings: List<PulseReading>): List<LevelProfile> =
        PulseLevel.values().mapNotNull { level ->
            val group = readings.filter { it.level == level }
            if (group.isEmpty()) {
                return@mapNotNull null
            }
            LevelProfile(
                level = level,
                sampleCount = group.size,
                meanValue = group.map { it.value }.average(),
            )
        }

    // 主导候位：并列时按 FU→ZHONG→CHEN 固定次序取先到者，保证同输入两次结果可复现
    private fun dominantLevel(levelMean: Map<PulseLevel, Double>): PulseLevel {
        var best = PulseLevel.FU
        var bestValue = Double.NEGATIVE_INFINITY
        for (level in PulseLevel.values()) {
            val candidate = levelMean[level] ?: 0.0
            if (candidate > bestValue) {
                best = level
                bestValue = candidate
            }
        }
        return best
    }

    // 至数分档：4.0 以下偏低，4.0..6.0 居中，6.0 以上偏高；只作文本统计，不作脉象断语
    private fun beatBandOf(meanBeats: Double): BeatBand = when {
        meanBeats < BEAT_MID_LOWER -> BeatBand.LOW
        meanBeats <= BEAT_MID_UPPER -> BeatBand.MID
        else -> BeatBand.HIGH
    }

    // 分组求均值：key 为三部或三候；组内势能取算术平均，缺组补 0.0 由读取侧兜底
    private fun <K> averageBy(
        readings: List<PulseReading>,
        key: (PulseReading) -> K,
    ): Map<K, Double> {
        val grouped = readings.groupBy(key)
        return grouped.mapValues { entry -> entry.value.map { it.value }.average() }
    }

    private fun reset(): PulseformResult {
        state = emptyState()
        return PulseformResult(state, PulseformError.OK)
    }

    private fun fail(error: PulseformError): PulseformResult {
        state = emptyState(error)
        return PulseformResult(state, error)
    }

    private fun emptyState(
        error: PulseformError = PulseformError.EMPTY_SEQUENCE,
    ): PulseformState = PulseformState(
        readingCount = 0,
        meanBeats = 0.0,
        beatBand = BeatBand.MID,
        dominantLevel = PulseLevel.ZHONG,
        siteMeanValue = emptyMap(),
        levelMeanValue = emptyMap(),
        siteProfiles = emptyList(),
        levelProfiles = emptyList(),
        reports = emptyList(),
        error = error,
    )

    companion object {
        // 势能取值上下界：0.0 伏匿，1.0 盛满；越界即码错，不做截断兼容
        const val VALUE_LOWER = 0.0
        const val VALUE_UPPER = 1.0
        // 至数分档边界：左闭右开写入 beatBandOf；边界值归入居中档
        const val BEAT_MID_LOWER = 4.0
        const val BEAT_MID_UPPER = 6.0
    }
}
