package io.legado.app.core.host.weirstep

/** 宿主状态：Empty 初始；Ready 落阶；Failed 水位或边界非法。 */
enum class WeirStepStage { Empty, Ready, Failed }

/**
 * 水位五阶归级状态机（纯 JVM，不读钟、不 IO）。
 *
 * 阶位：0 枯水阶 / 1 低水阶 / 2 常水阶 / 3 高水阶 / 4 汛水阶，由四条分界切出。
 * 等值归属写死为左闭右开：水位恰等于某条分界时归入较丰一阶（上一阶）。
 * 为什么这样归：水文整编惯例把临界值计入较高一档，避免同一边界两侧各算一半造成统计漂移；
 * 测试用四条分界的等值用例逐条锁死，改口径即变红。
 */
class WeirstepHost {

    /** 当前归级结论（不可变，外部只读）。 */
    var state: WeirStepResolution = emptyResolution()
        private set

    /** 宿主状态。 */
    var stage: WeirStepStage = WeirStepStage.Empty
        private set

    /** 最近一次失败归因码序数；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 只读累计台账。 */
    var stats: WeirstepStats = WeirstepStats.Empty
        private set

    /**
     * 事件入口：Inspect 归级，Reset 回空态。
     * 为什么归级与复位收口在本方法：结论与台账只随本入口推进，外部不就地改阶位与边界，
     * 保证同一水位与分界重复归级结论一致，失败帧回空态结论而不留脏阶位。
     */
    fun dispatch(event: WeirStepEvent) {
        when (event) {
            is WeirStepEvent.Inspect -> inspect(event)
            is WeirStepEvent.Reset -> reset()
        }
    }

    private fun inspect(e: WeirStepEvent.Inspect) {
        val reason = validate(e.level, e.bounds)
        if (reason != WeirStepReason.READY) {
            state = emptyResolution(reason, e.level, e.bounds)
            stage = WeirStepStage.Failed
            reasonCode = reason.ordinal
            stats = stats.recordInvalid(e.level)
            return
        }
        val b = e.bounds
        val tier = classify(e.level, b)
        val lower = if (tier == 0) Double.NEGATIVE_INFINITY else b[tier - 1]
        val upper = if (tier == 4) Double.POSITIVE_INFINITY else b[tier]
        state = WeirStepResolution(
            reason = WeirStepReason.READY,
            resolved = true,
            level = e.level,
            tierIndex = tier,
            tierName = TIER_NAMES[tier],
            lowerBound = lower,
            upperBound = upper,
            attribution = ATTRIBUTION,
            bounds = b,
            messageKey = "weirstep.ready",
        )
        stage = WeirStepStage.Ready
        reasonCode = 0
        stats = stats.recordReady(tier, e.level)
    }

    /**
     * 校验顺位：先水位有限性，再边界条数、NaN、重复、升序。
     * 重复单列一码：相邻两界相等会把中间阶掏空，必须与乱序区分处置。
     */
    private fun validate(level: Double, bounds: List<Double>): WeirStepReason {
        if (level.isNaN()) return WeirStepReason.LEVEL_NAN
        if (level.isInfinite()) return WeirStepReason.LEVEL_INFINITE
        if (bounds.size != BOUND_COUNT) return WeirStepReason.BOUNDS_COUNT
        if (bounds.any { it.isNaN() }) return WeirStepReason.BOUNDS_NAN
        if (bounds.any { it.isInfinite() }) return WeirStepReason.BOUNDS_NAN
        for (k in 0 until BOUND_COUNT - 1) {
            if (bounds[k] == bounds[k + 1]) return WeirStepReason.BOUNDS_DUP
            if (bounds[k] > bounds[k + 1]) return WeirStepReason.BOUNDS_NOT_SORTED
        }
        return WeirStepReason.READY
    }

    /** 左闭右开落阶：level < b[k] 落第 k 阶，等值继续向右找较丰一阶。 */
    private fun classify(level: Double, b: List<Double>): Int = when {
        level < b[0] -> 0
        level < b[1] -> 1
        level < b[2] -> 2
        level < b[3] -> 3
        else -> 4
    }

    /** 对外暴露边界校验：壳层预配边界时先过一遍，避免落阶时才发现乱序。 */
    fun checkBounds(bounds: List<Double>): WeirStepReason = validate(0.0, bounds)

    /** 查某一阶在给定分界下的上下界；阶序越界回 [0,0] 哨兵，不抛异常。 */
    fun rangeOf(tier: Int, bounds: List<Double> = DEFAULT_BOUNDS): Pair<Double, Double> {
        if (bounds.size != BOUND_COUNT || tier !in 0..4) return 0.0 to 0.0
        val lower = if (tier == 0) Double.NEGATIVE_INFINITY else bounds[tier - 1]
        val upper = if (tier == 4) Double.POSITIVE_INFINITY else bounds[tier]
        return lower to upper
    }

    /** 阶序取阶名；越界回空串，供壳层兜底文案。 */
    fun tierNameOf(tier: Int): String = TIER_NAMES.getOrElse(tier) { "" }

    /** 当前结论的可读摘要；未落阶回空串。 */
    fun describeCurrent(): String {
        if (!state.resolved) return ""
        return "${state.tierName}（水位 ${state.level}，界于 ${state.lowerBound} ~ ${state.upperBound}）"
    }

    /** 批次出现过的阶位跨度，直接转台账口径。 */
    fun bandSpread(): Int = stats.bandSpread

    /** 阶序平移 delta 档并夹回 0..4；越界输入回原阶序，不产生负阶。 */
    fun shiftTier(tier: Int, delta: Int): Int {
        if (tier !in 0..4) return tier
        return (tier + delta).coerceIn(0, 4)
    }

    /** 某一阶的上下邻阶；首尾阶缺失侧回 -1，供壳层画阶位导航。 */
    fun adjacentTiers(tier: Int): Pair<Int, Int> {
        if (tier !in 0..4) return -1 to -1
        val prev = if (tier == 0) -1 else tier - 1
        val next = if (tier == 4) -1 else tier + 1
        return prev to next
    }

    /** 当前水位是否恰好落在某条分界上；未落阶回否，等值判定只认有限值。 */
    fun isOnBound(): Boolean {
        if (!state.resolved) return false
        return state.bounds.any { it == state.level }
    }

    /** 分界可读文本；空边界回空串。 */
    fun boundsText(): String = state.bounds.joinToString(" / ")

    /** 台账中某一阶的累计次数；越界阶序回 0。 */
    fun tierCount(tier: Int): Int = when (tier) {
        0 -> stats.countDry
        1 -> stats.countLow
        2 -> stats.countNormal
        3 -> stats.countHigh
        4 -> stats.countFlood
        else -> 0
    }

    /** 阶序是否落在五阶合法区间。 */
    fun isValidTier(tier: Int): Boolean = tier in 0..4

    /** 当前落阶序；未落阶回 -1。 */
    fun currentTier(): Int = if (state.resolved) state.tierIndex else -1

    /** 上一阶阶序；已是枯阶回 -1。 */
    fun tierAbove(tier: Int): Int = if (tier in 1..4) tier - 1 else -1

    /** 下一阶阶序；已是汛阶回 -1。 */
    fun tierBelow(tier: Int): Int = if (tier in 0..3) tier + 1 else -1

    /** 本次使用的分界条数；与常量 [BOUND_COUNT] 对齐，供壳层校验配置。 */
    fun boundsCount(): Int = state.bounds.size

    /** 台账阶序序列尾部 n 条；n 非正回空表。 */
    fun recentTiers(n: Int): List<Int> = if (n <= 0) emptyList() else stats.sequence.takeLast(n)

    /** 当前分界是否严格升序；空边界回否，供壳层配置体检。 */
    fun boundsAscending(): Boolean {
        val b = state.bounds
        if (b.size < 2) return false
        return (0 until b.size - 1).all { b[it] < b[it + 1] }
    }

    /** 分界跨度：末界减首界；不足两条回 0.0。 */
    fun boundsSpan(): Double {
        val b = state.bounds
        if (b.size < 2) return 0.0
        return b.last() - b.first()
    }

    /** 首条分界（枯/低界）；空边界回 0.0 哨兵。 */
    fun firstBound(): Double = state.bounds.firstOrNull() ?: 0.0

    /** 末条分界（高/汛界）；空边界回 0.0 哨兵。 */
    fun lastBound(): Double = state.bounds.lastOrNull() ?: 0.0

    /** 台账非法归级占比；无事件回 0.0。 */
    fun invalidRatio(): Double =
        if (stats.eventTotal == 0) 0.0 else stats.invalidCount.toDouble() / stats.eventTotal

    /** 成功落阶占比；无事件回 0.0。 */
    fun readyRatio(): Double =
        if (stats.eventTotal == 0) 0.0 else stats.readyCount.toDouble() / stats.eventTotal

    /** 五阶名只读表，下标即阶序，供壳层画阶位标签。 */
    fun tierNameList(): List<String> = TIER_NAMES

    /** 用内置默认分界归级；供壳层未配边界时兜底，口径与显式分界一致。 */
    fun classifyWithDefaults(level: Double) {
        dispatch(WeirStepEvent.Inspect(level, DEFAULT_BOUNDS, 0L))
    }

    private fun reset() {
        state = emptyResolution()
        stage = WeirStepStage.Empty
        reasonCode = 0
    }

    private fun emptyResolution(
        reason: WeirStepReason = WeirStepReason.READY,
        level: Double = 0.0,
        bounds: List<Double> = DEFAULT_BOUNDS,
    ): WeirStepResolution = WeirStepResolution(
        reason = reason,
        resolved = false,
        level = level,
        tierIndex = -1,
        tierName = "",
        lowerBound = 0.0,
        upperBound = 0.0,
        attribution = ATTRIBUTION,
        bounds = bounds,
        messageKey = if (reason == WeirStepReason.READY) "weirstep.empty" else "weirstep.fail",
    )

    companion object {
        /** 阶名表，下标即阶序；新增阶位必须同步扩表。 */
        val TIER_NAMES = listOf("枯水阶", "低水阶", "常水阶", "高水阶", "汛水阶")

        /** 内置默认分界（米）：1 / 2 / 3 / 4，仅作未配边界时的兜底。 */
        val DEFAULT_BOUNDS = listOf(1.0, 2.0, 3.0, 4.0)

        /** 等值归属口径，写死供回源核对。 */
        const val ATTRIBUTION = "左闭右开；水位等于分界时归入上一阶"

        /** 五阶需要的分界条数。 */
        const val BOUND_COUNT = 4
    }
}
