package io.legado.app.core.host.wavefreq

/**
 * 道数排布迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、波长、版心宽合法性，非法落 Failed，不抛异常；
 * - 波纹道数 = 版心宽 整除 波长；残留 = 版心宽对波长取余；
 * - 居中偏移 = 残留 整除 2（奇数残留向下取整）；总占宽 = 道数 乘 波长；
 * - 残留非零即需居中偏移；道数不足两道记降级；四态 Ready / Degraded / Empty / Failed。
 */
class WavefreqHost {

    /** 初始占位面孔：未量测。 */
    var state: WavefreqFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WavefreqStage = WavefreqStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WavefreqMark = WavefreqMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WavefreqStats = WavefreqStats.Empty
        private set

    /** 是否完成过至少一次合法量测。 */
    private var measuredOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WavefreqEvent): WavefreqFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WavefreqEvent.Compass -> onCompass(event.pageWidth, event.wavelength, event.nowMs)
            WavefreqEvent.Reset -> onReset()
        }
    }

    /** 一次版心排布，装配对应面孔。 */
    fun compass(pageWidth: Int, wavelength: Int, nowMs: Long): WavefreqFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "compass time is negative")
        }
        if (wavelength <= 0) {
            return markInvalid("non-positive-wavelength", "wavelength must be positive")
        }
        if (pageWidth <= 0) {
            return markInvalid("non-positive-pagewidth", "page width must be positive")
        }
        measuredOnce = true

        val trackCount = pageWidth / wavelength
        val remainder = pageWidth - trackCount * wavelength
        val centeredOffset = remainder / 2
        val totalWidth = trackCount * wavelength
        val needsCentering = remainder != 0
        val coarse = trackCount < 2

        val face = WavefreqFace(
            pageWidth = pageWidth,
            wavelength = wavelength,
            trackCount = trackCount,
            remainder = remainder,
            centeredOffset = centeredOffset,
            totalWidth = totalWidth,
            needsCentering = needsCentering,
            copyKey = "wavefreq.tracks",
            prompt = "版心 $pageWidth，波长 $wavelength，道数 $trackCount",
        )
        state = face

        when {
            coarse -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WavefreqMark.DEGRADED
                lastHint = "coarse"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WavefreqMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onCompass(pageWidth: Int, wavelength: Int, nowMs: Long): WavefreqFace =
        compass(pageWidth, wavelength, nowMs)

    private fun markInvalid(hint: String, cause: String): WavefreqFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WavefreqMark.INVALID
        lastHint = hint
        stage = WavefreqStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WavefreqFace {
        state = emptyFace()
        measuredOnce = false
        stage = WavefreqStage.Empty
        reason = ""
        lastMark = WavefreqMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WavefreqStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WavefreqStage.Degraded
            !measuredOnce -> WavefreqStage.Empty
            else -> WavefreqStage.Ready
        }
    }

    private fun emptyFace(): WavefreqFace = WavefreqFace(
        pageWidth = 0,
        wavelength = 0,
        trackCount = 0,
        remainder = 0,
        centeredOffset = 0,
        totalWidth = 0,
        needsCentering = false,
        copyKey = "",
        prompt = "",
    )
}
