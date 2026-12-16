package io.legado.app.core.host.inkasphalt

import io.legado.app.core.host.inkasphalt.AsphaltSpec
import io.legado.app.core.host.inkasphalt.AsphaltState
import io.legado.app.core.host.inkasphalt.InkasphaltEvent
import io.legado.app.core.host.inkasphalt.InkasphaltMark
import io.legado.app.core.host.inkasphalt.InkasphaltStage
import io.legado.app.core.host.inkasphalt.InkasphaltStats
import kotlin.math.min

/**
 * 地沥青状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度 / 目数钳制、
 * 沉厚折算与起霜判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① purity 钳到 [0, 1]，越界计 clamped。
 * - ② grindMesh 钳到 [80, 600]，越界计 clamped。
 * - ③ depth = min(1, 纯度×0.7 + 目/600×0.3)，钳到 [0, 1]。
 * - ④ purity > 0.9 时 bloom=true，计 bloom。
 * - ⑤ 同比同目幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bloom）/ Empty（未设纯度）/ Failed。
 */
class InkasphaltHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val PURITY_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val PURITY_MAX = 1f

        /** 纯度项权重（判据③）。 */
        const val PURITY_WEIGHT = 0.7f

        /** 目数下限（判据②）。 */
        const val MESH_MIN = 80

        /** 目数上限（判据②）。 */
        const val MESH_MAX = 600

        /** 目数折算基准：600 目时目数项为 1（判据③）。 */
        const val MESH_BASE = 600f

        /** 目数项权重（判据③）。 */
        const val MESH_WEIGHT = 0.3f

        /** 沉厚归一下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 沉厚归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 起霜闸门：纯度大于 0.9 判起霜（判据④）。 */
        const val BLOOM_GATE = 0.9f
    }

    /** 当前地沥青快照（不可变，外部只读）。 */
    var state: AsphaltState = AsphaltState(
        spec = AsphaltSpec(purity = PURITY_MIN, grindMesh = MESH_MIN),
        depth = 0f,
        bloom = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkasphaltStage = InkasphaltStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkasphaltMark = InkasphaltMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkasphaltStats = InkasphaltStats.Empty
        private set

    /** 当前纯度（已钳制）。 */
    private var purity: Float = PURITY_MIN

    /** 当前目数（已钳制）。 */
    private var mesh: Int = MESH_MIN

    /** 是否已设纯度（判据⑥ Empty 口径）。 */
    private var purityKnown: Boolean = false

    /** 是否已设目数；未设前不触发起霜标记，避免空数据误报。 */
    private var meshKnown: Boolean = false

    /** 当前起霜标记（快照回读）。 */
    private var bloom: Boolean = false

    /** 当前墨色沉厚度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawPurity: Float? = null

    /** 上一条原始目数；用于判据⑤幂等比对。 */
    private var rawMesh: Int? = null

    /** 降级置位：发生过 clamped / bloom 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkasphaltEvent): AsphaltState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkasphaltEvent.SetPurity -> onSetPurity(event.v)
            is InkasphaltEvent.SetMesh -> onSetMesh(event.n)
            InkasphaltEvent.Reset -> onReset()
        }
    }

    private fun onSetPurity(v: Float): AsphaltState {
        if (stage == InkasphaltStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("纯度非有限值：$v")
            return state
        }
        purityKnown = true

        // 判据⑤：连续同比同目幂等，早退不改状态，避免重复累计起霜 / 钳制计数。
        val idempotent = rawPurity != null && rawPurity == v && rawMesh != null && rawMesh == mesh
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkasphaltMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PURITY_MIN || v > PURITY_MAX
        purity = v.coerceIn(PURITY_MIN, PURITY_MAX)
        rawPurity = v
        rawMesh = mesh

        recomputeDepth()
        bloom = purity > BLOOM_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkasphaltMark.CLAMPED
            }
            bloom -> {
                degraded = true
                stats = stats.copy(bloomCount = stats.bloomCount + 1)
                lastMark = InkasphaltMark.BLOOM
            }
            else -> lastMark = InkasphaltMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMesh(n: Int): AsphaltState {
        if (stage == InkasphaltStage.Failed) {
            return reject()
        }
        // 判据⑥：未设纯度时目数上报被拒，快照保持 Empty。
        if (!purityKnown) {
            return reject()
        }
        meshKnown = true

        // 判据⑤：连续同目同比幂等，早退不改状态。
        val idempotent = rawPurity != null && rawMesh != null && rawMesh == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkasphaltMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < MESH_MIN || n > MESH_MAX
        mesh = n.coerceIn(MESH_MIN, MESH_MAX)
        rawMesh = n

        recomputeDepth()
        // 起霜由纯度闸门判定；目数事件只回读快照标记，不重复累计起霜计数，避免同态双计。
        bloom = purityKnown && purity > BLOOM_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkasphaltMark.CLAMPED
        } else {
            lastMark = InkasphaltMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉厚 = min(1, 纯度×0.7 + 目/600×0.3)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val purityPart = purity * PURITY_WEIGHT
        val meshPart = mesh.toFloat() / MESH_BASE * MESH_WEIGHT
        val rawDepth = purityPart + meshPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): AsphaltState {
        purity = PURITY_MIN
        mesh = MESH_MIN
        purityKnown = false
        meshKnown = false
        bloom = false
        depth = 0f
        rawPurity = null
        rawMesh = null
        degraded = false
        stage = InkasphaltStage.Empty
        reason = null
        lastMark = InkasphaltMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkasphaltStage.Failed) {
            return
        }
        stage = when {
            !purityKnown -> InkasphaltStage.Empty
            degraded -> InkasphaltStage.Degraded
            else -> InkasphaltStage.Ready
        }
    }

    private fun reject(): AsphaltState {
        lastMark = InkasphaltMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkasphaltStage.Failed
        lastMark = InkasphaltMark.INVALID
    }

    private fun publish(): AsphaltState {
        state = AsphaltState(
            spec = AsphaltSpec(purity = purity, grindMesh = mesh),
            depth = depth,
            bloom = bloom,
        )
        return state
    }
}
