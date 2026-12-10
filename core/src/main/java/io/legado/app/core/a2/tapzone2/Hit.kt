package io.legado.app.core.a2.tapzone2

import kotlin.math.abs

/** 命中结果：区内给区码并带边界重叠标记；画布外标 miss 并提示最近区；规格非法单列。 */
sealed interface HitOutcome {

    /**
     * 命中区内。
     *
     * @param zone 区码
     * @param overlap 落在侧栏与上下栏的角部重叠处；归内区中央并留痕
     */
    data class Hit(val zone: TapZone, val overlap: Boolean) : HitOutcome

    /** 画布外缝隙：按最近边提示最近区，交上层决定是否放宽。 */
    data class Miss(val nearest: TapZone) : HitOutcome

    /** 规格非法，落点判定不进行。 */
    object Invalid : HitOutcome
}

/**
 * 命中判定：点在区内返回区码，点在缝隙标 miss 并按最近区提示。
 *
 * 为什么角部重叠归内区：侧栏矩形与上下栏矩形在四角相交，若各判一次，同一点会同时
 * 落两区；归中央（内区）并标 overlap，既消歧义又保留「这里原本压线」的痕迹。
 */
object Hit {

    /** 判定落点；规格非法直接返 Invalid，不做距离推算。 */
    fun test(plan: ZonePlan, x: Double, y: Double): HitOutcome {
        if (plan !is ZonePlan.Defined) return HitOutcome.Invalid
        if (x < 0.0 || x > plan.width || y < 0.0 || y > plan.height) {
            return HitOutcome.Miss(nearest = nearestZone(plan, x, y))
        }
        val inLeft = x < plan.sideWidth
        val inRight = x > plan.width - plan.sideWidth
        val inTop = y < plan.topHeight
        val inBottom = y > plan.height - plan.bottomHeight
        val corner = (inLeft || inRight) && (inTop || inBottom)
        if (corner) return HitOutcome.Hit(TapZone.CENTER, overlap = true)
        return when {
            inLeft -> HitOutcome.Hit(TapZone.LEFT, overlap = false)
            inRight -> HitOutcome.Hit(TapZone.RIGHT, overlap = false)
            inTop -> HitOutcome.Hit(TapZone.TOP, overlap = false)
            inBottom -> HitOutcome.Hit(TapZone.BOTTOM, overlap = false)
            else -> HitOutcome.Hit(TapZone.CENTER, overlap = false)
        }
    }

    /** 画布外按最近边定提示区；四边距离持平取中央，避免偏向某一侧栏。 */
    private fun nearestZone(plan: ZonePlan.Defined, x: Double, y: Double): TapZone {
        val distLeft = abs(x)
        val distRight = abs(x - plan.width)
        val distTop = abs(y)
        val distBottom = abs(y - plan.height)
        val minX = minOf(distLeft, distRight)
        val minY = minOf(distTop, distBottom)
        return when {
            minX < minY && distLeft < distRight -> TapZone.LEFT
            minX < minY -> TapZone.RIGHT
            minY < minX && distTop < distBottom -> TapZone.TOP
            minY < minX -> TapZone.BOTTOM
            else -> TapZone.CENTER
        }
    }
}
