package io.legado.app.core.host.ritualpathblank

/**
 * 空态兜底统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；normalCount = 正常态次数；
 * emptyHallCount = 空庙室次数；zeroAlcoveCount = 零龛位次数；negativeCount = 负向入参次数；
 * nanCount = NaN 入参次数；hugeCount = 极巨次数；tinyCount = 极微次数；
 * fallbackCount = 非常态兜底总次数（不含正常态）。
 * 为什么六类分账：空庙是礼制常态待祔，负向是录入错误，极巨极微是度量越界，
 * 处置建议不同，合并成一个“异常”桶会让壳层取不到对症提示。
 */
data class RitualpathblankStats(
    val eventTotal: Int = 0,
    val normalCount: Int = 0,
    val emptyHallCount: Int = 0,
    val zeroAlcoveCount: Int = 0,
    val zeroDimCount: Int = 0,
    val negativeCount: Int = 0,
    val nanCount: Int = 0,
    val hugeCount: Int = 0,
    val tinyCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "normalCount" to normalCount,
        "emptyHallCount" to emptyHallCount,
        "zeroAlcoveCount" to zeroAlcoveCount,
        "zeroDimCount" to zeroDimCount,
        "negativeCount" to negativeCount,
        "nanCount" to nanCount,
        "hugeCount" to hugeCount,
        "tinyCount" to tinyCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RitualpathblankStats = RitualpathblankStats()
    }
}
