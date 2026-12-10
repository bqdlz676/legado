package io.legado.app.core.host.ribbonknot

/**
 * 丝带结扣几何迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，结扣占位、两侧丝带长与
 * 阴影标记收口在本类，接线侧只能发事件不能就地改快照；适用条件：不依赖系统时钟、不碰平台类型、只用整数几何）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 结扣占位宽等于带宽，占位高为带宽三分之四倍取整。
 * - ② 左侧长 = 总长乘位置比例 / 1000，右侧长 = 总长减左侧长，两端归零时不欠长。
 * - ③ 阴影标记：带宽不低于 12 且结扣不贴边（比例 80–920）才加投影。
 * - ④ 位置比例越界夹紧到 0–1000 并落 Degraded；带宽过窄同样降级可用。
 * - ⑤ 总长为零出 Empty 全零快照；总长或带宽为负进 Failed，Failed 后事件一律拒入。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed；时间由 nowMs 入参注入，不读系统时钟。
 */
class RibbonknotHost {

    /** 低于该带宽视为过窄丝带，降级可用。 */
    private val narrowWidth = 8

    /** 加投影所需的最小带宽。 */
    private val shadowMinWidth = 12

    /** 结扣不贴边的内缩比例下界（千分比）。 */
    private val shadowEdgeMin = 80

    /** 结扣不贴边的内缩比例上界（千分比）。 */
    private val shadowEdgeMax = 920

    /** 当前几何快照（不可变，外部只读）。 */
    var state: KnotSnapshot = KnotSnapshot(0, 0, 0, 0, 0, 0, 0, false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonknotStage = RibbonknotStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonknotMark = RibbonknotMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonknotStats = RibbonknotStats.Empty
        private set

    /** 是否已评估过一次几何。 */
    private var assessed: Boolean = false

    /** 上一次快照是否来自回落分支，供幂等比对使用。 */
    private var lastDegraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonknotEvent): KnotSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonknotEvent.Assess -> onAssess(event.totalLength, event.knotRatio, event.width, event.nowMs)
            RibbonknotEvent.Reset -> onReset()
        }
    }

    private fun onAssess(totalLength: Int, knotRatio: Int, width: Int, nowMs: Long): KnotSnapshot {
        if (stage == RibbonknotStage.Failed) {
            return reject()
        }
        if (totalLength < 0 || width < 0) {
            fail("总长或带宽为负：length=$totalLength width=$width")
            return state
        }

        if (totalLength == 0) {
            val snap = KnotSnapshot(0, knotRatio.coerceIn(0, 1000), width, 0, 0, 0, 0, false)
            publishState(snap, RibbonknotStage.Empty, degraded = false, nowMs)
            lastMark = RibbonknotMark.PLAIN
            return state
        }

        val ratioOutOfRange = knotRatio < 0 || knotRatio > 1000
        val ratio = knotRatio.coerceIn(0, 1000)
        val narrow = width <= narrowWidth
        val degraded = ratioOutOfRange || narrow
        val snap = compute(totalLength, ratio, width)

        if (assessed && snap == state && degraded == lastDegraded) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonknotMark.IDEMPOTENT
            return state
        }

        publishState(snap, if (degraded) RibbonknotStage.Degraded else RibbonknotStage.Ready, degraded, nowMs)
        lastMark = if (degraded) RibbonknotMark.INVALID else RibbonknotMark.PLAIN
        return state
    }

    /** 几何计算：占位盒、两侧长度与阴影标记全部整数运算。 */
    private fun compute(totalLength: Int, ratio: Int, width: Int): KnotSnapshot {
        val placeholderW = width
        val placeholderH = width * 4 / 3
        val leftLength = totalLength * ratio / 1000
        val rightLength = totalLength - leftLength
        val shadowNeeded = width >= shadowMinWidth && ratio >= shadowEdgeMin && ratio <= shadowEdgeMax
        return KnotSnapshot(totalLength, ratio, width, placeholderW, placeholderH, leftLength, rightLength, shadowNeeded)
    }

    private fun onReset(): KnotSnapshot {
        assessed = false
        lastDegraded = false
        state = KnotSnapshot(0, 0, 0, 0, 0, 0, 0, false)
        stage = RibbonknotStage.Empty
        reason = ""
        lastMark = RibbonknotMark.PLAIN
        return state
    }

    private fun publishState(snap: KnotSnapshot, next: RibbonknotStage, degraded: Boolean, nowMs: Long) {
        state = snap
        assessed = true
        lastDegraded = degraded
        stage = next
        stats = stats.copy(
            assessedCount = stats.assessedCount + 1,
            successCount = stats.successCount + 1,
            invalidCount = stats.invalidCount + if (degraded) 1 else 0,
            lastStamp = nowMs,
        )
    }

    private fun reject(): KnotSnapshot {
        lastMark = RibbonknotMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonknotStage.Failed
        lastMark = RibbonknotMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
