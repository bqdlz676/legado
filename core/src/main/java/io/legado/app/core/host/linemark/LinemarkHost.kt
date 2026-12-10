package io.legado.app.core.host.linemark

/**
 * 批注线定位状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 批注线纵坐标 = 版心上边距 + 正文偏移 ② 贴页眉 / 页脚半行内记避让（head / foot）
 * ③ 两锚点纵向间距小于半行记碰撞，双方均需避让 ④ 碰撞记 Degraded
 * ⑤ 偏移越界或版面参数非法判 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class LinemarkHost {

    private companion object {
        const val BAND_FRACTION = 0.5f
    }

    var state: MarkState = MarkState(emptyList(), 0f, 0L)
        private set
    var stage: LinemarkStage = LinemarkStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: LinemarkMark = LinemarkMark.PLAIN
        private set
    var stats: LinemarkStats = LinemarkStats.Empty
        private set

    private var placements: List<MarkPlacement> = emptyList()
    private var collision: Boolean = false
    private var pageHeight: Float = 0f

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么版面参数校验、纵标折算与碰撞避让收口在本入口：版心上下边距、半行避让带与相邻间距只随本入口推进，
     * 外部不就地改锚点位置，保证同一组偏移重复定位结论一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: LinemarkEvent): MarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LinemarkEvent.Locate -> onLocate(event.offsets, event.marginTop, event.marginBottom, event.lineHeight, event.pageHeight, event.nowMs)
            is LinemarkEvent.Reset -> onReset()
        }
    }

    private fun onLocate(
        offsets: List<Float>,
        marginTop: Float,
        marginBottom: Float,
        lineHeight: Float,
        pageHeight: Float,
        nowMs: Long,
    ): MarkState {
        if (stage == LinemarkStage.Failed) return reject()
        if (!pageHeight.isFinite() || !marginTop.isFinite() || !marginBottom.isFinite() || !lineHeight.isFinite()) {
            fail("版面参数含非有限浮点值：pageHeight=$pageHeight, marginTop=$marginTop, marginBottom=$marginBottom, lineHeight=$lineHeight")
            return publish(nowMs)
        }
        if (pageHeight <= 0f) {
            fail("页面高非正：pageHeight=$pageHeight")
            return publish(nowMs)
        }
        if (marginTop < 0f || marginBottom < 0f) {
            fail("边距为负：marginTop=$marginTop, marginBottom=$marginBottom")
            return publish(nowMs)
        }
        if (lineHeight <= 0f) {
            fail("行高非正：lineHeight=$lineHeight")
            return publish(nowMs)
        }
        val textHeight = pageHeight - marginTop - marginBottom
        for (offset in offsets) {
            if (!offset.isFinite()) {
                fail("偏移为非有限：offset=$offset")
                return publish(nowMs)
            }
            if (offset < 0f || offset > textHeight) {
                fail("偏移越界：offset=$offset, textHeight=$textHeight")
                return publish(nowMs)
            }
        }
        if (offsets.isEmpty()) {
            placements = emptyList()
            collision = false
            this.pageHeight = pageHeight
            stage = LinemarkStage.Empty
            lastMark = LinemarkMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        val band = BAND_FRACTION * lineHeight
        val textTop = marginTop
        val textBottom = pageHeight - marginBottom
        var rows = offsets.mapIndexed { index, offset ->
            val y = textTop + offset
            var needsAvoid = false
            var rowReason = ""
            if (y < textTop + band) {
                needsAvoid = true
                rowReason = "head"
            } else if (y > textBottom - band) {
                needsAvoid = true
                rowReason = "foot"
            }
            MarkPlacement(index, offset, y, needsAvoid, rowReason)
        }
        var collide = false
        for (i in offsets.indices) {
            for (j in i + 1 until offsets.size) {
                val delta = offsets[i] - offsets[j]
                val distance = if (delta < 0f) -delta else delta
                if (distance < band) {
                    collide = true
                    rows = rows.map { row ->
                        if (row.index == i || row.index == j) {
                            row.copy(needsAvoid = true, reason = "collision")
                        } else {
                            row
                        }
                    }
                }
            }
        }
        placements = rows
        collision = collide
        this.pageHeight = pageHeight
        val avoid = rows.count { it.needsAvoid }
        lastMark = when {
            collide -> LinemarkMark.COLLIDE
            avoid > 0 -> LinemarkMark.AVOID
            else -> LinemarkMark.PLAIN
        }
        stats = stats.copy(
            avoidCount = stats.avoidCount + avoid,
            collisionCount = stats.collisionCount + if (collide) 1 else 0,
            successCount = stats.successCount + 1,
        )
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): MarkState {
        placements = emptyList()
        collision = false
        pageHeight = 0f
        reason = ""
        stage = LinemarkStage.Empty
        lastMark = LinemarkMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == LinemarkStage.Failed) return
        stage = when {
            placements.isEmpty() -> LinemarkStage.Empty
            collision -> LinemarkStage.Degraded
            else -> LinemarkStage.Ready
        }
    }

    private fun reject(): MarkState {
        lastMark = LinemarkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = LinemarkStage.Failed
        lastMark = LinemarkMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): MarkState {
        state = MarkState(placements, pageHeight, nowMs)
        return state
    }
}
