package io.legado.app.core.map3ddeepen.label

/**
 * 标注避让引擎：同类按重要性占位 → 重叠下移 → 越底回卷顶部 → 避不开降级隐藏记原因。
 *
 * 为什么只在同 kind 内避让：不同类标注（地名 / 河流 / 图例行）语义通道不同，叠放可接受；
 * 跨类互避会无谓挤占版面，把同类标注挤丢。避让状态按 kind 分槽归集，互不干扰。
 */
object LabelAvoider {

    /**
     * 一轮布局结果：已占位 / 已隐藏清单 + 全部占位槽 + 时间戳（纯 JVM 不可变快照）。
     *
     * @param recordedAtMs 布局时间戳（毫秒）；由调用方入参，本件不读系统时钟。
     */
    data class Layout(
        val placed: List<MapLabelOutcome.Placed>,
        val hidden: List<MapLabelOutcome.Hidden>,
        val slots: List<LabelSlot>,
        val recordedAtMs: Long,
    ) {
        init {
            require(recordedAtMs >= 0) { "时间戳不得为负: $recordedAtMs" }
        }

        /** 已占位条数。 */
        val placedCount: Int get() = placed.size

        /** 降级隐藏条数。 */
        val hiddenCount: Int get() = hidden.size

        /** 本轮候选总数；等于 placed + hidden。 */
        val total: Int get() = placed.size + hidden.size
    }

    /** 带原始输入序的候选包装：重要性并列时按输入序稳定保留，不随集合遍历顺序漂移。 */
    private data class Indexed(val index: Int, val candidate: MapLabelCandidate)

    /**
     * 批量排布标注。
     *
     * @param candidates 本轮候选；顺序仅作并列时的稳定依据，不决定优先级。
     * @param viewportW 视口宽（屏幕像素）；必须非负。
     * @param viewportH 视口高（屏幕像素）；必须非负。
     * @param gap 同行下移时上下槽之间的间距；必须非负。
     * @param nowMs 布局时间戳（毫秒）。
     */
    fun arrange(
        candidates: List<MapLabelCandidate>,
        viewportW: Double,
        viewportH: Double,
        gap: Double,
        nowMs: Long,
    ): Layout {
        require(viewportW >= 0.0) { "视口宽度不得为负: $viewportW" }
        require(viewportH >= 0.0) { "视口高度不得为负: $viewportH" }
        require(gap >= 0.0) { "避让间距不得为负: $gap" }

        val byKind = LinkedHashMap<String, MutableList<Indexed>>()
        candidates.forEachIndexed { index, candidate ->
            byKind.getOrPut(candidate.kind) { mutableListOf() }.add(Indexed(index, candidate))
        }

        val occupied = LinkedHashMap<String, MutableList<LabelSlot>>()
        val placed = mutableListOf<MapLabelOutcome.Placed>()
        val hidden = mutableListOf<MapLabelOutcome.Hidden>()

        byKind.values.forEach { group ->
            // 重要性大者先占位；并列按原始输入序，保证同一批输入结果可复现。
            group.sortWith(
                compareByDescending<Indexed> { it.candidate.importance }
                    .thenBy { it.index },
            )
            group.forEach { indexed ->
                val outcome = place(
                    candidate = indexed.candidate,
                    sameKindSlots = occupied[indexed.candidate.kind] ?: emptyList(),
                    viewportW = viewportW,
                    viewportH = viewportH,
                    gap = gap,
                )
                when (outcome) {
                    is MapLabelOutcome.Placed -> {
                        occupied.getOrPut(indexed.candidate.kind) { mutableListOf() }.add(outcome.slot)
                        placed.add(outcome)
                    }
                    is MapLabelOutcome.Hidden -> hidden.add(outcome)
                }
            }
        }

        return Layout(
            placed = placed.toList(),
            hidden = hidden.toList(),
            slots = occupied.values.flatten(),
            recordedAtMs = nowMs,
        )
    }

    /**
     * 单条候选落位：先从锚点向下逐行探测，到底后回卷顶部再探；仍冲突则降级隐藏。
     */
    private fun place(
        candidate: MapLabelCandidate,
        sameKindSlots: List<LabelSlot>,
        viewportW: Double,
        viewportH: Double,
        gap: Double,
    ): MapLabelOutcome {
        if (!candidate.anchorX.isFinite() || !candidate.anchorY.isFinite()) {
            // 投影坐标不可信：按越界兜底隐藏，不把 NaN 带进矩形相交判定。
            return MapLabelOutcome.Hidden(candidate, LabelHideReason.ANCHOR_OUTSIDE_VIEWPORT)
        }
        val outsideX = candidate.anchorX < 0.0 || candidate.anchorX + candidate.width > viewportW
        val outsideY = candidate.anchorY < 0.0 || candidate.anchorY + candidate.height > viewportH
        if (outsideX || outsideY) {
            return MapLabelOutcome.Hidden(candidate, LabelHideReason.ANCHOR_OUTSIDE_VIEWPORT)
        }
        if (candidate.width > viewportW || candidate.height > viewportH) {
            // 单条尺寸已超视口，任何行都容不下，直接走避让失败口径。
            return MapLabelOutcome.Hidden(candidate, LabelHideReason.NO_ROOM_AFTER_WRAP)
        }

        val downward = probe(candidate, sameKindSlots, viewportH, gap, startY = candidate.anchorY)
        if (downward.y != null) {
            return MapLabelOutcome.Placed(candidate, slotAt(candidate, downward.y), downward.attempts)
        }

        // 越底回卷：从顶部重新逐行探测；探测行数累计到一条结果上，便于调参看拥挤度。
        val wrapped = probe(candidate, sameKindSlots, viewportH, gap, startY = 0.0)
        if (wrapped.y != null) {
            val attempts = downward.attempts + wrapped.attempts
            return MapLabelOutcome.Placed(candidate, slotAt(candidate, wrapped.y), attempts)
        }

        return MapLabelOutcome.Hidden(candidate, LabelHideReason.NO_ROOM_AFTER_WRAP)
    }

    /**
     * 单轮探测结果：[y] 为空行所在纵坐标，无空闲行时为 null；[attempts] 为本轮探测行数（含空行轮次）。
     */
    private data class ProbeResult(val y: Double?, val attempts: Int)

    /**
     * 从 [startY] 起逐行下移探测首个空闲行；无空闲行时 [ProbeResult.y] 为 null，探测行数保留在 attempts。
     */
    private fun probe(
        candidate: MapLabelCandidate,
        slots: List<LabelSlot>,
        viewportH: Double,
        gap: Double,
        startY: Double,
    ): ProbeResult {
        var y = startY
        var attempts = 0
        while (y + candidate.height <= viewportH) {
            attempts += 1
            val blocked = slots.any { slot ->
                rectHits(slot, candidate.anchorX, y, candidate.width, candidate.height)
            }
            if (!blocked) return ProbeResult(y, attempts)
            y += candidate.height + gap
        }
        return ProbeResult(null, attempts)
    }

    /** 矩形相交判定：与 [LabelSlot.overlaps] 同口径，半开区间，贴边不算冲突。 */
    private fun rectHits(slot: LabelSlot, x: Double, y: Double, w: Double, h: Double): Boolean {
        val xOverlap = x < slot.right && x + w > slot.x
        val yOverlap = y < slot.bottom && y + h > slot.y
        return xOverlap && yOverlap
    }

    private fun slotAt(candidate: MapLabelCandidate, y: Double): LabelSlot =
        LabelSlot(
            id = candidate.id,
            kind = candidate.kind,
            x = candidate.anchorX,
            y = y,
            width = candidate.width,
            height = candidate.height,
        )
}
