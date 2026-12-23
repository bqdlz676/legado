package io.legado.app.core.host.decklewash

/**
 * 由水洗次数与单次色差推算累计色差、停洗标记与建议次数。
 * 纯 JVM 整数运算；累计色差钳制 0–1000，除法前先判零。
 */
class WashHost {

    private val stopThreshold: Int = 840
    private val warnThreshold: Int = 700
    private val cap: Int = 1000

    fun evaluate(washCount: Int, colorDiff: Int, nowMs: Long): WashState {
        if (washCount < 0) {
            return WashState.Failed("washCount<0")
        }
        if (colorDiff < 0) {
            return WashState.Failed("colorDiff<0")
        }
        if (washCount == 0 && colorDiff == 0) {
            return WashState.Empty
        }

        val raw = washCount.toLong() * colorDiff.toLong()
        val cumulativeDiff = if (raw > cap.toLong()) cap else raw.toInt()
        val needStop = cumulativeDiff > stopThreshold
        val suggestedCount = when {
            needStop -> 0
            colorDiff == 0 -> 0
            else -> (stopThreshold - cumulativeDiff) / colorDiff
        }
        val profile = WashProfile(
            washCount = washCount,
            colorDiff = colorDiff,
            cumulativeDiff = cumulativeDiff,
            needStop = needStop,
            suggestedCount = suggestedCount,
            atMs = nowMs
        )

        return when {
            cumulativeDiff > warnThreshold && !needStop ->
                WashState.Degraded(profile, "approachingStop")
            else -> WashState.Ready(profile)
        }
    }

    fun stopThreshold(): Int = stopThreshold

    fun warnThreshold(): Int = warnThreshold
}
