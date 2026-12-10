package io.legado.app.core.host.kilnform

/**
 * 火候曲线统计只读快照。
 *
 * 口径：meanRiseRatePerSec 只取正斜率升温段求平均，冷却段不计入升温速率；
 * steepestRisePerSec 取单段最大正斜率，用来标识最陡冲温段；risingSegmentCount
 * 与 coolingSegmentCount 按相邻配对计数，持平配对两头都不计；plateauCount 为
 * 相邻温差不超容差的连续恒温段个数；peakShiftSec 以峰值时刻相对时间轴中点的
 * 偏移计，右偏为正；ambientHeadroom 为峰值相对环境基准温的余量；errorCode
 * 为 0 表示本趟计算收口正常。
 */
data class KilnFormStats(
    val sampleCount: Int = 0,
    val validCount: Int = 0,
    val firstTemp: Double = 0.0,
    val lastTemp: Double = 0.0,
    val minTemp: Double = 0.0,
    val maxTemp: Double = 0.0,
    val peakTemp: Double = 0.0,
    val averageTemp: Double = 0.0,
    val peakTimeOffsetMs: Long = 0L,
    val timeSpanMs: Long = 0L,
    val meanRiseRatePerSec: Double = 0.0,
    val steepestRisePerSec: Double = 0.0,
    val risingSegmentCount: Int = 0,
    val coolingSegmentCount: Int = 0,
    val plateauCount: Int = 0,
    val peakShiftSec: Double = 0.0,
    val ambientHeadroom: Double = 0.0,
    val trend: String = "FLAT",
    val peakRatio: Double = 0.0,
    val fluctuation: Double = 0.0,
    val longestPlateauMs: Long = 0L,
    val rateBand: String = "IDLE",
    val peakIsTerminal: Boolean = false,
    val errorCode: Int = 0
) {

    /** 只读快照：键名稳定，供后续接线观测打点；全字段非空，不出现 null 占位。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "sampleCount" to sampleCount,
        "validCount" to validCount,
        "firstTemp" to firstTemp,
        "lastTemp" to lastTemp,
        "minTemp" to minTemp,
        "maxTemp" to maxTemp,
        "peakTemp" to peakTemp,
        "averageTemp" to averageTemp,
        "peakTimeOffsetMs" to peakTimeOffsetMs,
        "timeSpanMs" to timeSpanMs,
        "meanRiseRatePerSec" to meanRiseRatePerSec,
        "steepestRisePerSec" to steepestRisePerSec,
        "risingSegmentCount" to risingSegmentCount,
        "coolingSegmentCount" to coolingSegmentCount,
        "plateauCount" to plateauCount,
        "peakShiftSec" to peakShiftSec,
        "ambientHeadroom" to ambientHeadroom,
        "trend" to trend,
        "peakRatio" to peakRatio,
        "fluctuation" to fluctuation,
        "longestPlateauMs" to longestPlateauMs,
        "rateBand" to rateBand,
        "peakIsTerminal" to peakIsTerminal,
        "errorCode" to errorCode
    )

    /** 一行可读摘要：观测打点与日志层只读此串，不回拆 stats 字段。 */
    fun describe(): String =
        "count=$sampleCount trend=$trend peak=$peakTemp rate=$meanRiseRatePerSec plateau=$plateauCount"


    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: KilnFormStats = KilnFormStats()

        /** 错误码：序列为空，温度参照系不成立。 */
        const val CODE_EMPTY: Int = 1

        /** 错误码：仅单点，速率与分段指标无法展开。 */
        const val CODE_SINGLE: Int = 2

        /** 错误码：温度或时间含非有限值（NaN / 正负无穷）。 */
        const val CODE_NONFINITE: Int = 3

        /** 错误码：时间戳未按非降序排列，曲线顺序不成立。 */
        const val CODE_NONMONOTONIC: Int = 4

        /** 错误码：温度越出物理可行区间。 */
        const val CODE_OUTOFRANGE: Int = 5

        /** 恒温判定容差：相邻温差绝对值不超此值即并入同一恒温段（摄氏度）。 */
        const val PLATEAU_TOLERANCE: Double = 2.0

        /** 温度下限：绝对零度，低于此值无物理意义。 */
        const val MIN_TEMP: Double = -273.15

        /** 温度上限：本窑口允许的最高烧成温度（摄氏度）。 */
        const val MAX_TEMP: Double = 1800.0

        /** 速率档：无升温段。 */
        const val BAND_IDLE: String = "IDLE"

        /** 速率档：升温平缓，均值低于此阈值按缓升记。 */
        const val BAND_GENTLE: String = "GENTLE"

        /** 速率档：升温急促，均值达到此阈值按快升记。 */
        const val BAND_FAST: String = "FAST"

        /** 缓升与快升的分界速率（度/秒），分界值本身归入快升。 */
        const val GENTLE_LIMIT: Double = 30.0
    }
}
