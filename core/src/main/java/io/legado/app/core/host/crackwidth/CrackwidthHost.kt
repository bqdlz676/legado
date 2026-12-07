package io.legado.app.core.host.crackwidth

/**
 * 冰裂纹缝宽 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、整数缝宽快照出，
 * 可见缝、过粗与建议宽规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，不引入浮点除法）。
 *
 * 口径要点：
 * - ① 可见缝 = 裂纹宽 > 线宽；缝差 = 可见时裂纹宽 − 线宽，不可见记 0。
 * - ② 过粗 = 裂纹宽 > 6；建议宽：过粗取 6，裂纹窄于线宽取线宽，否则取裂纹宽。
 * - ③ 裂纹宽为 0 落 Empty；任一侧为负进 Failed；空态 / Failed 下动作被拒。
 * - ④ 裂纹窄于线宽记 INVISIBLE；过粗记 THICK；二者均为 Degraded，可同时计数。
 * - ⑤ 连续相同裂纹宽与线宽幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class CrackwidthHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前缝宽快照（不可变，外部只读）。 */
    var state: CrackwidthResult = CrackwidthResult(
        crackWidth = 0,
        lineWeight = 0,
        visibleSeam = false,
        seamGap = 0,
        tooThick = false,
        suggestedWidth = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CrackwidthStage = CrackwidthStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CrackwidthMark = CrackwidthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CrackwidthStats = CrackwidthStats.Empty
        private set

    /** 当前裂纹宽。 */
    private var crackWidth: Int = 0

    /** 当前描绘线宽。 */
    private var lineWeight: Int = 0

    /** 是否已携入规格（判据③ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 上一条原始裂纹宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawWidth: Int = RAW_NONE

    /** 上一条原始线宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawWeight: Int = RAW_NONE

    /** 降级置位：发生过不可见或过粗即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CrackwidthEvent): CrackwidthResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CrackwidthEvent.SetWidth -> onSetWidth(event.crackWidth, event.lineWeight, event.nowMs)
            is CrackwidthEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(rawWidth: Int, rawWeight: Int, nowMs: Long): CrackwidthResult {
        if (stage == CrackwidthStage.Failed) {
            return reject()
        }
        if (rawWidth < 0 || rawWeight < 0) {
            fail("缝宽规格非法：crackWidth=$rawWidth lineWeight=$rawWeight")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawWidth == lastRawWidth && rawWeight == lastRawWeight) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CrackwidthMark.IDEMPOTENT
            return publish()
        }
        lastRawWidth = rawWidth
        lastRawWeight = rawWeight
        widthKnown = true
        crackWidth = rawWidth
        lineWeight = rawWeight

        if (rawWidth == 0) {
            degraded = false
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CrackwidthMark.EMPTY
            refreshStage()
            return publish()
        }

        val thick = rawWidth > 6
        val invisible = rawWidth < rawWeight
        degraded = thick || invisible
        if (thick) {
            stats = stats.copy(thickCount = stats.thickCount + 1)
        }
        if (invisible) {
            stats = stats.copy(invisibleCount = stats.invisibleCount + 1)
        }
        lastMark = when {
            thick -> CrackwidthMark.THICK
            invisible -> CrackwidthMark.INVISIBLE
            else -> {
                stats = stats.copy(successCount = stats.successCount + 1)
                CrackwidthMark.PLAIN
            }
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): CrackwidthResult {
        crackWidth = 0
        lineWeight = 0
        widthKnown = false
        lastRawWidth = RAW_NONE
        lastRawWeight = RAW_NONE
        degraded = false
        stage = CrackwidthStage.Empty
        reason = ""
        lastMark = CrackwidthMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == CrackwidthStage.Failed) {
            return
        }
        stage = when {
            !widthKnown || crackWidth == 0 -> CrackwidthStage.Empty
            degraded -> CrackwidthStage.Degraded
            else -> CrackwidthStage.Ready
        }
    }

    private fun reject(): CrackwidthResult {
        lastMark = CrackwidthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = CrackwidthStage.Failed
        lastMark = CrackwidthMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CrackwidthResult {
        val visible = crackWidth > lineWeight && crackWidth > 0
        val gap = if (visible) crackWidth - lineWeight else 0
        val thick = crackWidth > 6
        val suggested = when {
            thick -> 6
            crackWidth < lineWeight -> lineWeight
            else -> crackWidth
        }
        val result = CrackwidthResult(
            crackWidth = crackWidth,
            lineWeight = lineWeight,
            visibleSeam = visible,
            seamGap = gap,
            tooThick = thick,
            suggestedWidth = suggested,
        )
        state = result
        return result
    }
}
