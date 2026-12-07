package io.legado.app.core.host.brickteastep

// 统计画像件：按五阶与状态位累计层级判定轮次；data class 不手写 copy/equals/hashCode。
// 适用条件：累计只在单进程实例内进行，跨轮对账以 snapshot() 不可变快照为准。

/** 层级画像：五阶分桶与非法 / 钳制桶并列，供上层看批次等次结构。 */
data class BrickteaStepStats(
    val rounds: Int,
    val zeroCount: Int,
    val smallCount: Int,
    val normalCount: Int,
    val grandCount: Int,
    val officialCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
) {
    companion object {
        // 空基线：未发生任何判定时的回执，避免上层拿到 null 或半初始化对象。
        val Empty: BrickteaStepStats = BrickteaStepStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    // 落阶轮次：五阶合计（不含非法），供核对分桶是否漏记。
    val tierTotal: Int
        get() = zeroCount + smallCount + normalCount + grandCount + officialCount

    // 有效轮次：落阶与钳制都属可收口批次，不计废单；INVALID 才是错录待核。
    fun validRounds(): Int = tierTotal

    // 较高轮次：大市与官市合计，供上层识别高等级互市占比。
    fun highRounds(): Int = grandCount + officialCount

    // 摘要串：固定分段计数，供注记落纸；不依赖平台格式化器。
    fun summarize(): String =
        "轮次 $rounds｜落阶 $tierTotal｜高等级 ${highRounds()}｜钳制 $clampedCount｜废单 $invalidCount"

    // 各阶直取：供上层按阶位读计数，不必展开数据类字段表。
    fun zeroRounds(): Int = zeroCount
    fun smallRounds(): Int = smallCount
    fun normalRounds(): Int = normalCount
    fun grandRounds(): Int = grandCount
    fun officialRounds(): Int = officialCount

    // 台账行：五阶批数与占比；落阶总数为 0 时占比全回 0，不抛除零异常。
    fun records(): List<TierRecord> {
        val total = tierTotal
        return listOf(
            TierRecord(MarketStep.ZERO, zeroCount, shareOf(zeroCount, total)),
            TierRecord(MarketStep.SMALL, smallCount, shareOf(smallCount, total)),
            TierRecord(MarketStep.NORMAL, normalCount, shareOf(normalCount, total)),
            TierRecord(MarketStep.GRAND, grandCount, shareOf(grandCount, total)),
            TierRecord(MarketStep.OFFICIAL, officialCount, shareOf(officialCount, total)),
        )
    }

    // 占比私算：总数为 0 回 0，与宿主件 tierShare 同口径。
    private fun shareOf(count: Int, total: Int): Double =
        if (total > 0) count.toDouble() / total.toDouble() else 0.0

    // 最高阶位：取批数最多的一阶；并列时按阶位序值低者出，保证结果确定可复现。
    fun topTier(): MarketStep {
        val rows = listOf(zeroCount, smallCount, normalCount, grandCount, officialCount)
        var best = 0
        rows.forEachIndexed { index, count ->
            if (count > rows[best]) {
                best = index
            }
        }
        return MarketStep.values()[best]
    }
}

/** 累加器：私有可变计数，对外只出不可变快照；重复 snapshot 不改变累计值。 */
class BrickteaStepStatsRecorder {
    private var rounds = 0
    private var zero = 0
    private var small = 0
    private var normal = 0
    private var grand = 0
    private var official = 0
    private var invalid = 0
    private var clamped = 0

    // 单条回执入账：先按状态位归非法 / 钳制桶，合法回执再按阶位入五阶桶。
    fun record(verdict: StepVerdict) {
        rounds += 1
        when (verdict.mark) {
            StepMark.INVALID -> invalid += 1
            StepMark.CLAMPED -> clamped += 1
            StepMark.PLAIN -> recordTier(verdict)
            StepMark.EMPTY -> zero += 1
        }
    }

    // 阶位分桶：非法回执阶位虽回零市，已在上方入 invalid 桶，这里只收 PLAIN。
    private fun recordTier(verdict: StepVerdict) {
        when (verdict.step) {
            MarketStep.ZERO -> zero += 1
            MarketStep.SMALL -> small += 1
            MarketStep.NORMAL -> normal += 1
            MarketStep.GRAND -> grand += 1
            MarketStep.OFFICIAL -> official += 1
        }
    }

    // 快照：逐字段拷贝当前计数；后续 record 不回溯改动已发出的快照。
    fun snapshot(): BrickteaStepStats = BrickteaStepStats(
        rounds = rounds,
        zeroCount = zero,
        smallCount = small,
        normalCount = normal,
        grandCount = grand,
        officialCount = official,
        invalidCount = invalid,
        clampedCount = clamped,
    )
}
