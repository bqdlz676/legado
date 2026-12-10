package io.legado.app.core.host.pressblank

import io.legado.app.core.host.pressblank.PressblankEvent
import io.legado.app.core.host.pressblank.PressblankHint
import io.legado.app.core.host.pressblank.PressblankMark
import io.legado.app.core.host.pressblank.PressblankStage
import io.legado.app.core.host.pressblank.PressblankZone
import io.legado.app.core.host.pressblank.PressblankStats

/**
 * 无命中装配迁移器（纯 JVM，可单测）。
 *
 * 判定口径（整数几何）：
 * - 先判越界，再判页边留白带，再判上下装饰带，其余归正文空白间隙；
 * - 每区给稳定文案键与可读提示；仅正文空白间隙声明可接续动作；
 * - 尺寸非正、带宽为负、时刻为负：落对应拒收或非法态，不抛异常；
 * - 四态 Ready / Degraded(有损耗) / Empty(无样本) / Failed(非法入参)。
 *
 * 收口取舍：分区判定先越界、再页边、再装饰、余归正文，命中唯一可对账；坐标与带宽闭区间按等号归属，贴线不跨入邻区；尺寸非正、带宽为负、时刻为负落非法拒收不抛异常；仅正文间隙声明可接续动作；有拒收 / 损耗即 Degraded，纯正文 Ready；Failed 落定不被常规事件覆盖。
 */
class PressblankHost {

    /** 初始占位面孔：未探测。 */
    var state: PressblankHint = PressblankHint(
        zone = PressblankZone.BLANK_BODY,
        copyKey = "",
        prompt = "",
        actionable = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PressblankStage = PressblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PressblankMark = PressblankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PressblankStats = PressblankStats.Empty
        private set

    /** 是否完成过至少一次探测。 */
    private var probedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: PressblankEvent): PressblankHint {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PressblankEvent.Probe -> onProbe(
                event.x,
                event.y,
                event.width,
                event.height,
                event.edgePx,
                event.decorTopPx,
                event.decorBottomPx,
                event.nowMs,
            )
            PressblankEvent.Reset -> onReset()
        }
    }

    /** 一次落点探测，装配对应提示面孔。 */
    fun probe(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        edgePx: Int,
        decorTopPx: Int,
        decorBottomPx: Int,
        nowMs: Long,
    ): PressblankHint {
        if (nowMs < 0L) {
            return markInvalid("negative-probe-time", "probe time is negative")
        }
        if (width <= 0 || height <= 0) {
            return markInvalid("non-positive-size", "view size is non-positive")
        }
        if (edgePx < 0 || decorTopPx < 0 || decorBottomPx < 0) {
            return markInvalid("negative-band", "band width is negative")
        }
        probedOnce = true

        if (x < 0 || x >= width || y < 0 || y >= height) {
            state = face(PressblankZone.OUT_OF_BOUNDS)
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = PressblankMark.MISS
            lastHint = "out-of-bounds"
            refreshStage()
            return state
        }

        if (x < edgePx || x >= width - edgePx || y < edgePx || y >= height - edgePx) {
            state = face(PressblankZone.EDGE_BAND)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = PressblankMark.EDGE
            lastHint = "edge-band"
            refreshStage()
            return state
        }

        if (y < decorTopPx || y >= height - decorBottomPx) {
            state = face(PressblankZone.DECOR_BAND)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = PressblankMark.DECOR
            lastHint = "decor-band"
            refreshStage()
            return state
        }

        state = face(PressblankZone.BLANK_BODY)
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = PressblankMark.BLANK
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onProbe(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        edgePx: Int,
        decorTopPx: Int,
        decorBottomPx: Int,
        nowMs: Long,
    ): PressblankHint = probe(x, y, width, height, edgePx, decorTopPx, decorBottomPx, nowMs)

    /** 按分区给出稳定文案键与可读提示。 */
    private fun face(zone: PressblankZone): PressblankHint = when (zone) {
        PressblankZone.BLANK_BODY -> PressblankHint(
            zone = zone,
            copyKey = "pressblank.blank_body",
            prompt = "落在正文空白间隙",
            actionable = true,
        )
        PressblankZone.EDGE_BAND -> PressblankHint(
            zone = zone,
            copyKey = "pressblank.edge_band",
            prompt = "落在页边留白带",
            actionable = false,
        )
        PressblankZone.DECOR_BAND -> PressblankHint(
            zone = zone,
            copyKey = "pressblank.decor_band",
            prompt = "落在标题装饰区",
            actionable = false,
        )
        PressblankZone.OUT_OF_BOUNDS -> PressblankHint(
            zone = zone,
            copyKey = "pressblank.out_of_bounds",
            prompt = "落点在可视区之外",
            actionable = false,
        )
    }

    private fun markInvalid(hint: String, cause: String): PressblankHint {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = PressblankMark.INVALID
        lastHint = hint
        stage = PressblankStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): PressblankHint {
        state = PressblankHint(
            zone = PressblankZone.BLANK_BODY,
            copyKey = "",
            prompt = "",
            actionable = false,
        )
        probedOnce = false
        stats = stats.copy(finishedCount = 0)
        stage = PressblankStage.Empty
        reason = ""
        lastMark = PressblankMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == PressblankStage.Failed) return
        stage = when {
            stats.rejectedCount > 0 || stats.clampedCount > 0 -> PressblankStage.Degraded
            !probedOnce -> PressblankStage.Empty
            else -> PressblankStage.Ready
        }
    }
}
