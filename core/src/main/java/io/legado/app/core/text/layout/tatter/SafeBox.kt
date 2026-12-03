package io.legado.app.core.text.layout.tatter

import kotlin.math.max
import kotlin.math.min

/**
 * 可排正文矩形（半开区间口径：含左 / 上沿，不含右 / 下沿）。
 *
 * @param left 左沿 x。
 * @param top 上沿 y。
 * @param right 右沿 x（不含）。
 * @param bottom 下沿 y（不含）。
 */
data class SafeRect(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    val widthPx: Double get() = (right - left).coerceAtLeast(0.0)
    val heightPx: Double get() = (bottom - top).coerceAtLeast(0.0)
}

/** 四边内缩量（坐标单位），法向朝页内为正。 */
private data class Margins(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
)

/**
 * 安全内框回执：内框矩形 + 三档退化留痕。
 *
 * @property box 本档算出的可排矩形。
 * @property collapsed 主档（孔洞 + 缺口同避）宽或高不足最小值时为真。
 * @property relaxed 已退到「仅避缺口、忽略孔洞」次档时为真。
 * @property degenerate 次档仍不足、整页交回时为真。
 */
data class SafeBoxResult(
    val box: SafeRect,
    val collapsed: Boolean,
    val relaxed: Boolean,
    val degenerate: Boolean,
)

/**
 * 正文安全内框：先同避孔洞与撕裂缺口；不足则忽略孔洞只避缺口；再不足返整页。
 *
 * 〔档位口径〕
 *  - 主档：孔外接正方形与撕裂法向侵入一并推出内框；
 *  - 次档 [relaxed]：高密度虫蛀页保住基本版心，孔洞不再逐颗避让；
 *  - 兜底 [degenerate]：整页交回，说明规格与页尺寸不匹配，上层应降 `holeCount` / `tearDepthPx`。
 */
object SafeBox {
    /** 默认可排正文最小宽：低于此值视为整页排不下。 */
    const val DEFAULT_MIN_WIDTH: Double = 120.0

    /** 默认可排正文最小高：低于此值视为整页排不下。 */
    const val DEFAULT_MIN_HEIGHT: Double = 160.0

    /**
     * @param pageW 页宽；≤0 / 非有限直接判 [SafeBoxResult.degenerate] 零框。
     * @param pageH 页高。
     * @param holes 虫蛀孔列表（主档避让，次档忽略）。
     * @param teardrops 撕裂边 / 缺口点列列表。
     * @param minWidthPx 可排最小宽，默认 [DEFAULT_MIN_WIDTH]。
     * @param minHeightPx 可排最小高，默认 [DEFAULT_MIN_HEIGHT]。
     */
    fun safe(
        pageW: Double,
        pageH: Double,
        holes: List<Hole>,
        teardrops: List<TearEdgeResult>,
        minWidthPx: Double = DEFAULT_MIN_WIDTH,
        minHeightPx: Double = DEFAULT_MIN_HEIGHT,
    ): SafeBoxResult {
        val invalid = !pageW.isFinite() || !pageH.isFinite() || pageW <= 0.0 || pageH <= 0.0
        if (invalid) {
            return SafeBoxResult(
                box = SafeRect(0.0, 0.0, 0.0, 0.0),
                collapsed = false,
                relaxed = false,
                degenerate = true,
            )
        }

        val tearMargins = marginsFromTeardrops(teardrops)

        val primary = avoidAll(pageW, pageH, holes, tearMargins)
        if (primary.widthPx >= minWidthPx && primary.heightPx >= minHeightPx) {
            return SafeBoxResult(primary, collapsed = false, relaxed = false, degenerate = false)
        }

        val relaxed = rectWithMargins(pageW, pageH, tearMargins)
        if (relaxed.widthPx >= minWidthPx && relaxed.heightPx >= minHeightPx) {
            return SafeBoxResult(relaxed, collapsed = true, relaxed = true, degenerate = false)
        }

        return SafeBoxResult(
            box = SafeRect(0.0, 0.0, pageW, pageH),
            collapsed = true,
            relaxed = true,
            degenerate = true,
        )
    }

    private fun marginsFromTeardrops(teardrops: List<TearEdgeResult>): Margins {
        var left = 0.0
        var top = 0.0
        var right = 0.0
        var bottom = 0.0
        for (edge in teardrops) {
            for (p in edge.points) {
                when (edge.side) {
                    TearSide.TOP -> top = max(top, p.y)
                    TearSide.BOTTOM -> bottom = max(bottom, -p.y)
                    TearSide.LEFT -> left = max(left, p.x)
                    TearSide.RIGHT -> right = max(right, -p.x)
                }
            }
        }
        return Margins(left = left, top = top, right = right, bottom = bottom)
    }

    private fun avoidAll(
        pageW: Double,
        pageH: Double,
        holes: List<Hole>,
        margins: Margins,
    ): SafeRect {
        var m = margins
        for (hole in holes) {
            val rect = rectWithMargins(pageW, pageH, m)
            val intersects = hole.cx + hole.radiusPx > rect.left &&
                hole.cx - hole.radiusPx < rect.right &&
                hole.cy + hole.radiusPx > rect.top &&
                hole.cy - hole.radiusPx < rect.bottom
            if (!intersects) continue

            val dLeft = hole.cx - hole.radiusPx
            val dRight = pageW - (hole.cx + hole.radiusPx)
            val dTop = hole.cy - hole.radiusPx
            val dBottom = pageH - (hole.cy + hole.radiusPx)
            m = when (minOf(dLeft, dRight, dTop, dBottom)) {
                dLeft -> m.copy(left = max(m.left, hole.cx + hole.radiusPx))
                dRight -> m.copy(right = max(m.right, pageW - (hole.cx - hole.radiusPx)))
                dTop -> m.copy(top = max(m.top, hole.cy + hole.radiusPx))
                else -> m.copy(bottom = max(m.bottom, pageH - (hole.cy - hole.radiusPx)))
            }
        }
        return rectWithMargins(pageW, pageH, m)
    }

    private fun rectWithMargins(pageW: Double, pageH: Double, m: Margins): SafeRect {
        val left = min(m.left, pageW)
        val right = max(left, pageW - m.right)
        val top = min(m.top, pageH)
        val bottom = max(top, pageH - m.bottom)
        return SafeRect(left = left, top = top, right = right, bottom = bottom)
    }
}
