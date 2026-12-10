// ImbalanceCalc：不均衡度 = (max-min)/max；max<=0 回 0f，避免空表或零字数导致除零。
package io.legado.app.core.volumeplan.report

import io.legado.app.core.volumeplan.plan.VolumeRange

object ImbalanceCalc {

    // 先扫描极值再判定 max；max<=0（空表或全零卷）直接回 0f，不做除法。
    fun of(ranges: List<VolumeRange>): Float {
        if (ranges.isEmpty()) return 0f
        var max = 0
        var min = Int.MAX_VALUE
        for (r in ranges) {
            if (r.chars > max) max = r.chars
            if (r.chars < min) min = r.chars
        }
        if (max <= 0) return 0f
        return (max - min).toFloat() / max.toFloat()
    }
}
