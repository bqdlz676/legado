package io.legado.app.core.host.deckleedge

/**
 * 由毛边深度与页高推算采样点数、波峰间距与限深标记。
 * 纯 JVM 整数运算；除法前先判零，不引入平台类型。
 */
class EdgeHost {

    fun evaluate(depth: Int, pageHeight: Int, nowMs: Long): EdgeState {
        if (pageHeight <= 0) {
            return EdgeState.Failed("pageHeight<=0")
        }
        if (depth < 0) {
            return EdgeState.Failed("depth<0")
        }
        if (depth == 0) {
            return EdgeState.Empty
        }

        val samplePoints = if (pageHeight >= 40) {
            pageHeight / 40 + 8
        } else {
            4
        }
        val peakSpacing = if (samplePoints > 0) {
            pageHeight / samplePoints
        } else {
            0
        }
        val limitNeeded = depth * 12 > pageHeight
        val profile = EdgeProfile(
            depth = depth,
            pageHeight = pageHeight,
            samplePoints = samplePoints,
            peakSpacing = peakSpacing,
            limitNeeded = limitNeeded,
            atMs = nowMs
        )

        return if (depth > pageHeight) {
            EdgeState.Degraded(profile, "depth>pageHeight")
        } else {
            EdgeState.Ready(profile)
        }
    }

    fun limitThreshold(pageHeight: Int): Int {
        if (pageHeight <= 0) {
            return 0
        }
        return pageHeight / 12
    }
}
