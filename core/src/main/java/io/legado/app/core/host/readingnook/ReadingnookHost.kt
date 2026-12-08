package io.legado.app.core.host.readingnook

import io.legado.app.core.host.readingnook.NookSpec
import io.legado.app.core.host.readingnook.NookState
import io.legado.app.core.host.readingnook.ReadingnookEvent
import io.legado.app.core.host.readingnook.ReadingnookMark
import io.legado.app.core.host.readingnook.ReadingnookStage
import io.legado.app.core.host.readingnook.ReadingnookStats

/**
 * 读书角落状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，角宽钳制、
 * 舒适度折算与偏挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① nookWidthDp 钳到 [160, 900]，越界计 clamped。
 * - ② furnitureDp 钳到 [100, 800]，越界计 clamped。
 * - ③ comfort = (nookWidthDp - furnitureDp)/nookWidthDp，钳到 [0, 1]，负数钳 0。
 * - ④ comfort < 0.25 时 tight=true，计 tight。
 * - ⑤ 同 nook+furniture 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / tight）/ Empty（未设角宽）/ Failed。
 */
class ReadingnookHost {

    private companion object {
        /** 角宽下限（判据①）。 */
        const val NOOK_MIN = 160f

        /** 角宽上限（判据①）。 */
        const val NOOK_MAX = 900f

        /** 家具宽下限（判据②）。 */
        const val FURN_MIN = 100f

        /** 家具宽上限（判据②）。 */
        const val FURN_MAX = 800f

        /** 舒适度归一上限（判据③）。 */
        const val COMFORT_MAX = 1f

        /** 偏挤阈值：舒适度严格小于该值判偏挤（判据④）。 */
        const val TIGHT_THRESHOLD = 0.25f
    }

    /** 当前角落快照（不可变，外部只读）。 */
    var state: NookState = NookState(
        spec = NookSpec(nookWidthDp = 0f, furnitureDp = 0f),
        comfort = 0f,
        tight = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingnookStage = ReadingnookStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingnookMark = ReadingnookMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingnookStats = ReadingnookStats.Empty
        private set

    /** 当前角宽（已钳制）。 */
    private var nookWidthDp: Float = 0f

    /** 当前家具宽（已钳制）。 */
    private var furnitureDp: Float = 0f

    /** 是否已设角宽（判据⑥ Empty 口径）。 */
    private var nookKnown: Boolean = false

    /** 当前偏挤标记（快照回读）。 */
    private var tight: Boolean = false

    /** 当前舒适度（快照回读）。 */
    private var comfort: Float = 0f

    /** 上一条原始角宽；用于判据⑤幂等比对。 */
    private var rawNook: Float? = null

    /** 上一条原始家具宽；用于判据⑤幂等比对。 */
    private var rawFurniture: Float? = null

    /** 降级置位：发生过 clamped / tight 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingnookEvent): NookState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingnookEvent.SetNook -> onSetNook(event.w)
            is ReadingnookEvent.SetFurniture -> onSetFurniture(event.w)
            ReadingnookEvent.Reset -> onReset()
        }
    }

    private fun onSetNook(w: Float): NookState {
        if (stage == ReadingnookStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("角宽非有限值：$w")
            return state
        }
        nookKnown = true

        // 判据⑤：连续同角宽同家具宽幂等，早退不改状态，避免重复累加偏挤 / 钳制计数。
        val idempotent = rawNook != null && rawNook == w && rawFurniture != null && rawFurniture == furnitureDp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingnookMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < NOOK_MIN || w > NOOK_MAX
        nookWidthDp = w.coerceIn(NOOK_MIN, NOOK_MAX)
        rawNook = w
        rawFurniture = furnitureDp

        recomputeComfort()
        tight = settleTight()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingnookMark.CLAMPED
            }
            tight -> lastMark = ReadingnookMark.TIGHT
            else -> lastMark = ReadingnookMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFurniture(w: Float): NookState {
        if (stage == ReadingnookStage.Failed) {
            return reject()
        }
        // 判据⑥：未设角宽时家具宽上报被拒，快照保持 Empty。
        if (!nookKnown) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("家具宽非有限值：$w")
            return state
        }

        // 判据⑤：连续同家具宽同角宽幂等，早退不改状态。
        val idempotent = rawNook != null && rawFurniture != null && rawFurniture == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingnookMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < FURN_MIN || w > FURN_MAX
        furnitureDp = w.coerceIn(FURN_MIN, FURN_MAX)
        rawFurniture = w

        recomputeComfort()
        tight = settleTight()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingnookMark.CLAMPED
            }
            tight -> lastMark = ReadingnookMark.TIGHT
            else -> lastMark = ReadingnookMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): NookState {
        nookWidthDp = 0f
        furnitureDp = 0f
        nookKnown = false
        tight = false
        comfort = 0f
        rawNook = null
        rawFurniture = null
        degraded = false
        stage = ReadingnookStage.Empty
        reason = null
        lastMark = ReadingnookMark.PLAIN
        return publish()
    }

    /** 判据③：comfort = (角宽 − 家具宽)/角宽，钳到 [0, 1]，负数钳 0；角宽钳后 ≥160，不除零。 */
    private fun recomputeComfort() {
        val rawComfort = (nookWidthDp - furnitureDp) / nookWidthDp
        comfort = rawComfort.coerceIn(0f, COMFORT_MAX)
    }

    /** 偏挤为角宽/家具宽合取状态，边沿触发：仅 false→true 跃迁计一次，两入口共用；同一条记录多次合法提交最多 +1。 */
    private fun settleTight(): Boolean {
        val next = comfort < TIGHT_THRESHOLD
        if (next && !state.tight) {
            degraded = true
            stats = stats.copy(tightCount = stats.tightCount + 1)
        }
        return next
    }

    private fun refreshStage() {
        if (stage == ReadingnookStage.Failed) {
            return
        }
        stage = when {
            !nookKnown -> ReadingnookStage.Empty
            degraded -> ReadingnookStage.Degraded
            else -> ReadingnookStage.Ready
        }
    }

    private fun reject(): NookState {
        lastMark = ReadingnookMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingnookStage.Failed
        lastMark = ReadingnookMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): NookState {
        state = NookState(
            spec = NookSpec(nookWidthDp = nookWidthDp, furnitureDp = furnitureDp),
            comfort = comfort,
            tight = tight,
        )
        return state
    }
}
