package io.legado.app.core.text.layout.tapzone

/**
 * 触点分区一趟使用的计数回放：区数、四类意图命中数、各兜底状态次数、平均区宽、缝隙命中数。
 *
 * 〔口径〕只计数不裁决；快照与喂入序列逐项对账，验收层可独立复算核对。
 * 计数器由调用方喂值：纯算法件自身不持有统计句柄，保持内核可纯 JVM 复用。
 */
class TapZoneStats {

    private var zoneCount: Int = 0

    private var prevHits: Int = 0
    private var nextHits: Int = 0
    private var menuHits: Int = 0
    private var noneHits: Int = 0

    private var invalidCount: Int = 0
    private var assumedCount: Int = 0
    private var tooNarrowCount: Int = 0
    private var snappedCount: Int = 0
    private var clampedCount: Int = 0
    private var overlapCount: Int = 0
    private var draggedCount: Int = 0
    private var tappedCount: Int = 0

    private var gapHitCount: Int = 0

    private var widthSum: Float = 0f
    private var widthSamples: Int = 0

    /** 回放一次切分：记区数、比例兜底、窄带丢弃数，并采样保留区宽度。 */
    fun recordLayout(layout: Layout.LayoutResult) {
        zoneCount += layout.zones.size
        if (layout.assumed) assumedCount += 1
        tooNarrowCount += layout.tooNarrow.size
        for (zone in layout.zones) {
            sampleWidth(zone)
        }
    }

    /** 回放单个触点区：记 invalid / assumed 与宽度样本。 */
    fun recordZone(zone: Zone) {
        zoneCount += 1
        if (zone.invalid) invalidCount += 1
        if (zone.assumed) assumedCount += 1
        sampleWidth(zone)
    }

    /** 回放一次落点判定：按意图与命中状态分别计数；缝隙归入同时记缝隙命中。 */
    fun recordHit(result: Hit.Result) {
        when (result.intent) {
            TapIntent.PREV -> prevHits += 1
            TapIntent.NEXT -> nextHits += 1
            TapIntent.MENU -> menuHits += 1
            TapIntent.NONE -> noneHits += 1
        }
        when (result.status) {
            Hit.HitStatus.SNAPPED -> {
                snappedCount += 1
                gapHitCount += 1
            }
            Hit.HitStatus.CLAMPED -> clampedCount += 1
            Hit.HitStatus.OVERLAP -> overlapCount += 1
            else -> Unit
        }
    }

    /** 回放一次手势判定：拖动与点击分别计数。 */
    fun recordGesture(result: Gesture.Result) {
        if (result.dragged) draggedCount += 1 else tappedCount += 1
    }

    private fun sampleWidth(zone: Zone) {
        if (zone.width > 0f) {
            widthSum += zone.width
            widthSamples += 1
        }
    }

    /** 取当前计数快照；返回值与内部计数脱钩，后续累加不回改快照。 */
    fun snapshot(): Snapshot = Snapshot(
        zoneCount = zoneCount,
        prevHits = prevHits,
        nextHits = nextHits,
        menuHits = menuHits,
        noneHits = noneHits,
        invalidCount = invalidCount,
        assumedCount = assumedCount,
        tooNarrowCount = tooNarrowCount,
        snappedCount = snappedCount,
        clampedCount = clampedCount,
        overlapCount = overlapCount,
        draggedCount = draggedCount,
        tappedCount = tappedCount,
        gapHitCount = gapHitCount,
        averageWidth = if (widthSamples == 0) 0f else widthSum / widthSamples,
    )

    /** 计数快照：各口径与喂入序列一一对应。 */
    data class Snapshot(
        val zoneCount: Int,
        val prevHits: Int,
        val nextHits: Int,
        val menuHits: Int,
        val noneHits: Int,
        val invalidCount: Int,
        val assumedCount: Int,
        val tooNarrowCount: Int,
        val snappedCount: Int,
        val clampedCount: Int,
        val overlapCount: Int,
        val draggedCount: Int,
        val tappedCount: Int,
        val gapHitCount: Int,
        val averageWidth: Float,
    )
}
