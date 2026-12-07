package io.legado.app.core.host.jasmineform

/**
 * 迎春纹花形配比统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 小花数/朵径/枝长为零次数；degradedCount = 过挤次数；readyCount = 配比正常次数；
 * flowerZeroCount = 小花数为零次数；diameterZeroCount = 朵径为零次数；lengthZeroCount = 枝长为零次数；crowdedCount = 触发过挤提示次数。
 */
data class JasmineformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val flowerZeroCount: Int = 0,
    val diameterZeroCount: Int = 0,
    val lengthZeroCount: Int = 0,
    val crowdedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "flowerZeroCount" to flowerZeroCount,
        "diameterZeroCount" to diameterZeroCount,
        "lengthZeroCount" to lengthZeroCount,
        "crowdedCount" to crowdedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: JasmineformStats = JasmineformStats()
    }
}
