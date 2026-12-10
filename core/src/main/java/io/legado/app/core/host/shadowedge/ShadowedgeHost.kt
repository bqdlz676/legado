package io.legado.app.core.host.shadowedge

/**
 * 圆角边影状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 页宽 <0 进 Failed；页宽 =0 落 Empty 空态，不产阴影带。
 * - ② 半径钳到 [0, 页宽/2]，越界计 clamped；除法前先保证页宽为正。
 * - ③ 带宽 = 半径/2 + 4；左角内缘起点 = 带宽，右角 = 页宽 − 带宽。
 * - ④ 带宽 > 半径即该角需裁切；任一角裁切则整体 clipRequired 为真。
 * - ⑤ Shrink 增量 ≤0 被拒；收窄后半径不得低于 0。
 * - ⑥ 四态 Ready / Degraded(钳制或裁切) / Empty(零宽) / Failed(非法输入)。
 *
 * Host 不取系统时钟、不碰平台类型；时间一律由 nowMs 入参携带。
 */
class ShadowedgeHost {

    private companion object {
        /** 带宽相对半径的除数；恒为正，半径 ≥0 时无需再判零。 */
        const val BAND_DIVISOR = 2

        /** 带宽基底宽度。 */
        const val BAND_BASE = 4
    }

    /** 当前边影快照（不可变，外部只读）。 */
    var state: EdgeState = EdgeState(
        pageWidth = 0,
        cornerRadius = 0,
        bands = emptyList(),
        clipRequired = false,
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EdgeStage = EdgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EdgeMark = EdgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShadowedgeStats = ShadowedgeStats.Empty
        private set

    /** 当前页面宽度。 */
    private var pageWidth: Int = 0

    /** 当前圆角半径。 */
    private var radius: Int = 0

    /** 当前四角阴影带。 */
    private var bands: List<CornerBand> = emptyList()

    /** 是否任一角需要裁切。 */
    private var clipRequired: Boolean = false

    /** 降级置位：钳制或裁切出现过即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 最近一次事件时间戳。 */
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EdgeEvent): EdgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EdgeEvent.Measure -> onMeasure(event.pageWidth, event.cornerRadius, event.nowMs)
            is EdgeEvent.Shrink -> onShrink(event.delta, event.nowMs)
            is EdgeEvent.Reset -> onReset(event.nowMs)
        }
    }

    private fun onMeasure(rawWidth: Int, rawRadius: Int, nowMs: Long): EdgeState {
        if (stage == EdgeStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        if (rawWidth < 0) {
            fail("页面宽度为负：$rawWidth")
            return publish()
        }
        lastMs = nowMs
        if (rawWidth == 0) {
            pageWidth = 0
            radius = 0
            bands = emptyList()
            clipRequired = false
            lastMark = EdgeMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            stage = EdgeStage.Empty
            return publish()
        }
        val radiusMax = rawWidth / 2
        var clamped = false
        val clampedRadius = rawRadius.coerceIn(0, radiusMax)
        if (clampedRadius != rawRadius) {
            clamped = true
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        pageWidth = rawWidth
        radius = clampedRadius
        bands = buildBands()
        clipRequired = bands.any { it.clipped }
        if (clipRequired) {
            degraded = true
            stats = stats.copy(clippedCount = stats.clippedCount + 1)
        }
        lastMark = when {
            clamped -> EdgeMark.CLAMPED
            clipRequired -> EdgeMark.CLIPPED
            else -> EdgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onShrink(delta: Int, nowMs: Long): EdgeState {
        if (stage == EdgeStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        if (delta <= 0 || pageWidth == 0) {
            return reject()
        }
        radius = (radius - delta).coerceAtLeast(0)
        lastMs = nowMs
        bands = buildBands()
        clipRequired = bands.any { it.clipped }
        if (clipRequired) {
            degraded = true
            stats = stats.copy(clippedCount = stats.clippedCount + 1)
        }
        lastMark = if (clipRequired) EdgeMark.CLIPPED else EdgeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(nowMs: Long): EdgeState {
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        pageWidth = 0
        radius = 0
        bands = emptyList()
        clipRequired = false
        degraded = false
        stage = EdgeStage.Empty
        reason = ""
        lastMark = EdgeMark.PLAIN
        lastMs = nowMs
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    /** 按当前页宽与半径生成四角阴影带；调用方须保证页宽为正。 */
    private fun buildBands(): List<CornerBand> {
        val band = radius / BAND_DIVISOR + BAND_BASE
        val leftStart = band
        val rightStart = if (band >= pageWidth) 0 else pageWidth - band
        val clipped = band > radius
        return listOf(
            CornerBand(Corner.TopLeft, band, leftStart, clipped),
            CornerBand(Corner.TopRight, band, rightStart, clipped),
            CornerBand(Corner.BottomLeft, band, leftStart, clipped),
            CornerBand(Corner.BottomRight, band, rightStart, clipped),
        )
    }

    private fun refreshStage() {
        if (stage == EdgeStage.Failed) {
            return
        }
        stage = when {
            bands.isEmpty() -> EdgeStage.Empty
            degraded -> EdgeStage.Degraded
            else -> EdgeStage.Ready
        }
    }

    private fun reject(): EdgeState {
        lastMark = EdgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = EdgeStage.Failed
        lastMark = EdgeMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): EdgeState {
        val snapshot = EdgeState(
            pageWidth = pageWidth,
            cornerRadius = radius,
            bands = bands,
            clipRequired = clipRequired,
            lastMs = lastMs,
        )
        state = snapshot
        return snapshot
    }
}
