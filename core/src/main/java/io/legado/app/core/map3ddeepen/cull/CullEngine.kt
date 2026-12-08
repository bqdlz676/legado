package io.legado.app.core.map3ddeepen.cull

/**
 * 视锥裁剪引擎：按视口矩形与投影近似判定每条目内外，跨边界计入可见（纯 JVM 纯函数）。
 *
 * 为什么用矩形近似而不是完整视锥投影：本层只吃已投影到屏幕的二维坐标，透视 / 近平面
 * 剔除由上游投影层负责；二维矩形判定足够支撑屏幕空间的可见性归集，也便于单测逐点核对。
 */
object CullEngine {

    /**
     * 单条裁决结果。
     *
     * @param item 被裁决条目原样带回，便于回查。
     * @param reason 裁决原因；[visible] 由原因派生，不另存第二份口径。
     * @param visible 是否计入可见；STRADDLES_EDGE 与 INSIDE 为 true，其余为 false。
     */
    data class Verdict(
        val item: CullItem,
        val reason: CullReason,
        val visible: Boolean,
    ) {
        val id: String get() = item.id
    }

    /**
     * 裁决单条目。
     *
     * 口径：投影非有限 → [CullReason.INVALID_PROJECTION]；点在矩形内 / 贴边 → INSIDE；
     * 带框条目四角部分在内 → STRADDLES_EDGE（可见），全在外 → OUTSIDE_VIEWPORT；
     * 无框点在外 → OUTSIDE_VIEWPORT。
     */
    fun classify(item: CullItem, rect: CullRect): Verdict {
        if (!item.x.isFinite() || !item.y.isFinite()) {
            return Verdict(item, CullReason.INVALID_PROJECTION, visible = false)
        }
        if (!item.hasBox() && rect.contains(item.x, item.y)) {
            return Verdict(item, CullReason.INSIDE, visible = true)
        }
        if (!item.hasBox()) {
            return Verdict(item, CullReason.OUTSIDE_VIEWPORT, visible = false)
        }

        val right = item.x + (item.boxWidth ?: 0.0)
        val bottom = item.y + (item.boxHeight ?: 0.0)
        val insideCorners = listOf(
            rect.contains(item.x, item.y),
            rect.contains(right, item.y),
            rect.contains(item.x, bottom),
            rect.contains(right, bottom),
        ).count { it }

        return when {
            insideCorners == 4 -> Verdict(item, CullReason.INSIDE, visible = true)
            insideCorners == 0 -> Verdict(item, CullReason.OUTSIDE_VIEWPORT, visible = false)
            else -> Verdict(item, CullReason.STRADDLES_EDGE, visible = true)
        }
    }

    /**
     * 批量裁决并归集摘要。原条目列表不被修改；空输入出空摘要（计数全 0、留痕为空）。
     *
     * @param nowMs 摘要时间戳（毫秒）；由调用方入参，本件不读系统时钟。
     */
    fun run(items: List<CullItem>, rect: CullRect, nowMs: Long): CullSummary {
        val verdicts = items.map { classify(it, rect) }
        return CullSummary.from(verdicts, nowMs)
    }
}
