package io.legado.app.core.host.shelfarmatura

import io.legado.app.core.host.shelfarmatura.ArmaturaSpec
import io.legado.app.core.host.shelfarmatura.ArmaturaState
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaEvent
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaMark
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaStage
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaStats
import kotlin.math.min

/**
 * 承重骨架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，构件 / 刚度钳制、
 * 完整度折算与缺件判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① memberCount 钳到 [3, 60]，越界计 clamped。
 * - ② nodeStiffness 钳到 [0, 1]，越界计 clamped。
 * - ③ integrity = min(1, 构件/60×0.5 + 刚度×0.5)，钳到 [0, 1]。
 * - ④ memberCount < 6 时 missingMember=true，计 missingMember。
 * - ⑤ 同构件同刚度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / missingMember）/ Empty（未设构件）/ Failed。
 */
class ShelfarmaturaHost {

    private companion object {
        /** 构件数下限（判据①）。 */
        const val MEMBER_MIN = 3

        /** 构件数上限（判据①）。 */
        const val MEMBER_MAX = 60

        /** 节点刚度下限（判据②）。 */
        const val STIFF_MIN = 0f

        /** 节点刚度上限（判据②）。 */
        const val STIFF_MAX = 1f

        /** 构件满档基准：60 件时构件项为 1（判据③）。 */
        const val MEMBER_FULL = 60f

        /** 构件项权重（判据③）。 */
        const val MEMBER_WEIGHT = 0.5f

        /** 刚度项权重（判据③）。 */
        const val STIFFNESS_WEIGHT = 0.5f

        /** 完整度下限（判据③）。 */
        const val INTEGRITY_MIN = 0f

        /** 完整度上限（判据③）。 */
        const val INTEGRITY_MAX = 1f

        /** 缺件构件闸门：构件数严格小于 6 才计入（判据④）。 */
        const val MISSING_MEMBER_GATE = 6
    }

    /** 当前骨架快照（不可变，外部只读）。 */
    var state: ArmaturaState = ArmaturaState(
        spec = ArmaturaSpec(memberCount = MEMBER_MIN, nodeStiffness = STIFF_MIN),
        integrity = 0f,
        missingMember = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfarmaturaStage = ShelfarmaturaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfarmaturaMark = ShelfarmaturaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfarmaturaStats = ShelfarmaturaStats.Empty
        private set

    /** 当前构件数（已钳制）。 */
    private var members: Int = MEMBER_MIN

    /** 当前节点刚度（已钳制）。 */
    private var stiffness: Float = STIFF_MIN

    /** 是否已设构件（判据⑥ Empty 口径）。 */
    private var membersKnown: Boolean = false

    /** 是否已设刚度；未设前不触发缺件计数，避免空数据误报。 */
    private var stiffnessKnown: Boolean = false

    /** 当前缺件标记（快照回读）。 */
    private var missingMember: Boolean = false

    /** 当前完整度（快照回读）。 */
    private var integrity: Float = 0f

    /** 上一条原始构件数；用于判据⑤幂等比对。 */
    private var rawMembers: Int? = null

    /** 上一条原始刚度；用于判据⑤幂等比对。 */
    private var rawStiffness: Float? = null

    /** 降级置位：发生过 clamped / missingMember 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfarmaturaEvent): ArmaturaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfarmaturaEvent.SetMembers -> onSetMembers(event.n)
            is ShelfarmaturaEvent.SetStiffness -> onSetStiffness(event.v)
            ShelfarmaturaEvent.Reset -> onReset()
        }
    }

    private fun onSetMembers(n: Int): ArmaturaState {
        if (stage == ShelfarmaturaStage.Failed) {
            return reject()
        }
        membersKnown = true

        // 判据⑤：连续同构件同刚度幂等，早退不改状态，避免重复累加缺件 / 钳制计数。
        val idempotent = rawMembers != null && rawMembers == n && rawStiffness != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarmaturaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < MEMBER_MIN || n > MEMBER_MAX
        members = n.coerceIn(MEMBER_MIN, MEMBER_MAX)
        rawMembers = n

        recomputeIntegrity()
        // 缺件由构件闸门单独判定：构件事件只回读快照标记，不重复累计缺件计数，避免同态双计。
        missingMember = stiffnessKnown && members < MISSING_MEMBER_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfarmaturaMark.CLAMPED
        } else {
            lastMark = ShelfarmaturaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetStiffness(v: Float): ArmaturaState {
        if (stage == ShelfarmaturaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("节点刚度非有限值：$v")
            return state
        }
        // 判据⑥：未设构件时刚度上报被拒，快照保持 Empty。
        if (!membersKnown) {
            return reject()
        }
        stiffnessKnown = true

        // 判据⑤：连续同刚度同构件幂等，早退不改状态。
        val idempotent = rawMembers != null && rawStiffness != null && rawStiffness == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarmaturaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < STIFF_MIN || v > STIFF_MAX
        stiffness = v.coerceIn(STIFF_MIN, STIFF_MAX)
        rawStiffness = v

        recomputeIntegrity()
        missingMember = members < MISSING_MEMBER_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfarmaturaMark.CLAMPED
            }
            missingMember -> {
                degraded = true
                stats = stats.copy(missingCount = stats.missingCount + 1)
                lastMark = ShelfarmaturaMark.MISSING
            }
            else -> lastMark = ShelfarmaturaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：integrity = min(1, 构件/60×0.5 + 刚度×0.5)，再钳到 [0, 1]。 */
    private fun recomputeIntegrity() {
        val memberPart = members.toFloat() / MEMBER_FULL * MEMBER_WEIGHT
        val stiffnessPart = stiffness * STIFFNESS_WEIGHT
        integrity = min(INTEGRITY_MAX, (memberPart + stiffnessPart).coerceIn(INTEGRITY_MIN, INTEGRITY_MAX))
    }

    private fun onReset(): ArmaturaState {
        members = MEMBER_MIN
        stiffness = STIFF_MIN
        membersKnown = false
        stiffnessKnown = false
        missingMember = false
        integrity = 0f
        rawMembers = null
        rawStiffness = null
        degraded = false
        stage = ShelfarmaturaStage.Empty
        reason = null
        lastMark = ShelfarmaturaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfarmaturaStage.Failed) {
            return
        }
        stage = when {
            !membersKnown -> ShelfarmaturaStage.Empty
            degraded -> ShelfarmaturaStage.Degraded
            else -> ShelfarmaturaStage.Ready
        }
    }

    private fun reject(): ArmaturaState {
        lastMark = ShelfarmaturaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfarmaturaStage.Failed
        lastMark = ShelfarmaturaMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): ArmaturaState {
        state = ArmaturaState(
            spec = ArmaturaSpec(memberCount = members, nodeStiffness = stiffness),
            integrity = integrity,
            missingMember = missingMember,
        )
        return state
    }
}
