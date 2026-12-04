package io.legado.app.core.compute.root2

/**
 * 求根画像只读快照。
 *
 * @param rootAttemptCount 求根尝试总次数（含无括号与 stall）
 * @param noBracketCount 同号无括号次数
 * @param stallCount 导数过小退化次数
 * @param totalIterations 累计迭代步数
 * @param avgIterations 平均迭代数；无尝试时为 0，不除零
 */
data class RootStats(
    val rootAttemptCount: Long,
    val noBracketCount: Long,
    val stallCount: Long,
    val totalIterations: Long,
    val avgIterations: Double,
) {
    companion object {
        /** 空基线：五项归零。 */
        val Empty: RootStats = RootStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 求根计数累加器：三路事件分别上报，快照冻结一帧。
 *
 * 为什么分三个 record 入口：有根、无括号、stall 来自不同判定分支，
 * 到达时机不同；合在一个入口会强迫上层先凑齐结果再上报。
 */
class RootStatsRecorder {

    private var attemptCount = 0L
    private var noBracket = 0L
    private var stall = 0L
    private var iterationSum = 0L

    /** 上报一次有根结果：计尝试与迭代步数。 */
    fun recordRoot(iterations: Int) {
        attemptCount++
        iterationSum += iterations.toLong()
    }

    /** 上报一次同号无括号尝试。 */
    fun recordNoBracket() {
        attemptCount++
        noBracket++
    }

    /** 上报一次 stall 退化尝试：计尝试、退化与兜底步数。 */
    fun recordStall(iterations: Int) {
        attemptCount++
        stall++
        iterationSum += iterations.toLong()
    }

    /** 取只读快照；平均迭代数按尝试次数摊，零尝试返 0。 */
    fun snapshot(): RootStats {
        val avg = if (attemptCount == 0L) 0.0 else iterationSum.toDouble() / attemptCount
        return RootStats(attemptCount, noBracket, stall, iterationSum, avg)
    }
}
