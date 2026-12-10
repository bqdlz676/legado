package io.legado.app.core.host.postblank

/**
 * 空态识别宿主：对六类边界输入给出确定结果，全程不抛异常、不返回 null。
 * 纯函数、无外部状态；同一序列重复识别结果一致。
 */
object PostBlankHost {

    // 极多站阈值：达到即判 MANY，避免上层按普通规模预分配大表造成浪费。
    private const val MANY_THRESHOLD = 5000
    // 极短阈值：有限里程最大值不超过该值即判 TINY，防止浮点残差被当成有效里程。
    private const val TINY_THRESHOLD = 1e-9

    /**
     * 场景判定。先后顺序写死：
     * EMPTY → SINGLE → ZERO_DISTANCE → ALL_NAN → MANY → TINY → NORMAL。
     * 为什么空与单站先判：这两类连边都不存在，后续里程坐标检查没有意义；
     * 零距先于坐标检查：里程全零是路线退化，优先级高于坐标缺失；
     * 极多站先于极短：规模问题先于量级问题，处置手段不同。
     */
    fun resolve(stops: List<BlankStop>): BlankOutcome {
        if (stops.isEmpty()) {
            return build(BlankScenario.EMPTY, stops, "空节点序列，待补路线")
        }
        if (stops.size == 1) {
            return build(BlankScenario.SINGLE, stops, "仅单站，无相邻边可计程")
        }
        if (stops.all { it.miles.isFinite() && it.miles == 0.0 }) {
            return build(BlankScenario.ZERO_DISTANCE, stops, "里程全零，路线未拉开距离")
        }
        if (stops.all { !it.x.isFinite() || !it.y.isFinite() }) {
            return build(BlankScenario.ALL_NAN, stops, "坐标全部非有限值，需重新采点")
        }
        if (stops.size >= MANY_THRESHOLD) {
            return build(BlankScenario.MANY, stops, "站点极多，建议分批渲染与统计")
        }
        val finiteMiles = stops.filter { it.miles.isFinite() }
        val maxFinite = finiteMiles.map { it.miles }.maxOrNull() ?: 0.0
        if (finiteMiles.isNotEmpty() && maxFinite <= TINY_THRESHOLD) {
            return build(BlankScenario.TINY, stops, "里程极短，按站内距离处理")
        }
        return build(BlankScenario.NORMAL, stops, "常规路线")
    }

    /**
     * 汇总计数：只让有限里程进求和，非有限值计入反面计数；
     * 坐标有限性同理。计数口径与场景判定口径分开，避免互相污染。
     */
    private fun build(
        scenario: BlankScenario,
        stops: List<BlankStop>,
        note: String
    ): BlankOutcome {
        val finiteCoordCount = stops.count { it.x.isFinite() && it.y.isFinite() }
        val finiteMiles = stops.filter { it.miles.isFinite() }
        val finiteMilesCount = finiteMiles.size
        val total = if (stops.size <= 1) 0.0 else finiteMiles.sumOf { it.miles }
        val avg = if (finiteMilesCount > 0) total / finiteMilesCount else 0.0
        val maxMiles = finiteMiles.map { it.miles }.maxOrNull() ?: 0.0
        return BlankOutcome(
            scenario = scenario,
            stopCount = stops.size,
            totalMiles = total,
            avgMiles = avg,
            maxMiles = maxMiles,
            finiteCoordCount = finiteCoordCount,
            finiteMilesCount = finiteMilesCount,
            note = note
        )
    }

    /** 暴露阈值供测试核对，不允许上层另造一套规模与量级口径。 */
    fun thresholds(): Pair<Int, Double> = MANY_THRESHOLD to TINY_THRESHOLD

    /**
     * 逐站体检：标出缺坐标、缺里程与重名站。
     * 与场景判定分开：场景回答“整条路线属于哪类边界”，体检回答“哪一站有问题”。
     */
    fun inspect(stops: List<BlankStop>): StopInspection {
        val statuses = ArrayList<StopStatus>(stops.size)
        val missingCoord = mutableListOf<String>()
        val missingMiles = mutableListOf<String>()
        val duplicates = duplicateLabels(stops)

        for (stop in stops) {
            val coordOk = stop.x.isFinite() && stop.y.isFinite()
            val milesOk = stop.miles.isFinite() && stop.miles >= 0.0
            when {
                !coordOk -> {
                    statuses.add(StopStatus.MISSING_COORD)
                    missingCoord.add(stop.label)
                }
                !milesOk -> {
                    statuses.add(StopStatus.MISSING_MILES)
                    missingMiles.add(stop.label)
                }
                stop.label in duplicates -> statuses.add(StopStatus.DUPLICATE_LABEL)
                else -> statuses.add(StopStatus.VALID)
            }
        }
        return StopInspection(
            statuses = statuses,
            missingCoordLabels = missingCoord,
            missingMilesLabels = missingMiles,
            duplicateLabels = duplicates
        )
    }

    /** 重名站排查：同一站名出现多次即列入重复清单，保留首次出现顺序。 */
    private fun duplicateLabels(stops: List<BlankStop>): List<String> {
        val seen = mutableSetOf<String>()
        val dupes = mutableListOf<String>()
        for (stop in stops) {
            if (stop.label.isBlank()) continue
            if (!seen.add(stop.label) && stop.label !in dupes) {
                dupes.add(stop.label)
            }
        }
        return dupes
    }

    /** 场景对应严重度：取枚举 level，供预警排序与配色统一口径。 */
    fun severityOf(scenario: BlankScenario): Severity = when (scenario) {
        BlankScenario.NORMAL -> Severity.NORMAL
        BlankScenario.TINY -> Severity.TINY
        BlankScenario.SINGLE -> Severity.SINGLE
        BlankScenario.ZERO_DISTANCE -> Severity.ZERO_DISTANCE
        BlankScenario.MANY -> Severity.MANY
        BlankScenario.ALL_NAN -> Severity.ALL_NAN
        BlankScenario.EMPTY -> Severity.EMPTY
    }

    /** 有限里程均值之外的中位里程，供空态路线判断量级是否集中。 */
    fun medianMiles(stops: List<BlankStop>): Double {
        val finite = stops.filter { it.miles.isFinite() && it.miles >= 0.0 }
        if (finite.isEmpty()) return 0.0
        val sorted = finite.map { it.miles }.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    }

    /** 有效里程清单：只保留有限且非负的里程，供量级统计与排序直接复用。 */
    fun finiteMiles(stops: List<BlankStop>): List<Double> =
        stops.filter { it.miles.isFinite() && it.miles >= 0.0 }.map { it.miles }

    /** 坐标双有限的站数，口径与 build 内计数一致，供单条结果复核。 */
    fun finiteCoordCount(stops: List<BlankStop>): Int =
        stops.count { it.x.isFinite() && it.y.isFinite() }
}
