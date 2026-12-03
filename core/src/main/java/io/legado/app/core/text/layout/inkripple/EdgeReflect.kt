package io.legado.app.core.text.layout.inkripple

/**
 * 边缘反射：环越出包络边界后，按镜像规则把可见副本折回包络内。
 *
 * 口径：
 *  - 未越界只返原环；越界时原环保留（包络内残段仍可见），另按跨边生成镜像副本；
 *  - 左跨：圆心 x 镜像为 -cx；右跨：2W - cx；上跨：-cy；下跨：2H - cy；邻边同跨即角镜像；
 *  - 镜像副本数有上限（默认 4），超限截断并标 [ReflectResult.capped]；
 *  - 包络宽高 ≤0 / 非有限，或波纹非法：视为无可用边界，只返原环，不生成镜像。
 */
object EdgeReflect {

    /** 默认镜像副本上限：四角反射各一份。 */
    const val DEFAULT_MAX_MIRRORS: Int = 4

    /**
     * @param ripple 波纹快照（半径取其设计半径）。
     * @param boundsW 包络宽（坐标单位）。
     * @param boundsH 包络高（坐标单位）。
     * @param maxMirrors 镜像副本数上限；≤0 不留镜像。
     */
    fun reflect(
        ripple: Ripple,
        boundsW: Double,
        boundsH: Double,
        maxMirrors: Int = DEFAULT_MAX_MIRRORS,
    ): ReflectResult {
        val w = boundsW
        val h = boundsH
        val r = ripple.maxRadiusPx
        val envelopeBad = !w.isFinite() || !h.isFinite() || w <= 0.0 || h <= 0.0

        val original = ReflectedRing(ripple.cx, ripple.cy, r)
        if (envelopeBad || ripple.invalid) {
            return ReflectResult(listOf(original), capped = false)
        }

        val crossLeft = ripple.cx - r < 0.0
        val crossRight = ripple.cx + r > w
        val crossTop = ripple.cy - r < 0.0
        val crossBottom = ripple.cy + r > h

        if (!crossLeft && !crossRight && !crossTop && !crossBottom) {
            return ReflectResult(listOf(original), capped = false)
        }

        val xs = buildList {
            add(ripple.cx)
            if (crossLeft) add(-ripple.cx)
            if (crossRight) add(2.0 * w - ripple.cx)
        }
        val ys = buildList {
            add(ripple.cy)
            if (crossTop) add(-ripple.cy)
            if (crossBottom) add(2.0 * h - ripple.cy)
        }
        val candidates = xs.flatMap { mx -> ys.map { my -> ReflectedRing(mx, my, r) } }
        val mirrors = candidates.drop(1)

        val cap = maxMirrors.coerceAtLeast(0)
        val capped = mirrors.size > cap
        val kept = mirrors.take(cap)
        return ReflectResult(listOf(original) + kept, capped = capped)
    }
}

/**
 * 反射后可见的一圈环。
 *
 * @param cx 镜像后圆心 x。
 * @param cy 镜像后圆心 y。
 * @param radiusPx 半径（与原环同径）。
 */
data class ReflectedRing(
    val cx: Double,
    val cy: Double,
    val radiusPx: Double,
)

/**
 * @param rings 可见环列表：首项恒为原环，其余为镜像副本。
 * @param capped 镜像副本超上限被截断时为真。
 */
data class ReflectResult(
    val rings: List<ReflectedRing>,
    val capped: Boolean,
)
