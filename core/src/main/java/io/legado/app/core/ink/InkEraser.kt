package io.legado.app.core.ink

/**
 * 橡皮擦「命中判定 + 局部切段」纯函数裁决器（core 侧纯 JVM：只做点到点距离比较与连续分段，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [InkEraseState] sealed 分支）。
 *
 * 〔口径〕[eraseAll] 对一批笔迹逐笔裁决，结果顺序与入参列表严格一致（保输入序，不依赖 hash 序）；
 * 同一入参逐次复现同一结果，裁决器不持有可变成员、不读系统时钟。距离判定走平方距离比较，
 * 不开方；命中边界按闭区间处理——点正好落在半径上视为命中（平方距离 ≤ 半径平方）。
 *
 * 〔校验顺序〕探针中心有限性闸 → 半径区间闸 → 逐笔空序列闸 → 逐笔坐标有限性闸 → 命中掩码 →
 * 全命中整笔擦除 / 无命中未命中 / 部分命中切段。非法输入原值随拒绝态回显，不静默夹取、不裸抛、
 * 不留空白态；部分命中一律分段保留，禁静默整笔删除。
 */
object InkEraser {

    /**
     * 批量裁决入口：按橡皮探针判定一批笔迹，逐笔回封闭结论。
     *
     * @param strokes 待擦除笔迹列表；结论顺序与本列表一一对应，保输入序。
     * @param probe 橡皮探针（中心 + 半径）；探针非法时整批落对应拒绝态。
     * @param config 半径上下界配置；默认 [InkEraseConfig.Default]。
     * @return 与 [strokes] 等长、同序的 [InkEraseState] 列表；整笔擦除条目回带本批整笔计数。
     */
    fun eraseAll(
        strokes: List<InkEraseStroke>,
        probe: InkEraseEvent.EraseProbe,
        config: InkEraseConfig = InkEraseConfig.Default,
    ): List<InkEraseState> {
        val centerInvalid = !probe.cx.isFinite() || !probe.cy.isFinite()
        if (centerInvalid) {
            val detail = "探针中心非有限：cx=${probe.cx}, cy=${probe.cy}，距离比较无意义"
            return strokes.map { InkEraseState.Rejected(InkEraseRejectReason.NON_FINITE_COORD, detail) }
        }
        if (!isRadiusValid(probe.radius, config)) {
            val detail = "橡皮半径非法：radius=${probe.radius}，合法区间 (${config.minRadius}, ${config.maxRadius}]"
            return strokes.map { InkEraseState.Rejected(InkEraseRejectReason.RADIUS_INVALID, detail) }
        }
        val perStroke = strokes.map { stroke ->
            classify(stroke, probe.cx, probe.cy, probe.radius)
        }
        val wholeCount = perStroke.count { it is InkEraseState.WholeErased }
        return perStroke.map { state ->
            if (state is InkEraseState.WholeErased) state.copy(hitStrokeCount = wholeCount) else state
        }
    }

    /**
     * 单笔裁决入口：对一条笔迹做命中判定；供单测与单笔接线直接调用。
     *
     * @param stroke 待擦除笔迹；空序列 / 非有限坐标落对应拒绝态。
     * @param cx 探针中心横坐标；须为有限值。
     * @param cy 探针中心纵坐标；须为有限值。
     * @param radius 橡皮半径；须落在配置合法区间内。
     * @return 单笔 [InkEraseState] 四分支之一；整笔擦除计数按单笔口径记 1。
     */
    fun eraseOne(
        stroke: InkEraseStroke,
        cx: Float,
        cy: Float,
        radius: Float,
        config: InkEraseConfig = InkEraseConfig.Default,
    ): InkEraseState {
        if (!cx.isFinite() || !cy.isFinite()) {
            return InkEraseState.Rejected(
                reason = InkEraseRejectReason.NON_FINITE_COORD,
                detail = "探针中心非有限：cx=$cx, cy=$cy，距离比较无意义",
            )
        }
        if (!isRadiusValid(radius, config)) {
            return InkEraseState.Rejected(
                reason = InkEraseRejectReason.RADIUS_INVALID,
                detail = "橡皮半径非法：radius=$radius，合法区间 (${config.minRadius}, ${config.maxRadius}]",
            )
        }
        return classify(stroke, cx, cy, radius)
    }

    // ---- 准入与判定 ----

    /** 半径有限且落在 (minRadius, maxRadius] 闭上界开下界区间内；NaN 与 ±Inf 一律不合法。 */
    private fun isRadiusValid(radius: Float, config: InkEraseConfig): Boolean =
        radius.isFinite() && radius > config.minRadius && radius <= config.maxRadius

    /** 逐笔分类：空序列 → 空笔迹拒绝；含非有限点 → 坐标拒绝；其余按命中掩码三态收敛。 */
    private fun classify(
        stroke: InkEraseStroke,
        cx: Float,
        cy: Float,
        radius: Float,
    ): InkEraseState {
        if (stroke.points.isEmpty()) {
            return InkEraseState.Rejected(
                reason = InkEraseRejectReason.EMPTY_STROKE,
                detail = "笔迹 ${stroke.id} 点序列为空，无可判定落点",
            )
        }
        stroke.points.forEachIndexed { index, point ->
            if (!point.x.isFinite() || !point.y.isFinite()) {
                return InkEraseState.Rejected(
                    reason = InkEraseRejectReason.NON_FINITE_COORD,
                    detail = "笔迹 ${stroke.id} 第 $index 点非有限：x=${point.x}, y=${point.y}",
                )
            }
        }
        val mask = stroke.points.map { withinRadius(it, cx, cy, radius) }
        val hitCount = mask.count { it }
        return when {
            hitCount == 0 -> InkEraseState.Missed
            hitCount == stroke.points.size -> InkEraseState.WholeErased(hitStrokeCount = 1)
            else -> {
                val segments = splitRetainedSegments(stroke.points, mask)
                InkEraseState.PartiallyCut(
                    originalStrokeId = stroke.id,
                    segmentCount = segments.size,
                    segments = segments,
                )
            }
        }
    }

    /**
     * 点是否落进半径：平方距离 ≤ 半径平方（闭区间边界命中）；不开方，避免逐点 `sqrt`。
     */
    private fun withinRadius(point: InkErasePoint, cx: Float, cy: Float, radius: Float): Boolean {
        val dx = point.x - cx
        val dy = point.y - cy
        return dx * dx + dy * dy <= radius * radius
    }

    /**
     * 按命中掩码切出连续保留段：未命中点累加进当前段，遇到命中点即收口当前段；段序与原笔
     * 点序一致，不重排。命中点本身不进任何保留段。
     */
    private fun splitRetainedSegments(
        points: List<InkErasePoint>,
        mask: List<Boolean>,
    ): List<List<InkErasePoint>> {
        val segments = mutableListOf<MutableList<InkErasePoint>>()
        var current: MutableList<InkErasePoint>? = null
        points.forEachIndexed { index, point ->
            if (mask[index]) {
                current = null
            } else {
                if (current == null) {
                    current = mutableListOf()
                    segments.add(current!!)
                }
                current!!.add(point)
            }
        }
        return segments.map { it.toList() }
    }
}
