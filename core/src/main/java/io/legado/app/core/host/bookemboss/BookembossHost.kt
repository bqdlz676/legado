package io.legado.app.core.host.bookemboss

import io.legado.app.core.host.bookemboss.BookembossEvent
import io.legado.app.core.host.bookemboss.BookembossMark
import io.legado.app.core.host.bookemboss.BookembossStage
import io.legado.app.core.host.bookemboss.BookembossStats
import io.legado.app.core.host.bookemboss.EmbossSpec
import io.legado.app.core.host.bookemboss.EmbossState
import kotlin.math.PI
import kotlin.math.cos

/**
 * 封面压印状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度钳制 / 角度回绕 /
 * 偏置投影规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depthMm 钳到 [0.1, 1.2] mm，越界计 clamped。
 * - ② lightDeg 归一化到 [0, 360)，越界按取模回绕计 wrapped。
 * - ③ highlightOffset = depth × cos(弧度) × 2，shadowOffset = -highlightOffset。
 * - ④ 两者均钳到 [-2.4, 2.4]，越界计 clamped。
 * - ⑤ 深度为 0（含负值）时视为无压印计 flat。
 * - ⑥ 四态 Ready / Degraded（有 clamped / wrapped / flat）/ Empty（未设深度）/ Failed。
 */
class BookembossHost {

    private companion object {
        /** 深度下限（毫米，判据①）。 */
        const val DEPTH_MIN = 0.1f

        /** 深度上限（毫米，判据①）。 */
        const val DEPTH_MAX = 1.2f

        /** 角度满圈（判据②）。 */
        const val FULL_CIRCLE = 360f

        /** 偏置下限（判据④）。 */
        const val OFFSET_MIN = -2.4f

        /** 偏置上限（判据④）。 */
        const val OFFSET_MAX = 2.4f
    }

    /** 当前压印快照（不可变，外部只读）。 */
    var state: EmbossState = EmbossState(
        spec = EmbossSpec(depthMm = 0f, lightDeg = 0f),
        highlightOffset = 0f,
        shadowOffset = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookembossStage = BookembossStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookembossMark = BookembossMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookembossStats = BookembossStats.Empty
        private set

    /** 深度是否已设置；未设置落 Empty（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 当前印压深度（毫米）。 */
    private var depthMm: Float = 0f

    /** 当前光源方向角（度，归一化后）。 */
    private var lightDeg: Float = 0f

    /** 当前高光 / 阴影偏置。 */
    private var highlight: Float = 0f
    private var shadow: Float = 0f

    /** 降级置位：发生过 clamped / wrapped / flat 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，钳制与回绕口径只此一处。 */
    fun dispatch(event: BookembossEvent): EmbossState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookembossEvent.SetDepth -> onSetDepth(event.v)
            is BookembossEvent.SetLight -> onSetLight(event.deg)
            BookembossEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(v: Float): EmbossState {
        if (stage == BookembossStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            return reject()
        }

        depthSet = true
        if (v <= 0f) {
            depthMm = 0f
            degraded = true
            stats = stats.copy(flatCount = stats.flatCount + 1)
            lastMark = BookembossMark.FLAT
        } else {
            val clamped = v < DEPTH_MIN || v > DEPTH_MAX
            depthMm = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
            if (clamped) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = BookembossMark.CLAMPED
            } else {
                lastMark = BookembossMark.PLAIN
            }
        }
        recomputeOffsets()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLight(deg: Float): EmbossState {
        if (stage == BookembossStage.Failed) {
            return reject()
        }
        if (deg.isNaN() || deg.isInfinite()) {
            return reject()
        }

        val wrapped = deg < 0f || deg >= FULL_CIRCLE
        lightDeg = ((deg % FULL_CIRCLE) + FULL_CIRCLE) % FULL_CIRCLE
        if (wrapped) {
            degraded = true
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
            lastMark = BookembossMark.WRAPPED
        } else {
            lastMark = BookembossMark.PLAIN
        }
        recomputeOffsets()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 高光 = depth × cos(弧度) × 2；阴影取反；二者再钳到 [-2.4, 2.4]（判据③④）。 */
    private fun recomputeOffsets() {
        if (!depthSet || depthMm == 0f) {
            highlight = 0f
            shadow = 0f
            return
        }
        val rad = lightDeg * PI.toFloat() / 180f
        val raw = depthMm * cos(rad.toDouble()).toFloat() * 2f
        val offsetClamped = raw < OFFSET_MIN || raw > OFFSET_MAX
        highlight = raw.coerceIn(OFFSET_MIN, OFFSET_MAX)
        shadow = -highlight
        if (offsetClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
    }

    private fun onReset(): EmbossState {
        depthSet = false
        depthMm = 0f
        lightDeg = 0f
        highlight = 0f
        shadow = 0f
        degraded = false
        stage = BookembossStage.Empty
        reason = null
        lastMark = BookembossMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == BookembossStage.Failed) {
            return
        }
        stage = when {
            !depthSet -> BookembossStage.Empty
            degraded -> BookembossStage.Degraded
            else -> BookembossStage.Ready
        }
    }

    private fun reject(): EmbossState {
        lastMark = BookembossMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): EmbossState {
        state = EmbossState(
            spec = EmbossSpec(depthMm = depthMm, lightDeg = lightDeg),
            highlightOffset = highlight,
            shadowOffset = shadow,
        )
        return state
    }
}
