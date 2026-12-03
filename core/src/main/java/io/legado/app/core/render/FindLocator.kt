package io.legado.app.core.render

/**
 * 页内命中定位器（纯函数、确定性；零 Android / ui 依赖、零 I/O）。
 *
 * 〔职责〕给定 [FindLayout]（每行起止字符偏移、行高、行后间距）与命中列表，输出
 * [FindLocatorState] 四态之一：空白（布局合法但零命中）、已定位（命中落到行号与页内竖直偏移）、
 * 已环绕（游标越过端点回绕到另一端，带方向与绕前序号）、拒绝（布局空 / 行高非正 / 区间倒置 /
 * 命中越界 / 超上限，带原因码与实测取值）。本件不着色、不归一文本、不折行分页、不读字形度量；
 * 真实 sp→px 密度换算与上屏滚动由接线层度量端口回填。
 *
 * 〔归属口径〕命中起点正落在行边界（等于上行 endOffset）时归后一行；行内竖直偏移按字符比例
 * 折算并夹取到 [0, 行高]；末处再下一处环绕回首处、首处再上一处环绕到末处；单命中时环绕
 * 回到自身并标环绕态。非法输入拒绝并带原因，不补默认值、不静默截断。
 *
 * 〔幂等口径〕纯函数：同一布局、同一命中列表与同一游标重复推进，状态、锚点字段与事件序列逐项
 * 相等；不依赖调用次序、不保留跨请求可变状态、不依赖哈希序（命中按输入序，行序按布局序）。
 */
object FindLocator {

    /**
     * 定位全量出口：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     *
     * @property state 四态互斥定位结果。
     * @property events 事件序列，末条为锚点落定或拒绝记录。
     */
    data class LocateOutcome(
        val state: FindLocatorState,
        val events: List<FindLocatorEvent>,
    )

    /**
     * 定位首处命中的便捷入口；需要判定路径事件时走 [locateWithEvents]。
     *
     * @param layout 页内行布局。
     * @param hits 命中项列表（半开字符区间，按正文升序）。
     * @param viewportHeight 可视区高度（请求方口径）；≤ 0 表示未传，可视区标记按整行在视内口径。
     * @return 四态互斥定位结果。
     */
    fun locate(
        layout: FindLayout,
        hits: List<FindHit>,
        viewportHeight: Float = FindLocatorThresholds.DEFAULT_VIEWPORT_HEIGHT,
    ): FindLocatorState = locateWithEvents(layout, hits, cursor = 0, viewportHeight).state

    /**
     * 定位全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param layout 页内行布局。
     * @param hits 命中项列表。
     * @param cursor 待定位命中序号（0 起始）；越界落拒绝分支。
     * @param viewportHeight 可视区高度；≤ 0 表示未传。
     */
    fun locateWithEvents(
        layout: FindLayout,
        hits: List<FindHit>,
        cursor: Int,
        viewportHeight: Float = FindLocatorThresholds.DEFAULT_VIEWPORT_HEIGHT,
    ): LocateOutcome {
        val events = mutableListOf<FindLocatorEvent>()
        events += FindLocatorEvent.RequestReceived(layout, hits.size, cursor)

        val rejected = validate(layout, hits, events)
        if (rejected != null) {
            events += FindLocatorEvent.RejectionRecorded(rejected)
            return LocateOutcome(rejected, events)
        }
        if (hits.isEmpty()) {
            val blank = FindLocatorState.Blank(
                reason = "布局合法但命中列表为空：行数=${layout.lines.size}，无可定位项",
                totalLines = layout.lines.size,
            )
            return LocateOutcome(blank, events)
        }
        if (cursor < 0 || cursor >= hits.size) {
            val bad = FindLocatorState.Rejected(
                reason = "游标序号 $cursor 越界：命中共 ${hits.size} 条（合法区间 0..${hits.lastIndex}）",
                reasonCode = FindRejectReason.HIT_OUT_OF_RANGE,
            )
            events += FindLocatorEvent.RejectionRecorded(bad)
            return LocateOutcome(bad, events)
        }

        val anchor = resolveAnchor(layout, hits[cursor], viewportHeight)
        events += FindLocatorEvent.AnchorResolved(anchor, cursor)
        val state = FindLocatorState.Located(anchor = anchor, hitIndex = cursor, totalHits = hits.size)
        return LocateOutcome(state, events)
    }

    /**
     * 推进到下一处命中；末处再推进环绕回首处并标 [WrapDirection.FORWARD]。
     *
     * @param layout 页内行布局。
     * @param hits 命中项列表。
     * @param current 当前命中序号（0 起始）。
     * @param viewportHeight 可视区高度；≤ 0 表示未传。
     */
    fun next(
        layout: FindLayout,
        hits: List<FindHit>,
        current: Int,
        viewportHeight: Float = FindLocatorThresholds.DEFAULT_VIEWPORT_HEIGHT,
    ): FindLocatorState = proceed(layout, hits, current, WrapDirection.FORWARD, viewportHeight).state

    /**
     * 回退到上一处命中；首处再回退环绕到末处并标 [WrapDirection.BACKWARD]。
     *
     * @param layout 页内行布局。
     * @param hits 命中项列表。
     * @param current 当前命中序号（0 起始）。
     * @param viewportHeight 可视区高度；≤ 0 表示未传。
     */
    fun prev(
        layout: FindLayout,
        hits: List<FindHit>,
        current: Int,
        viewportHeight: Float = FindLocatorThresholds.DEFAULT_VIEWPORT_HEIGHT,
    ): FindLocatorState = proceed(layout, hits, current, WrapDirection.BACKWARD, viewportHeight).state

    // ---- 内部实现 ----

    /** 游标推进内部统一入口：校验 → 算环绕落点 → 落锚；事件序列按判定顺序追加。 */
    private fun proceed(
        layout: FindLayout,
        hits: List<FindHit>,
        current: Int,
        direction: WrapDirection,
        viewportHeight: Float,
    ): LocateOutcome {
        val events = mutableListOf<FindLocatorEvent>()
        events += FindLocatorEvent.RequestReceived(layout, hits.size, current)

        val rejected = validate(layout, hits, events)
        if (rejected != null) {
            events += FindLocatorEvent.RejectionRecorded(rejected)
            return LocateOutcome(rejected, events)
        }
        if (hits.isEmpty()) {
            val blank = FindLocatorState.Blank(
                reason = "布局合法但命中列表为空：行数=${layout.lines.size}，无可定位项",
                totalLines = layout.lines.size,
            )
            return LocateOutcome(blank, events)
        }
        if (current < 0 || current >= hits.size) {
            val bad = FindLocatorState.Rejected(
                reason = "游标序号 $current 越界：命中共 ${hits.size} 条（合法区间 0..${hits.lastIndex}）",
                reasonCode = FindRejectReason.HIT_OUT_OF_RANGE,
            )
            events += FindLocatorEvent.RejectionRecorded(bad)
            return LocateOutcome(bad, events)
        }

        val last = hits.lastIndex
        var wrapped = false
        val target = when (direction) {
            WrapDirection.FORWARD -> {
                var t = current + 1
                if (t > last) {
                    wrapped = true
                    t = 0
                }
                t
            }
            WrapDirection.BACKWARD -> {
                var t = current - 1
                if (t < 0) {
                    wrapped = true
                    t = last
                }
                t
            }
        }
        if (wrapped) {
            events += FindLocatorEvent.WrapRecorded(direction = direction, fromIndex = current, toIndex = target)
        }

        val anchor = resolveAnchor(layout, hits[target], viewportHeight)
        events += FindLocatorEvent.AnchorResolved(anchor, target)
        val state = if (wrapped) {
            FindLocatorState.Wrapped(
                anchor = anchor,
                hitIndex = target,
                totalHits = hits.size,
                direction = direction,
            )
        } else {
            FindLocatorState.Located(anchor = anchor, hitIndex = target, totalHits = hits.size)
        }
        return LocateOutcome(state, events)
    }

    /**
     * 布局与命中逐项校验；任一非法落拒绝分支并追加事件，全部合法返回 null。
     * 判定顺序：布局空 → 行高非正 → 超上限 → 区间倒置 → 命中越界。
     */
    private fun validate(
        layout: FindLayout,
        hits: List<FindHit>,
        events: MutableList<FindLocatorEvent>,
    ): FindLocatorState.Rejected? {
        // 闸一：布局为空，无行可落。
        if (layout.lines.isEmpty()) {
            val reason = "布局为空：行列表 0 行，无落点可算"
            events += FindLocatorEvent.LayoutChecked(false, reason)
            return FindLocatorState.Rejected(reason, FindRejectReason.LAYOUT_EMPTY)
        }
        // 闸二：行高非正（含 NaN / ±Inf），单行几何无定义。
        val badLine = layout.lines.firstOrNull { !it.height.isFinite() || it.height <= 0f }
        if (badLine != null) {
            val reason = "行高非法：行 [${badLine.startOffset}, ${badLine.endOffset}) 行高=${badLine.height}（须 > 0 有限值）"
            events += FindLocatorEvent.LayoutChecked(false, reason)
            return FindLocatorState.Rejected(reason, FindRejectReason.LINE_HEIGHT_NON_POSITIVE)
        }
        events += FindLocatorEvent.LayoutChecked(true, null)

        // 闸三：命中数超上限，拒绝并回源条数，不在内核截断。
        if (hits.size > FindLocatorThresholds.MAX_HITS) {
            val reason = "命中数超上限：${hits.size} 条 > 上限 ${FindLocatorThresholds.MAX_HITS} 条"
            events += FindLocatorEvent.HitsChecked(false, reason)
            return FindLocatorState.Rejected(reason, FindRejectReason.HIT_LIMIT_EXCEEDED)
        }
        val bodyLength = layout.lines.last().endOffset
        // 闸四 / 闸五：逐条校验区间；首条坏区间即拒绝，带区间与原因回源。
        for (hit in hits) {
            if (hit.end <= hit.start) {
                val reason = "命中区间倒置：[${hit.start}, ${hit.end})（end 须 > start）"
                events += FindLocatorEvent.HitsChecked(false, reason)
                return FindLocatorState.Rejected(reason, FindRejectReason.HIT_INTERVAL_INVERTED)
            }
            if (hit.start < 0 || hit.end > bodyLength) {
                val reason = "命中越界：[${hit.start}, ${hit.end}) 超出正文总长 $bodyLength"
                events += FindLocatorEvent.HitsChecked(false, reason)
                return FindLocatorState.Rejected(reason, FindRejectReason.HIT_OUT_OF_RANGE)
            }
        }
        events += FindLocatorEvent.HitsChecked(true, null)
        return null
    }

    /**
     * 把一条命中落到行号与页内竖直偏移：二分找行（行边界归后一行），行内按字符比例折算并夹取。
     */
    private fun resolveAnchor(
        layout: FindLayout,
        hit: FindHit,
        viewportHeight: Float,
    ): FindAnchor {
        val lines = layout.lines
        val lineIndex = lineIndexAt(lines, hit.start)
        val line = lines[lineIndex]

        val span = line.endOffset - line.startOffset
        val rawRatio = if (span <= 0) 0f else (hit.start - line.startOffset).toFloat() / span
        val ratio = rawRatio.coerceIn(0f, 1f)
        val lineOffset = (ratio * line.height).coerceIn(0f, line.height)

        var lineTop = 0f
        for (i in 0 until lineIndex) {
            lineTop += lines[i].height + lines[i].gap
        }
        val verticalOffset = lineTop + lineOffset

        val inViewport = if (viewportHeight <= FindLocatorThresholds.EPSILON) {
            true
        } else {
            lineTop < viewportHeight + FindLocatorThresholds.EPSILON &&
                lineTop + line.height > -FindLocatorThresholds.EPSILON
        }

        return FindAnchor(
            lineIndex = lineIndex,
            lineTop = lineTop,
            lineOffset = lineOffset,
            verticalOffset = verticalOffset,
            ratioInLine = ratio,
            inViewport = inViewport,
        )
    }

    /** 二分定位 offset 所属行；offset 等于行边界（endOffset）时归后一行。结果与线性遍历一致，确定性落位。 */
    private fun lineIndexAt(lines: List<FindLine>, offset: Int): Int {
        var lo = 0
        var hi = lines.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].endOffset > offset) {
                hi = mid
            } else {
                lo = mid + 1
            }
        }
        return lo
    }
}
