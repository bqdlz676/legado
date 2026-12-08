package io.legado.app.core.host.deckleedge

/**
 * 由毛边深度与页高推算采样点数、波峰间距与限深标记。
 * 纯 JVM 整数运算；除法前先判零，不引入平台类型。
 */
class EdgeHost {

    /**
     * 测算入口：先拦页高非正与深度为负，深度为零落 Empty，再按页高分档算采样点数与波峰间距。
     * 非法与零值在除法取间距之前先返回，避免零页宽/零点数触发除零；限深标记只做提示，不改变采样口径。
     */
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
