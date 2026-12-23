package io.legado.app.core.host.jasmineblank

/**
 * 迎春纹空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；readyCount = 无空态次数；
 * flowerZeroCount = 小花数为零次数；lengthIllegalCount = 枝长非法次数；branchZeroCount = 枝数为零次数。
 */
data class JasmineblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val flowerZeroCount: Int = 0,
    val lengthIllegalCount: Int = 0,
    val branchZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "flowerZeroCount" to flowerZeroCount,
        "lengthIllegalCount" to lengthIllegalCount,
        "branchZeroCount" to branchZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: JasmineblankStats = JasmineblankStats()
    }
}
