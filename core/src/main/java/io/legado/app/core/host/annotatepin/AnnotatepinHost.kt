package io.legado.app.core.host.annotatepin

/**
 * 标注定位状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单主题：标注定位）：
 * - 段落按出现顺序拼接计数，偏移落在某段 [acc, acc+len) 内即取该段，行内位置 = 偏移 - 段首；
 * - 下界越界（偏移 < 0）钳到首段行首；上界越界（偏移 >= 总字符数）钳到末段行尾；
 * - 空段落长度计 0，不占用偏移；四态：Ready（段内命中）/ Degraded（越界钳制）/
 *   Empty（零段落正文）/ Failed（正文缺失）；Reset 清空定位结果。
 */
class AnnotatepinHost {

    /**
     * 当前定位快照（不可变，外部只读）。
     * 快照只经事件入口更新，外部只读可防止定位结果被旁路改写。
     */
    var state: PinState = PinState(PinPoint(0, 0), 0, 0)
        private set

    /**
     * 宿主显式状态。
     * 四态显式暴露给接线侧判定，不在 Host 内部隐式流转。
     */
    var stage: PinStage = PinStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /**
     * 最近一次事件的处置标记。
     * 标记随事件留痕，便于观测定位是否被钳制或判为非法。
     */
    var lastMark: PinVerdict = PinVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AnnotatepinStats = AnnotatepinStats.Empty
        private set

    /**
     * 事件入口。
     * 所有迁移只走此入口收口，保证状态变更可追溯、可回放。
     */
    fun dispatch(event: PinEvent): PinState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is PinEvent.Locate -> onLocate(event.paragraphs, event.offset)
            is PinEvent.DataMissing -> onDataMissing(event.reason)
            PinEvent.Reset -> onReset()
        }
        return state
    }

    private fun onLocate(paragraphs: List<String>, offset: Int) {
        if (paragraphs.isEmpty()) {
            stats = stats.copy(locateCount = stats.locateCount + 1)
            stage = PinStage.Empty
            lastMark = PinVerdict.PLAIN
            reason = null
            publish(PinPoint(0, 0), 0, 0)
            return
        }
        val lengths = paragraphs.map { it.length }
        // 段长累加走 Long：paragraphs 为外部事件入参，包内无段长/条数上界闸，Int 累加回绕会让上界钳制闸失真。
        val total = lengths.sumOf { it.toLong() }
        val point: PinPoint
        val clamped: Boolean
        when {
            offset < 0 -> {
                point = PinPoint(paragraphIndex = 0, lineOffset = 0)
                clamped = true
            }
            offset >= total -> {
                val lastIndex = paragraphs.size - 1
                point = PinPoint(paragraphIndex = lastIndex, lineOffset = lengths[lastIndex])
                clamped = true
            }
            else -> {
                point = locateIn(paragraphs, lengths, offset)
                clamped = false
            }
        }
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            paragraphCount = stats.paragraphCount + paragraphs.size,
            locateCount = stats.locateCount + 1,
        )
        stage = if (clamped) PinStage.Degraded else PinStage.Ready
        lastMark = if (clamped) PinVerdict.CLAMPED else PinVerdict.PLAIN
        reason = null
        publish(point, paragraphs.size, total.toInt())
    }

    private fun onReset() {
        stage = PinStage.Empty
        lastMark = PinVerdict.PLAIN
        reason = null
        publish(PinPoint(0, 0), 0, 0)
    }

    private fun onDataMissing(reason: String) {
        stage = PinStage.Failed
        this.reason = reason
        lastMark = PinVerdict.INVALID
        publish(PinPoint(0, 0), 0, 0)
    }

    /** 段内命中：顺序累加段长，找到首个容纳偏移的段落；累加器走 Long，避免回绕后段内定位越界。 */
    private fun locateIn(paragraphs: List<String>, lengths: List<Int>, offset: Int): PinPoint {
        var acc = 0L
        for (index in paragraphs.indices) {
            val len = lengths[index].toLong()
            if (offset < acc + len) {
                return PinPoint(paragraphIndex = index, lineOffset = (offset - acc).toInt())
            }
            acc += len
        }
        return PinPoint(paragraphIndex = paragraphs.size - 1, lineOffset = lengths.last())
    }

    private fun publish(point: PinPoint, paragraphCount: Int, sourceLength: Int) {
        state = PinState(point = point, paragraphCount = paragraphCount, sourceLength = sourceLength)
    }
}
