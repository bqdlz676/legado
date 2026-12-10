package io.legado.app.core.host.ribbonplace

import kotlin.math.abs

/**
 * 拖放落点状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，百分比折算与章节就近吸附
 * 规则收口在本类，接线侧只能发事件不能就地改结果；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① Bind 给的 pageH <= 0 判非法输入，进 Failed。
 * - ② Drop 的 dragY 钳到 [0, pageH]，越界计 clamped。
 * - ③ permille = dragY × 1000 / pageH，钳到 [0, 1000]。
 * - ④ 在吸附半径内取最近章节锚点；未命中锚点时 anchorIndex = -1。
 * - ⑤ SetAnchors 中超出 [0, pageH] 的锚点被过滤，计 invalid。
 * - ⑥ 四态 Ready / Degraded（有 clamped / invalid）/ Empty（未有落点）/ Failed。
 *
 * 收口取舍：拖拽点与锚点都先钳 / 滤到页高闭区间，越界只记 clamped / invalid 标记而不是整条丢弃，保证面板能回看到位意图；千分比钳到 [0, 1000] 整数，是为了避开浮点比例在面板与单测间抖动；吸附取固定半径内最近锚点，半径外退回自由落点，避免跨章节误吸。
 */
class RibbonplaceHost {

    private companion object {
        /** 章节吸附半径（px，判据④）。 */
        const val SNAP_RADIUS = 24

        /** 百分比上限（千分比，判据③）。 */
        const val PERMILLE_MAX = 1000
    }

    /** 当前落点快照（不可变，外部只读）。 */
    var state: PlaceState = PlaceState(
        pageH = 0,
        hasResult = false,
        result = PlaceResult(permille = 0, anchorIndex = -1, snapped = false, rawY = 0, snappedY = 0),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonplaceStage = RibbonplaceStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonplaceMark = RibbonplaceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonplaceStats = RibbonplaceStats.Empty
        private set

    /** 是否已绑定页高。 */
    private var bound: Boolean = false

    /** 当前页高。 */
    private var pageH: Int = 0

    /** 已校验的章节锚点表。 */
    private val anchors: MutableList<Int> = mutableListOf()

    /** 是否已有过落点（快照回读口径）。 */
    private var hasResult: Boolean = false

    /** 显式交互标志：已有过被接受的 Drop / SetAnchors；空态只由该标志判定，不用计数==0 隐式判空。 */
    private var interacted: Boolean = false

    /** 最近一次落点结果。 */
    private var lastResult: PlaceResult = PlaceResult(0, -1, false, 0, 0)

    /** 降级置位：发生过 clamped / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonplaceEvent): PlaceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonplaceEvent.Bind -> onBind(event.pageH, event.nowMs)
            is RibbonplaceEvent.Drop -> onDrop(event.dragY, event.nowMs)
            is RibbonplaceEvent.SetAnchors -> onSetAnchors(event.anchors, event.nowMs)
            RibbonplaceEvent.Reset -> onReset()
        }
    }

    private fun onBind(pageIn: Int, nowMs: Long): PlaceState {
        if (stage == RibbonplaceStage.Failed) {
            return reject()
        }
        if (pageIn <= 0) {
            fail("页高必须为正：$pageIn")
            return state
        }
        pageH = pageIn
        bound = true
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onSetAnchors(raw: List<Int>, nowMs: Long): PlaceState {
        if (stage == RibbonplaceStage.Failed) {
            return reject()
        }
        if (!bound) {
            return reject()
        }
        val filtered = raw.filter { it >= 0 && it <= pageH }
        val invalid = filtered.size != raw.size
        anchors.clear()
        anchors.addAll(filtered)
        // 被接受的锚点事件置交互标志；钳制 / 坏标记造成的 Degraded 不得被空态门控压成 Empty。
        interacted = true
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = if (invalid) RibbonplaceMark.INVALID else RibbonplaceMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onDrop(dragIn: Int, nowMs: Long): PlaceState {
        if (stage == RibbonplaceStage.Failed) {
            return reject()
        }
        if (!bound) {
            return reject()
        }

        val posClamped = dragIn < 0 || dragIn > pageH
        val rawY = dragIn.coerceIn(0, pageH)
        val permille = (rawY.toLong() * PERMILLE_MAX / pageH).toInt().coerceIn(0, PERMILLE_MAX)
        val nearest = nearestAnchor(rawY)
        val snapped = nearest.first >= 0 && nearest.second <= SNAP_RADIUS
        val anchorIndex = if (snapped) nearest.first else -1
        val snappedY = if (snapped) anchors[nearest.first] else rawY
        val result = PlaceResult(
            permille = permille,
            anchorIndex = anchorIndex,
            snapped = snapped,
            rawY = rawY,
            snappedY = snappedY,
        )
        // 判据⑤配套：归一后落点完全相同则幂等，不改状态。
        if (hasResult && result == lastResult) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonplaceMark.IDEMPOTENT
            return publish()
        }

        lastResult = result
        hasResult = true
        interacted = true
        if (posClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (posClamped) RibbonplaceMark.CLAMPED else RibbonplaceMark.PLAIN
        stats = stats.copy(
            droppedCount = stats.droppedCount + 1,
            successCount = stats.successCount + 1,
            lastStamp = nowMs,
        )
        refreshStage()
        return publish()
    }

    /** 最近邻锚点：返回 (序号, 纵向距离)；表空时序号为 -1。 */
    private fun nearestAnchor(y: Int): Pair<Int, Int> {
        var bestIndex = -1
        var bestDiff = Int.MAX_VALUE
        anchors.forEachIndexed { i, anchor ->
            val diff = abs(anchor - y)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIndex = i
            }
        }
        return bestIndex to bestDiff
    }

    private fun onReset(): PlaceState {
        bound = false
        pageH = 0
        anchors.clear()
        hasResult = false
        interacted = false
        lastResult = PlaceResult(0, -1, false, 0, 0)
        degraded = false
        stage = RibbonplaceStage.Empty
        reason = ""
        lastMark = RibbonplaceMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == RibbonplaceStage.Failed) {
            return
        }
        stage = when {
            !interacted -> RibbonplaceStage.Empty
            degraded -> RibbonplaceStage.Degraded
            else -> RibbonplaceStage.Ready
        }
    }

    private fun reject(): PlaceState {
        lastMark = RibbonplaceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonplaceStage.Failed
        lastMark = RibbonplaceMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): PlaceState {
        state = PlaceState(pageH = pageH, hasResult = hasResult, result = lastResult)
        return state
    }
}
