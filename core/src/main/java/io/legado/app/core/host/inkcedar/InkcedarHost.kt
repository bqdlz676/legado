package io.legado.app.core.host.inkcedar

import io.legado.app.core.host.inkcedar.CedarSpec
import io.legado.app.core.host.inkcedar.CedarState
import io.legado.app.core.host.inkcedar.InkcedarEvent
import io.legado.app.core.host.inkcedar.InkcedarMark
import io.legado.app.core.host.inkcedar.InkcedarStage
import io.legado.app.core.host.inkcedar.InkcedarStats
import kotlin.math.min

/**
 * 墨柏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，扭势 / 墨积钳制、
 * 苍古折算与僵硬判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① trunkTwist 钳到 [1, 10]，越界计 clamped。
 * - ② inkAccumulation 钳到 [0, 1]，越界计 clamped。
 * - ③ antiquity = min(1, trunkTwist/10 × 0.5 + inkAccumulation × 0.5)，钳到 [0, 1]。
 * - ④ antiquity < 0.25 时 rigid=true，计 rigid。
 * - ⑤ 同扭势同墨积幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / rigid）/ Empty（未设扭势）/ Failed。
 */
class InkcedarHost {

    private companion object {
        /** 扭势下限（判据①）。 */
        const val TWIST_MIN = 1

        /** 扭势上限（判据①）。 */
        const val TWIST_MAX = 10

        /** 墨积下限（判据②）。 */
        const val ACC_MIN = 0f

        /** 墨积上限（判据②）。 */
        const val ACC_MAX = 1f

        /** 扭势满档除数（判据③）。 */
        const val TWIST_DIV = 10f

        /** 扭势项权重（判据③）。 */
        const val TWIST_WEIGHT = 0.5f

        /** 墨积项权重（判据③）。 */
        const val ACC_WEIGHT = 0.5f

        /** 苍古度下限（判据③）。 */
        const val ANTIQ_MIN = 0f

        /** 苍古度上限（判据③）。 */
        const val ANTIQ_MAX = 1f

        /** 僵硬闸门：严格小于才僵硬（判据④）。 */
        const val RIGID_GATE = 0.25f
    }

    /** 当前墨柏快照（不可变，外部只读）。 */
    var state: CedarState = CedarState(
        spec = CedarSpec(trunkTwist = 0, inkAccumulation = 0f),
        antiquity = 0f,
        rigid = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcedarStage = InkcedarStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcedarMark = InkcedarMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcedarStats = InkcedarStats.Empty
        private set

    /** 当前扭势（已钳制）。 */
    private var twist: Int = 0

    /** 当前墨积（已钳制）。 */
    private var acc: Float = 0f

    /** 是否已设扭势（判据⑥ Empty 口径）。 */
    private var twistKnown: Boolean = false

    /** 当前僵硬标记（快照回读）。 */
    private var rigid: Boolean = false

    /** 当前苍古度（快照回读）。 */
    private var antiquity: Float = 0f

    /** 上一条原始扭势；用于判据⑤幂等比对。 */
    private var rawTwist: Int? = null

    /** 上一条原始墨积；用于判据⑤幂等比对。 */
    private var rawAcc: Float? = null

    /** 降级置位：发生过 clamped / rigid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcedarEvent): CedarState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcedarEvent.SetTwist -> onSetTwist(event.n)
            is InkcedarEvent.SetAccumulation -> onSetAcc(event.a)
            InkcedarEvent.Reset -> onReset()
        }
    }

    private fun onSetTwist(n: Int): CedarState {
        if (stage == InkcedarStage.Failed) {
            return reject()
        }
        twistKnown = true

        // 判据⑤：连续同扭势同墨积幂等，早退不改状态，避免重复累加僵硬 / 钳制计数。
        val idempotent = rawTwist != null && rawTwist == n && rawAcc != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcedarMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TWIST_MIN || n > TWIST_MAX
        twist = n.coerceIn(TWIST_MIN, TWIST_MAX)
        rawTwist = n

        recomputeAntiquity()
        // 判据④（空维度豁免 + 跃迁落账）：墨积维未设时扭势事件不得按默认零值复合误判僵硬；
        // 仅在 false→true 跃迁时计一次 rigidCount，同态重复落定不双计，恢复后再转坏可再计一次。
        val wasRigid = rigid
        val rigidNow = rawAcc != null && antiquity < RIGID_GATE
        rigid = rigidNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcedarMark.CLAMPED
            }
            rigidNow -> {
                degraded = true
                if (!wasRigid) {
                    stats = stats.copy(rigidCount = stats.rigidCount + 1)
                }
                lastMark = InkcedarMark.RIGID
            }
            else -> lastMark = InkcedarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAcc(a: Float): CedarState {
        if (stage == InkcedarStage.Failed) {
            return reject()
        }
        // 判据⑥：未设扭势时墨积上报被拒，快照保持 Empty。
        if (!twistKnown) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("墨积非有限值：$a")
            return state
        }

        // 判据⑤：连续同墨积同扭势幂等，早退不改状态。
        val idempotent = rawTwist != null && rawAcc != null && rawAcc == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcedarMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < ACC_MIN || a > ACC_MAX
        acc = a.coerceIn(ACC_MIN, ACC_MAX)
        rawAcc = a

        recomputeAntiquity()
        val wasRigid = rigid
        val rigidNow = antiquity < RIGID_GATE
        rigid = rigidNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcedarMark.CLAMPED
            }
            rigidNow -> {
                degraded = true
                if (!wasRigid) {
                    stats = stats.copy(rigidCount = stats.rigidCount + 1)
                }
                lastMark = InkcedarMark.RIGID
            }
            else -> lastMark = InkcedarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CedarState {
        twist = 0
        acc = 0f
        twistKnown = false
        rigid = false
        antiquity = 0f
        rawTwist = null
        rawAcc = null
        degraded = false
        stage = InkcedarStage.Empty
        reason = null
        lastMark = InkcedarMark.PLAIN
        return publish()
    }

    /** 判据③：扭势项 ×0.5 + 墨积项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeAntiquity() {
        val twistPart = twist.toFloat() / TWIST_DIV * TWIST_WEIGHT
        val accPart = acc * ACC_WEIGHT
        val rawAntiq = twistPart + accPart
        antiquity = min(ANTIQ_MAX, rawAntiq.coerceIn(ANTIQ_MIN, ANTIQ_MAX))
    }

    private fun refreshStage() {
        if (stage == InkcedarStage.Failed) {
            return
        }
        stage = when {
            !twistKnown -> InkcedarStage.Empty
            degraded -> InkcedarStage.Degraded
            else -> InkcedarStage.Ready
        }
    }

    private fun reject(): CedarState {
        lastMark = InkcedarMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkcedarStage.Failed
        lastMark = InkcedarMark.INVALID
    }

    private fun publish(): CedarState {
        state = CedarState(
            spec = CedarSpec(trunkTwist = twist, inkAccumulation = acc),
            antiquity = antiquity,
            rigid = rigid,
        )
        return state
    }
}
