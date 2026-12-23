package io.legado.app.core.host.inkpounce

import kotlin.math.min

/**
 * 墨扑粉状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粉量钳制、
 * 匀细覆盖度折算与结块判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sootPowderG 钳到 [0, 40]，越界计 clamped。
 * - ② meshCount 钳到 [40, 400]，越界计 clamped。
 * - ③ evenness = min(1, 粉量/40×0.4 + 目数/400×0.6)，钳到 [0, 1]。
 * - ④ meshCount < 80 时 clumped=true，计 clumped。
 * - ⑤ 同粉量同目数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / clumped）/ Empty（未设粉量）/ Failed。
 */
class InkpounceHost {

    private companion object {
        /** 粉量下限（判据①）。 */
        const val POWDER_MIN = 0f

        /** 粉量上限（判据①）。 */
        const val POWDER_MAX = 40f

        /** 粉量折算基准：满覆盖度对应粉量 40g（判据③）。 */
        const val POWDER_BASE = 40f

        /** 目数下限（判据②）。 */
        const val MESH_MIN = 40

        /** 目数上限（判据②）。 */
        const val MESH_MAX = 400

        /** 目数折算基准：满覆盖度对应目数 400（判据③）。 */
        const val MESH_BASE = 400f

        /** 粉量项权重（判据③）。 */
        const val POWDER_WEIGHT = 0.4f

        /** 目数项权重（判据③）。 */
        const val MESH_WEIGHT = 0.6f

        /** 覆盖度归一上限（判据③）。 */
        const val EVENNESS_MAX = 1f

        /** 结块闸门：目数严格小于该值判结块（判据④）。 */
        const val CLUMP_GATE = 80
    }

    /** 当前扑粉快照（不可变，外部只读）。 */
    var state: PounceState = PounceState(
        spec = PounceSpec(sootPowderG = 0f, meshCount = 0),
        evenness = 0f,
        clumped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpounceStage = InkpounceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpounceMark = InkpounceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpounceStats = InkpounceStats.Empty
        private set

    /** 当前粉量（已钳制）。 */
    private var powder: Float = 0f

    /** 当前目数（已钳制）。 */
    private var mesh: Int = 0

    /** 是否已设粉量（判据⑥ Empty 口径）。 */
    private var powderKnown: Boolean = false

    /** 是否已设目数；未设前不触发结块标记，避免空数据误报。 */
    private var meshKnown: Boolean = false

    /** 当前结块标记（快照回读）。 */
    private var clumped: Boolean = false

    /** 当前匀细覆盖度（快照回读）。 */
    private var evenness: Float = 0f

    /** 上一条原始粉量；用于判据⑤幂等比对。 */
    private var rawPowder: Float? = null

    /** 上一条原始目数；用于判据⑤幂等比对。 */
    private var rawMesh: Int? = null

    /** 降级置位：发生过 clamped / clumped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpounceEvent): PounceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpounceEvent.SetPowder -> onSetPowder(event.g)
            is InkpounceEvent.SetMesh -> onSetMesh(event.m)
            InkpounceEvent.Reset -> onReset()
        }
    }

    private fun onSetPowder(g: Float): PounceState {
        if (stage == InkpounceStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("粉量非有限值：$g")
            return state
        }
        powderKnown = true

        // 判据⑤：连续同粉量同目数幂等，早退不改状态，避免重复累加结块 / 钳制计数。
        val idempotent = rawPowder != null && rawPowder == g && rawMesh != null && rawMesh == mesh
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpounceMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < POWDER_MIN || g > POWDER_MAX
        powder = g.coerceIn(POWDER_MIN, POWDER_MAX)
        rawPowder = g
        rawMesh = mesh

        recomputeEvenness()
        // 结块由目数闸门判定：粉量事件只回读快照标记，不重复累计结块计数，避免同态双计。
        clumped = meshKnown && mesh < CLUMP_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkpounceMark.CLAMPED
        } else {
            lastMark = InkpounceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMesh(m: Int): PounceState {
        if (stage == InkpounceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设粉量时目数上报被拒，快照保持 Empty。
        if (!powderKnown) {
            return reject()
        }
        meshKnown = true

        // 判据⑤：连续同目数同粉量幂等，早退不改状态。
        val idempotent = rawPowder != null && rawMesh != null && rawMesh == m
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpounceMark.IDEMPOTENT
            return publish()
        }

        val clamped = m < MESH_MIN || m > MESH_MAX
        mesh = m.coerceIn(MESH_MIN, MESH_MAX)
        rawMesh = m

        recomputeEvenness()
        clumped = mesh < CLUMP_GATE
        // 钳制与结块两条判定独立，分别累计；主标记只记一个（钳制优先）。
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (clumped) {
            degraded = true
            stats = stats.copy(clumpedCount = stats.clumpedCount + 1)
        }
        lastMark = when {
            clamped -> InkpounceMark.CLAMPED
            clumped -> InkpounceMark.CLUMPED
            else -> InkpounceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：覆盖度 = min(1, 粉量/40×0.4 + 目数/400×0.6)，再钳到 [0, 1]。 */
    private fun recomputeEvenness() {
        val powderPart = powder / POWDER_BASE * POWDER_WEIGHT
        val meshPart = mesh.toFloat() / MESH_BASE * MESH_WEIGHT
        val rawEvenness = powderPart + meshPart
        evenness = min(EVENNESS_MAX, rawEvenness.coerceIn(0f, EVENNESS_MAX))
    }

    private fun onReset(): PounceState {
        powder = 0f
        mesh = 0
        powderKnown = false
        meshKnown = false
        clumped = false
        evenness = 0f
        rawPowder = null
        rawMesh = null
        degraded = false
        stage = InkpounceStage.Empty
        reason = null
        lastMark = InkpounceMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkpounceStage.Failed) {
            return
        }
        stage = when {
            !powderKnown -> InkpounceStage.Empty
            degraded -> InkpounceStage.Degraded
            else -> InkpounceStage.Ready
        }
    }

    private fun reject(): PounceState {
        lastMark = InkpounceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkpounceStage.Failed
        lastMark = InkpounceMark.INVALID
    }

    private fun publish(): PounceState {
        state = PounceState(
            spec = PounceSpec(sootPowderG = powder, meshCount = mesh),
            evenness = evenness,
            clumped = clumped,
        )
        return state
    }
}
