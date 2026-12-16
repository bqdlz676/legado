package io.legado.app.core.text.layout.annotate

/**
 * 页边注位可用区：注位沿页边自上而下排，槽高与槽距由上层按字号注入。
 *
 * @property left 注位列左沿（引出线落点 x）。
 * @property top 注位列首槽上沿。
 * @property right 注位列右沿。
 * @property bottom 注位列末槽下沿；超出即转入页尾合并方案。
 * @property slotHeight 单个注位槽高。
 * @property slotGap 相邻注位槽之间的纵向间隙。
 */
data class MarginArea(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val slotHeight: Float,
    val slotGap: Float,
)

/**
 * 一条边注引出线请求：正文区间矩形 + 注引用标识。
 *
 * @property noteId 边注 / 便签引用；纯引出线可为 null。
 * @property body 正文覆盖区间矩形；引出线起点取其几何中点。
 */
data class LeaderRequest(
    val noteId: String?,
    val body: AnnotateRect,
)

/**
 * 一条引出线落位结果。
 *
 * @property noteId 注引用标识，原样回传。
 * @property anchor 正文区间中点（引出线起点）。
 * @property slot 页边注位落点；合并到同页尾时为 null。
 * @property pushed 注位与已占位重叠、被顺延到下一空槽。
 * @property merged 页边放不下，转入同页尾合并桶。
 * @property mergedBucket 页尾合并桶序号（按合并先后）；未合并为 -1。
 * @property clamped 正文区间或注位被版心边界钳回过。
 */
data class LeaderRoute(
    val noteId: String?,
    val anchor: PointF,
    val slot: PointF?,
    val pushed: Boolean,
    val merged: Boolean,
    val mergedBucket: Int,
    val clamped: Boolean,
)

/**
 * 边注引出线排布器：从正文区间中点拉线到页边注位；注位自上而下排，
 * 重叠顺延标 [LeaderRoute.pushed]，放不下给「合并到同页尾」方案。
 *
 * 〔顺延口径〕候选槽与任一已占位相交时，落到该占位下沿 + 槽距；反复扫描直到无碰撞，
 * 扫描轮次有界，坏输入不会死循环。
 * 〔合并口径〕顺延之后仍超出注位列下沿的注，不硬挤出页边，进页尾合并桶；
 * 桶内注位由页尾层统一排，本层只给合并序号。
 */
object MarginLeader {

    /**
     * 排布本页全部引出线。
     *
     * @param requests 候选请求；入参序即落位序，内部不改写入参。
     * @param area 页边注位可用区。
     * @param page 版心边界；为 null 不做越界钳制。
     * @return 与入参同序的 [LeaderRoute]；空区间请求不产路由。
     */
    fun plan(
        requests: List<LeaderRequest>,
        area: MarginArea,
        page: PageBounds? = null,
    ): List<LeaderRoute> {
        val occupied = mutableListOf<AnnotateRect>()
        val routes = mutableListOf<LeaderRoute>()
        var mergedCount = 0

        for (request in requests) {
            val body = request.body
            if (body.isEmpty) continue

            val anchor = PointF(body.centerX, body.centerY)
            val clamped = page != null && !page.contains(body)

            var slotY = (anchor.y - area.slotHeight / 2f)
                .coerceIn(area.top, area.bottom - area.slotHeight)
            var pushed = false

            // 顺延：与已占位相交就落到其下沿 + 槽距；轮次有界兜底。
            var guard = occupied.size + 1
            while (guard > 0) {
                val candidate = AnnotateRect(area.left, slotY, area.right, slotY + area.slotHeight)
                val clash = occupied.firstOrNull { it.intersects(candidate) } ?: break
                slotY = clash.bottom + area.slotGap
                pushed = true
                guard -= 1
            }

            // 顺延之后仍出注位列下沿：合并到同页尾，不硬挤页边。
            if (slotY + area.slotHeight > area.bottom) {
                routes += LeaderRoute(
                    noteId = request.noteId,
                    anchor = anchor,
                    slot = null,
                    pushed = false,
                    merged = true,
                    mergedBucket = mergedCount,
                    clamped = clamped,
                )
                mergedCount += 1
                continue
            }

            occupied += AnnotateRect(area.left, slotY, area.right, slotY + area.slotHeight)
            routes += LeaderRoute(
                noteId = request.noteId,
                anchor = anchor,
                slot = PointF(area.left, slotY),
                pushed = pushed,
                merged = false,
                mergedBucket = -1,
                clamped = clamped,
            )
        }
        return routes
    }
}
