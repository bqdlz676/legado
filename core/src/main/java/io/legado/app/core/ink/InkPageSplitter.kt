package io.legado.app.core.ink

/**
 * 墨迹「页底切分 + 跨页续写」纯函数裁决器（core 侧纯 JVM：只做页界比较与线性插值切段，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [ContinuationState] sealed 分支）。
 *
 * 〔口径〕[splitAll] 对一批笔迹逐笔裁决，结果顺序与入参列表严格一致（保输入序，不依赖 hash 序）；
 * 同一入参逐次复现同一结果，裁决器不持有可变成员、不读系统时钟。越界判定按绝对纵坐标：
 * `y ≥ 页顶偏移 + 页高 + 容差` 视为落在下一页；切点在最后一个页内点与第一个越界点之间按 y
 * 线性插值算出，插值端点同时作为本页段末点与下一页段首点保留，页边界裁剪不改变笔迹走向。
 *
 * 〔校验顺序〕页高区间闸 → 页顶偏移闸 → 逐笔空序列闸 → 逐笔坐标有限性闸 → 越界掩码 →
 * 全在页内未越界 / 起笔即越界拒绝 / 部分越界插值切段（尾段过短并入前段）。非法输入原值随
 * 拒绝态回显，不静默夹取、不裸抛、不留空白态；切分不丢原始点，插值端点为两段共享的额外端点。
 */
object InkPageSplitter {

    /**
     * 批量裁决入口：按页界判定一批笔迹，逐笔回封闭结论。
     *
     * @param strokes 待判定笔迹列表；结论顺序与本列表一一对应，保输入序。
     * @param bounds 页界（页高 + 页顶偏移）；页界非法时整批落对应拒绝态。
     * @param config 越界容差与最小段点数配置；默认 [InkContinuationConfig.Default]。
     * @return 与 [strokes] 等长、同序的 [ContinuationState] 列表。
     */
    fun splitAll(
        strokes: List<InkContinuationStroke>,
        bounds: InkPageBounds,
        config: InkContinuationConfig = InkContinuationConfig.Default,
    ): List<ContinuationState> {
        val boundsState = validateBounds(bounds)
        if (boundsState != null) {
            return strokes.map { boundsState }
        }
        return strokes.map { classify(it, bounds, config) }
    }

    /**
     * 单笔裁决入口：对一条笔迹做页底切分判定；供单测与单笔接线直接调用。
     *
     * @param stroke 待判定笔迹；空序列 / 非有限坐标落对应拒绝态。
     * @param bounds 页界；页高非正 / 页顶负值落对应拒绝态。
     * @param config 越界容差与最小段点数配置；默认 [InkContinuationConfig.Default]。
     * @return 单笔 [ContinuationState] 四分支之一。
     */
    fun split(
        stroke: InkContinuationStroke,
        bounds: InkPageBounds,
        config: InkContinuationConfig = InkContinuationConfig.Default,
    ): ContinuationState {
        validateBounds(bounds)?.let { return it }
        return classify(stroke, bounds, config)
    }

    // ---- 准入与判定 ----

    /** 页界闸：页高须有限且严格为正；页顶偏移须有限且不为负。非法时回拒绝态，合法回 `null`。 */
    private fun validateBounds(bounds: InkPageBounds): ContinuationState.Rejected? {
        if (!bounds.pageHeight.isFinite() || bounds.pageHeight <= 0f) {
            return ContinuationState.Rejected(
                reason = ContinuationRejectReason.PAGE_HEIGHT_INVALID,
                detail = "页高非法：pageHeight=${bounds.pageHeight}，必须有限且严格大于 0",
            )
        }
        if (!bounds.pageTopOffset.isFinite() || bounds.pageTopOffset < 0f) {
            return ContinuationState.Rejected(
                reason = ContinuationRejectReason.PAGE_TOP_INVALID,
                detail = "页顶偏移非法：pageTopOffset=${bounds.pageTopOffset}，必须有限且 ≥ 0",
            )
        }
        return null
    }

    /** 逐笔分类：空序列 → 空笔迹拒绝；含非有限点 → 坐标拒绝；其余按越界掩码三态收敛。 */
    private fun classify(
        stroke: InkContinuationStroke,
        bounds: InkPageBounds,
        config: InkContinuationConfig,
    ): ContinuationState {
        if (stroke.points.isEmpty()) {
            return ContinuationState.Rejected(
                reason = ContinuationRejectReason.EMPTY_STROKE,
                detail = "笔迹 ${stroke.id} 点序列为空，无可判定落点",
            )
        }
        stroke.points.forEachIndexed { index, point ->
            if (!point.x.isFinite() || !point.y.isFinite()) {
                return ContinuationState.Rejected(
                    reason = ContinuationRejectReason.NON_FINITE_COORD,
                    detail = "笔迹 ${stroke.id} 第 $index 点非有限：x=${point.x}, y=${point.y}",
                )
            }
        }

        val boundaryY = bounds.bottomY
        val outsideMask = stroke.points.map { isOutside(it, boundaryY, config.overflowTolerance) }
        val overflowCount = outsideMask.count { it }
        if (overflowCount == 0) {
            return ContinuationState.OnPage(strokeId = stroke.id, points = stroke.points)
        }

        val firstOutside = outsideMask.indexOfFirst { it }
        if (firstOutside == 0) {
            return ContinuationState.OverflowRejected(
                strokeId = stroke.id,
                overflowCount = overflowCount,
                detail = "笔迹 ${stroke.id} 起笔即在页界之外：首点 y=${stroke.points.first().y}，" +
                    "页底 boundaryY=$boundaryY",
            )
        }

        // 尾段过短并入前段：越界原始点数不足最小段点数时不单独成段，整笔保留在本页。
        if (overflowCount < config.minSegmentPoints) {
            return ContinuationState.OnPage(strokeId = stroke.id, points = stroke.points)
        }

        val inside = stroke.points[firstOutside - 1]
        val outside = stroke.points[firstOutside]
        val cut = interpolate(inside, outside, boundaryY)
        val currentPage = stroke.points.subList(0, firstOutside) + cut
        val nextPage = listOf(cut) + stroke.points.subList(firstOutside, stroke.points.size)

        return ContinuationState.Split(
            originalStrokeId = stroke.id,
            currentPagePoints = currentPage,
            nextPagePoints = nextPage,
            continuation = true,
            overflowCount = overflowCount,
        )
    }

    /** 越界判定：绝对 y ≥ 页底 + 容差；闭边界口径，正好落在页底上的点归入下一页。 */
    private fun isOutside(point: InkContinuationPoint, boundaryY: Float, tolerance: Float): Boolean =
        point.y >= boundaryY + tolerance

    /**
     * 切点线性插值：在页内点 [inside] 与越界点 [outside] 之间，按 y 到达 [boundaryY] 的比例
     * t 插值出 x；切点 y 取页底值。两点 y 相等时（容差带内退化）退回页内点位置，避免除零。
     */
    private fun interpolate(
        inside: InkContinuationPoint,
        outside: InkContinuationPoint,
        boundaryY: Float,
    ): InkContinuationPoint {
        val dy = outside.y - inside.y
        val t = if (dy > 0f) (boundaryY - inside.y) / dy else 0f
        val x = inside.x + t * (outside.x - inside.x)
        return InkContinuationPoint(x = x, y = boundaryY)
    }
}
