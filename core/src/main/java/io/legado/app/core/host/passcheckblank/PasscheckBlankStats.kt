package io.legado.app.core.host.passcheckblank

// 统计画像件：按六种兜底与正常态累计轮次；data class 不手写 copy/equals/hashCode。
// 适用条件：累计只在单进程实例内进行，跨轮对账以 snapshot() 不可变快照为准。

/** 兜底画像：六种分桶与正常桶并列，供上层看边界输入分布。 */
data class PasscheckBlankStats(
    val rounds: Int,
    val plainCount: Int,
    val emptyBrickCount: Int,
    val zeroCount: Int,
    val negativeHorseCount: Int,
    val allNanCount: Int,
    val overLimitCount: Int,
    val underLimitCount: Int,
) {
    companion object {
        // 空基线：未发生任何兜底时的回执，避免上层拿到 null 或半初始化对象。
        val Empty: PasscheckBlankStats = PasscheckBlankStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    // 兜底轮次：六种合计，不含正常批次；供核对分桶是否漏记。
    fun fallbackRounds(): Int =
        emptyBrickCount + zeroCount + negativeHorseCount + allNanCount + overLimitCount + underLimitCount

    // 分桶合计：兜底加正常应等于 rounds，供快照自洽校验。
    fun bucketTotal(): Int = fallbackRounds() + plainCount

    // 兜底占比：兜底轮次 / 总轮次；总轮次为 0 回 0，避免除零。
    fun fallbackRate(): Double =
        if (rounds > 0) fallbackRounds().toDouble() / rounds.toDouble() else 0.0

    // 摘要串：固定分段计数，供注记落纸；不依赖平台格式化器。
    fun summarize(): String =
        "轮次 $rounds｜兜底 ${fallbackRounds()}｜正常 $plainCount｜" +
            "极巨 $overLimitCount｜极微 $underLimitCount"
}

/** 累加器：私有可变计数，对外只出不可变快照；重复 snapshot 不改变累计值。 */
class PasscheckBlankStatsRecorder {
    private var rounds = 0
    private var plain = 0
    private var emptyBrick = 0
    private var zeroCount = 0
    private var negativeHorse = 0
    private var allNan = 0
    private var overLimit = 0
    private var underLimit = 0

    // 单条回执入账：按种类入对应桶；正常哨兵 PLAIN 单独成桶，不混入兜底。
    fun record(result: BlankResult) {
        rounds += 1
        when (result.kind) {
            BlankKind.PLAIN -> plain += 1
            BlankKind.EMPTY_BRICK -> emptyBrick += 1
            BlankKind.ZERO_COUNT -> zeroCount += 1
            BlankKind.NEGATIVE_HORSE -> negativeHorse += 1
            BlankKind.ALL_NAN -> allNan += 1
            BlankKind.OVER_LIMIT -> overLimit += 1
            BlankKind.UNDER_LIMIT -> underLimit += 1
        }
    }

    // 台账行：六种兜底各自次数与占比；总轮次为 0 时占比全回 0，不抛除零异常。
    fun rows(): List<BlankKindRow> {
        val total = rounds
        return listOf(
            BlankKindRow(BlankKind.EMPTY_BRICK, emptyBrick, shareOf(emptyBrick, total)),
            BlankKindRow(BlankKind.ZERO_COUNT, zeroCount, shareOf(zeroCount, total)),
            BlankKindRow(BlankKind.NEGATIVE_HORSE, negativeHorse, shareOf(negativeHorse, total)),
            BlankKindRow(BlankKind.ALL_NAN, allNan, shareOf(allNan, total)),
            BlankKindRow(BlankKind.OVER_LIMIT, overLimit, shareOf(overLimit, total)),
            BlankKindRow(BlankKind.UNDER_LIMIT, underLimit, shareOf(underLimit, total)),
        )
    }

    // 占比私算：总数为 0 回 0，与宿主件兜底口径一致。
    private fun shareOf(count: Int, total: Int): Double =
        if (total > 0) count.toDouble() / total.toDouble() else 0.0

    // 快照：逐字段拷贝当前计数；后续 record 不回溯改动已发出的快照。
    fun snapshot(): PasscheckBlankStats = PasscheckBlankStats(
        rounds = rounds,
        plainCount = plain,
        emptyBrickCount = emptyBrick,
        zeroCount = zeroCount,
        negativeHorseCount = negativeHorse,
        allNanCount = allNan,
        overLimitCount = overLimit,
        underLimitCount = underLimit,
    )

    // 各桶直取：供上层按种类读计数，不必展开数据类字段表。
    fun emptyBrickRounds(): Int = emptyBrick
    fun zeroRounds(): Int = zeroCount
    fun negativeHorseRounds(): Int = negativeHorse
    fun allNanRounds(): Int = allNan
    fun overLimitRounds(): Int = overLimit
    fun underLimitRounds(): Int = underLimit

    // 兜底轮次：六种合计，不含正常批次；与快照同口径，供占比与汇总复用。
    fun fallbackRounds(): Int =
        emptyBrick + zeroCount + negativeHorse + allNan + overLimit + underLimit

    // 兜底占比：兜底轮次 / 总轮次；总轮次为 0 回 0，避免除零。
    fun fallbackRate(): Double =
        if (rounds > 0) fallbackRounds().toDouble() / rounds.toDouble() else 0.0

    // 汇总对象：分桶数与占比一并带出，供上层落注记而不重复算口径。
    fun toSummary(): FallbackSummary = FallbackSummary(
        total = rounds,
        fallback = fallbackRounds(),
        plain = plain,
        fallbackRate = fallbackRate(),
    )
}
