package io.legado.app.core.host.readingcancellus3

import io.legado.app.core.host.readingcancellus3.Readingcancellus3Event
import io.legado.app.core.host.readingcancellus3.Readingcancellus3Mark
import io.legado.app.core.host.readingcancellus3.Readingcancellus3Stage
import io.legado.app.core.host.readingcancellus3.Readingcancellus3Stats
import io.legado.app.core.host.readingcancellus3.Cancellus3Spec
import io.legado.app.core.host.readingcancellus3.Cancellus3State

/**
 * 格栅隔断状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，开间 / 屏板厚钳制、
 * 格律感折算与滞光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bays 钳到 [3, 15]，越界计 clamped。
 * - ② screenMm 钳到 [40, 240]，越界计 clamped。
 * - ③ lattice = min(1, 开间/15×0.45 + 屏板厚/240×0.55)，coerceIn [0,1]。
 * - ④ screenMm > 180 时 opaque=true，计 opaque（180 不判）。
 * - ⑤ 同开间同屏板厚重复下发幂等，计 idempotent，不改状态。
 * - ⑥ Ready / Degraded（clamped / opaque）/ Empty（未设开间）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingCancellus3Host {

    private companion object {
        /** 开间下限（判据①）。 */
        const val BAY_MIN = 3

        /** 开间上限（判据①）。 */
        const val BAY_MAX = 15

        /** 屏板厚下限（判据②）。 */
        const val SCREEN_MIN = 40

        /** 屏板厚上限（判据②）。 */
        const val SCREEN_MAX = 240

        /** 开间归一基准（判据③）。 */
        const val BAY_NORM = 15f

        /** 屏板厚归一基准（判据③）。 */
        const val SCREEN_NORM = 240f

        /** 开间折算格律感权重（判据③）。 */
        const val WEIGHT_BAY = 0.45f

        /** 屏板厚折算格律感权重（判据③）。 */
        const val WEIGHT_SCREEN = 0.55f

        /** 滞光阈值：屏板厚严格大于该值判 opaque（判据④）。 */
        const val OPAQUE_ABOVE = 180
    }

    /** 当前格栅快照（不可变，外部只读）；未设开间时规格为零值。 */
    var state: Cancellus3State = Cancellus3State(
        spec = Cancellus3Spec(bays = 0, screenMm = 0),
        lattice = 0f,
        opaque = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingcancellus3Stage = Readingcancellus3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingcancellus3Mark = Readingcancellus3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingcancellus3Stats = Readingcancellus3Stats.Empty
        private set

    /** 当前开间数；null 表示未设开间（Empty）。 */
    private var bays: Int? = null

    /** 当前屏板厚（已钳制）。 */
    private var screenMm: Int = 0

    /** 是否已设开间（判据⑥ Empty 口径）。 */
    private var baysSet: Boolean = false

    /** 屏板厚是否已设过；用于滞光判定守卫与同值幂等区分。 */
    private var screenSet: Boolean = false

    /** 当前格律感（快照回读）。 */
    private var lattice: Float = 0f

    /** 上一条原始开间；用于判据⑤幂等比对。 */
    private var rawBays: Int? = null

    /** 上一条原始屏板厚；用于判据⑤幂等比对。 */
    private var rawScreen: Int? = null

    /** 降级置位：发生过 clamped / opaque 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingcancellus3Event): Cancellus3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingcancellus3Event.SetBays -> onSetBays(event.n)
            is Readingcancellus3Event.SetScreen -> onSetScreen(event.mm)
            Readingcancellus3Event.Reset -> onReset()
        }
    }

    private fun onSetBays(n: Int): Cancellus3State {
        if (stage == Readingcancellus3Stage.Failed) {
            return reject()
        }

        // 判据⑤：连续同开间同屏板厚幂等，早退不改状态，避免重复累计滞光 / 钳制计数。
        val idempotent = rawBays != null && rawBays == n && rawScreen != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcancellus3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = n < BAY_MIN || n > BAY_MAX
        bays = n.coerceIn(BAY_MIN, BAY_MAX)
        rawBays = n
        baysSet = true

        recomputeLattice()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingcancellus3Mark.CLAMPED
            }
            opaqueOf() -> {
                degraded = true
                stats = stats.copy(opaqueCount = stats.opaqueCount + 1)
                lastMark = Readingcancellus3Mark.OPAQUE
            }
            else -> lastMark = Readingcancellus3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetScreen(mm: Int): Cancellus3State {
        if (stage == Readingcancellus3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设开间时屏板厚上报被拒，快照保持 Empty。
        if (!baysSet) {
            return reject()
        }

        // 判据⑤：连续同屏板厚同开间幂等，早退不改状态。
        val idempotent = rawScreen != null && rawScreen == mm && rawBays != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcancellus3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = mm < SCREEN_MIN || mm > SCREEN_MAX
        screenMm = mm.coerceIn(SCREEN_MIN, SCREEN_MAX)
        rawScreen = mm
        screenSet = true

        recomputeLattice()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingcancellus3Mark.CLAMPED
            }
            opaqueOf() -> {
                degraded = true
                stats = stats.copy(opaqueCount = stats.opaqueCount + 1)
                lastMark = Readingcancellus3Mark.OPAQUE
            }
            else -> lastMark = Readingcancellus3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Cancellus3State {
        bays = null
        screenMm = 0
        baysSet = false
        screenSet = false
        lattice = 0f
        rawBays = null
        rawScreen = null
        degraded = false
        reason = null
        stage = Readingcancellus3Stage.Empty
        lastMark = Readingcancellus3Mark.PLAIN
        return publish()
    }

    /** 判据③：格律感 = min(1, 开间/15×0.45 + 屏板厚/240×0.55)，再钳到 [0, 1]。 */
    private fun recomputeLattice() {
        if (!screenSet) {
            lattice = 0f
            return
        }
        val bayPart = (bays ?: 0).toFloat() / BAY_NORM * WEIGHT_BAY
        val screenPart = screenMm.toFloat() / SCREEN_NORM * WEIGHT_SCREEN
        lattice = minOf(1f, bayPart + screenPart).coerceIn(0f, 1f)
    }

    /** 判据④：屏板厚严格大于 180；屏板厚未设前守卫回读 false，避免拿默认下限误判。 */
    private fun opaqueOf(): Boolean = screenSet && screenMm > OPAQUE_ABOVE

    private fun refreshStage() {
        if (stage == Readingcancellus3Stage.Failed) {
            return
        }
        stage = when {
            !baysSet -> Readingcancellus3Stage.Empty
            degraded -> Readingcancellus3Stage.Degraded
            else -> Readingcancellus3Stage.Ready
        }
    }

    private fun reject(): Cancellus3State {
        lastMark = Readingcancellus3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = Readingcancellus3Stage.Failed
        lastMark = Readingcancellus3Mark.INVALID
    }

    private fun publish(): Cancellus3State {
        val spec = Cancellus3Spec(bays = bays ?: 0, screenMm = screenMm)
        state = Cancellus3State(spec = spec, lattice = lattice, opaque = opaqueOf())
        return state
    }
}
