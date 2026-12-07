package io.legado.app.core.host.keybitblank

/**
 * 空态归注统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 齐备次数；
 * emptyBodyCount = 空锁体次数；zeroSpringCount = 零簧片次数；
 * negativeToothCount = 负齿数次数；nanCount = 尺寸 NaN 次数；
 * oversizeCount = 极巨超上限次数；undersizeCount = 极微低于下限次数；
 * invalidCount = 其余非法入参次数。
 */
data class KeybitblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyBodyCount: Int = 0,
    val zeroSpringCount: Int = 0,
    val negativeToothCount: Int = 0,
    val nanCount: Int = 0,
    val oversizeCount: Int = 0,
    val undersizeCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyBodyCount" to emptyBodyCount,
        "zeroSpringCount" to zeroSpringCount,
        "negativeToothCount" to negativeToothCount,
        "nanCount" to nanCount,
        "oversizeCount" to oversizeCount,
        "undersizeCount" to undersizeCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: KeybitblankStats = KeybitblankStats()
    }
}
