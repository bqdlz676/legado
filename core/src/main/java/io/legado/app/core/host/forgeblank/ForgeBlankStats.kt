package io.legado.app.core.host.forgeblank

/**
 * 兜底曲线统计只读快照。
 *
 * 口径：finiteCount 为温度有限的点数；min/max/avg 只在有限点上取，无有限点时
 * 落 0.0，不回传 NaN；meanRatePerSec 只取有限配对；maxRisePerSec 为最大正斜率，
 * maxFallPerSec 为最大负斜率绝对值；steepBand 标 NONE / STEEP / GRADUAL / FLAT；
 * complete 为 true 表示六类形态均已收口，字段没有缺省占位。
 */
data class ForgeBlankStats(
    val archetype: String = "",
    val sampleCount: Int = 0,
    val finiteCount: Int = 0,
    val minTemp: Double = 0.0,
    val maxTemp: Double = 0.0,
    val avgTemp: Double = 0.0,
    val meanRatePerSec: Double = 0.0,
    val maxRisePerSec: Double = 0.0,
    val maxFallPerSec: Double = 0.0,
    val plateau: Boolean = false,
    val steepBand: String = "NONE",
    val peakOffsetMs: Long = 0L,
    val trend: String = "FLAT",
    val firstTemp: Double = 0.0,
    val lastTemp: Double = 0.0,
    val risingCount: Int = 0,
    val fallingCount: Int = 0,
    val finiteRatio: Double = 0.0,
    val hasFinite: Boolean = false,
    val peakIsTerminal: Boolean = false,
    val complete: Boolean = true,
    val errorCode: Int = 0
) {

    /** 只读快照：键名稳定，供观测打点回读；全字段非空，不出现 null 占位。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "archetype" to archetype,
        "sampleCount" to sampleCount,
        "finiteCount" to finiteCount,
        "minTemp" to minTemp,
        "maxTemp" to maxTemp,
        "avgTemp" to avgTemp,
        "meanRatePerSec" to meanRatePerSec,
        "maxRisePerSec" to maxRisePerSec,
        "maxFallPerSec" to maxFallPerSec,
        "plateau" to plateau,
        "steepBand" to steepBand,
        "peakOffsetMs" to peakOffsetMs,
        "trend" to trend,
        "firstTemp" to firstTemp,
        "lastTemp" to lastTemp,
        "risingCount" to risingCount,
        "fallingCount" to fallingCount,
        "finiteRatio" to finiteRatio,
        "hasFinite" to hasFinite,
        "peakIsTerminal" to peakIsTerminal,
        "complete" to complete,
        "errorCode" to errorCode
    )

    /** 一行可读摘要：观测打点与日志层只读此串，不回拆 stats 字段。 */
    fun describe(): String =
        "arch=$archetype count=$sampleCount finite=$finiteCount band=$steepBand"

    companion object {

        /** 空统计：全零默认值，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ForgeBlankStats = ForgeBlankStats()

        /** 形态：空曲线。 */
        const val ARCH_EMPTY: String = "EMPTY_CURVE"

        /** 形态：单点。 */
        const val ARCH_SINGLE: String = "SINGLE_POINT"

        /** 形态：恒温。 */
        const val ARCH_CONSTANT: String = "CONSTANT"

        /** 形态：温度全 NaN。 */
        const val ARCH_ALL_NAN: String = "ALL_NAN"

        /** 形态：极陡。 */
        const val ARCH_STEEP: String = "VERY_STEEP"

        /** 形态：极缓。 */
        const val ARCH_GRADUAL: String = "VERY_GRADUAL"

        /** 形态：介于极陡与极缓之间的普通多段曲线。 */
        const val ARCH_MIXED: String = "MIXED"

        /** 速率档：无有效配对。 */
        const val BAND_NONE: String = "NONE"

        /** 速率档：达到极陡阈值。 */
        const val BAND_STEEP: String = "STEEP"

        /** 速率档：低于极缓阈值。 */
        const val BAND_GRADUAL: String = "GRADUAL"

        /** 速率档：持平。 */
        const val BAND_FLAT: String = "FLAT"

        /** 极陡阈值：单段升温速率达到此值（度/秒）判极陡。 */
        const val STEEP_THRESHOLD: Double = 500.0

        /** 极缓阈值：单段升温速率低于此值（度/秒）判极缓。 */
        const val GRADUAL_THRESHOLD: Double = 1.0

        /** 恒温判定容差：相邻温差绝对值不超此值即持平（摄氏度）。 */
        const val PLATEAU_TOLERANCE: Double = 2.0

        /** 错误码：时间戳小于零，时间轴不成立。 */
        const val CODE_INVALID_TIME: Int = 1
    }
}
