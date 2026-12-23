package io.legado.app.core.host.wmarktile

import io.legado.app.core.host.wmarktile.TileLayoutState
import io.legado.app.core.host.wmarktile.TileSpec
import io.legado.app.core.host.wmarktile.WmarktileEvent
import io.legado.app.core.host.wmarktile.WmarktileMark
import io.legado.app.core.host.wmarktile.WmarktileStage
import io.legado.app.core.host.wmarktile.WmarktileStats

/**
 * 平铺状态机迁移器（纯 JVM 纯数据，可单测；不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 画布宽高为负进 Failed，不产出非法布局。
 * - ② 水印宽高 ≤ 0 进 Failed；间距为负钳到 0 并计钳制。
 * - ③ 节拍 pitchX = tileW + gapX、pitchY = tileH + gapY；节拍为零或画布装不下一枚时行列数记 0。
 * - ④ 行列数按「完整容纳」口径：cols = (canvasW - tileW) / pitchX + 1，除法前先判节拍非零。
 * - ⑤ total = cols × rows；裁边 = 末枚完整水印之外仍有横向或纵向余量。
 * - ⑥ 四态 Ready / Degraded（钳制或零枚）/ Empty（未设全）/ Failed（reason 空串表正常，无 null 兜底）。
 */
class WmarktileHost {

    private companion object {

        /** 未设值哨兵：用 -1 占位，避免可空字段兜底。 */
        const val UNKNOWN = -1
    }

    /** 当前布局快照（不可变，外部只读）。 */
    var state: TileLayoutState = TileLayoutState(
        spec = TileSpec(0, 0, 0, 0, 0, 0),
        cols = 0,
        rows = 0,
        total = 0,
        clipped = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WmarktileStage = WmarktileStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WmarktileMark = WmarktileMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WmarktileStats = WmarktileStats.Empty
        private set

    private var canvasW: Int = 0; private var canvasH: Int = 0
    private var tileW: Int = 0; private var tileH: Int = 0
    private var gapX: Int = 0; private var gapY: Int = 0
    private var canvasKnown: Boolean = false; private var tileKnown: Boolean = false
    private var degraded: Boolean = false
    private var lastCanvasW: Int = UNKNOWN; private var lastCanvasH: Int = UNKNOWN
    private var lastTileW: Int = UNKNOWN; private var lastTileH: Int = UNKNOWN
    private var lastGapX: Int = UNKNOWN; private var lastGapY: Int = UNKNOWN
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WmarktileEvent): TileLayoutState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WmarktileEvent.SetCanvas -> onSetCanvas(event.canvasW, event.canvasH, event.nowMs)
            is WmarktileEvent.SetTileSize -> onSetTileSize(event.tileW, event.tileH, event.nowMs)
            is WmarktileEvent.SetGap -> onSetGap(event.gapX, event.gapY, event.nowMs)
            is WmarktileEvent.Reset -> onReset()
        }
    }

    private fun onSetCanvas(w: Int, h: Int, nowMs: Long): TileLayoutState {
        if (stage is WmarktileStage.Failed) {
            return reject()
        }
        if (w < 0 || h < 0) {
            fail("画布宽高为负：w=$w h=$h")
            return state
        }
        if (lastCanvasW == w && lastCanvasH == h) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = WmarktileMark.IDEMPOTENT
            return publish()
        }
        canvasKnown = true
        canvasW = w
        canvasH = h
        lastCanvasW = w
        lastCanvasH = h
        lastMs = nowMs
        stats = stats.copy(successCount = stats.successCount + 1)
        recompute()
        return publish()
    }

    private fun onSetTileSize(w: Int, h: Int, nowMs: Long): TileLayoutState {
        if (stage is WmarktileStage.Failed) {
            return reject()
        }
        if (w <= 0 || h <= 0) {
            fail("水印尺寸非法：w=$w h=$h")
            return state
        }
        if (lastTileW == w && lastTileH == h) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = WmarktileMark.IDEMPOTENT
            return publish()
        }
        tileKnown = true
        tileW = w
        tileH = h
        lastTileW = w
        lastTileH = h
        lastMs = nowMs
        stats = stats.copy(successCount = stats.successCount + 1)
        recompute()
        return publish()
    }

    private fun onSetGap(x: Int, y: Int, nowMs: Long): TileLayoutState {
        if (stage is WmarktileStage.Failed) {
            return reject()
        }
        if (lastGapX == x && lastGapY == y) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = WmarktileMark.IDEMPOTENT
            return publish()
        }
        val clamped = x < 0 || y < 0
        gapX = if (x < 0) 0 else x
        gapY = if (y < 0) 0 else y
        lastGapX = x
        lastGapY = y
        lastMs = nowMs
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = WmarktileMark.CLAMPED
        } else {
            lastMark = WmarktileMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        recompute()
        return publish()
    }

    /** 按整数节拍重算行列与裁边；除法前先判节拍非零。 */
    private fun recompute() {
        if (!canvasKnown || !tileKnown) {
            stage = WmarktileStage.Empty
            return
        }
        val pitchX = tileW + gapX
        val pitchY = tileH + gapY
        val cols = if (pitchX > 0 && canvasW >= tileW) (canvasW - tileW) / pitchX + 1 else 0
        val rows = if (pitchY > 0 && canvasH >= tileH) (canvasH - tileH) / pitchY + 1 else 0
        val total = cols * rows
        val leftoverX = if (cols > 0) canvasW - ((cols - 1) * pitchX + tileW) else 0
        val leftoverY = if (rows > 0) canvasH - ((rows - 1) * pitchY + tileH) else 0
        val clipped = cols > 0 && (leftoverX > 0 || leftoverY > 0)
        when {
            cols == 0 || rows == 0 -> {
                stage = WmarktileStage.Degraded
                lastMark = WmarktileMark.ZERO_TILE
                stats = stats.copy(zeroTileCount = stats.zeroTileCount + 1)
            }
            degraded -> {
                stage = WmarktileStage.Degraded
            }
            else -> {
                stage = WmarktileStage.Ready
                if (lastMark != WmarktileMark.CLAMPED) {
                    lastMark = WmarktileMark.PLAIN
                }
            }
        }
        if (clipped) {
            stats = stats.copy(clippedCount = stats.clippedCount + 1)
        }
        state = TileLayoutState(
            spec = TileSpec(canvasW, canvasH, tileW, tileH, gapX, gapY),
            cols = cols,
            rows = rows,
            total = total,
            clipped = clipped,
            lastEventMs = lastMs,
        )
    }

    private fun onReset(): TileLayoutState {
        canvasW = 0
        canvasH = 0
        tileW = 0
        tileH = 0
        gapX = 0
        gapY = 0
        canvasKnown = false
        tileKnown = false
        degraded = false
        lastCanvasW = UNKNOWN
        lastCanvasH = UNKNOWN
        lastTileW = UNKNOWN
        lastTileH = UNKNOWN
        lastGapX = UNKNOWN
        lastGapY = UNKNOWN
        lastMs = 0L
        reason = ""
        lastMark = WmarktileMark.PLAIN
        stage = WmarktileStage.Empty
        state = TileLayoutState(
            spec = TileSpec(0, 0, 0, 0, 0, 0),
            cols = 0,
            rows = 0,
            total = 0,
            clipped = false,
            lastEventMs = 0L,
        )
        return publish()
    }

    private fun reject(): TileLayoutState {
        lastMark = WmarktileMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = WmarktileStage.Failed
        lastMark = WmarktileMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): TileLayoutState = state
}
