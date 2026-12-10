package io.legado.app.core.host.sachetform

/**
 * 香囊形制统计快照（只读累计，不参与形制判定）。
 *
 * 口径：eventTotal = Host 收到的每一条形制判定；readyCount = 形制成立次数；
 * invalidCount = 任一非法入参次数；nanCount = 含非数值次数；
 * lengthInvalidCount / widthInvalidCount = 单边尺寸越界次数；
 * porosityInvalidCount = 孔隙率越界次数；weightInvalidCount = 香料重越界次数；
 * zeroAreaCount = 有效面积为零次数。
 * 聚合列：readyAreaTotal/readyVolumeTotal/readyHoursTotal 只累加成立结论的派生值，
 * 便于壳层看整批囊的透气与留香总量，不参与单条判定。
 */
data class SachetformStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val invalidCount: Int = 0,
    val nanCount: Int = 0,
    val lengthInvalidCount: Int = 0,
    val widthInvalidCount: Int = 0,
    val porosityInvalidCount: Int = 0,
    val weightInvalidCount: Int = 0,
    val zeroAreaCount: Int = 0,
    val readyAreaTotal: Double = 0.0,
    val readyVolumeTotal: Double = 0.0,
    val readyHoursTotal: Double = 0.0,
) {

    /** 只读计数快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "invalidCount" to invalidCount,
        "nanCount" to nanCount,
        "lengthInvalidCount" to lengthInvalidCount,
        "widthInvalidCount" to widthInvalidCount,
        "porosityInvalidCount" to porosityInvalidCount,
        "weightInvalidCount" to weightInvalidCount,
        "zeroAreaCount" to zeroAreaCount,
    )

    /** 只读聚合快照：派生量为 Double，单列一张映射，避免计数表混入小数。 */
    fun aggregate(): Map<String, Double> = mapOf(
        "readyAreaTotal" to readyAreaTotal,
        "readyVolumeTotal" to readyVolumeTotal,
        "readyHoursTotal" to readyHoursTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SachetformStats = SachetformStats()
    }
}
