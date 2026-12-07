package io.legado.app.core.host.readingxystus3

import io.legado.app.core.host.readingxystus3.Readingxystus3Event
import io.legado.app.core.host.readingxystus3.Readingxystus3Mark
import io.legado.app.core.host.readingxystus3.Readingxystus3Stage
import io.legado.app.core.host.readingxystus3.Readingxystus3Stats
import io.legado.app.core.host.readingxystus3.Xystus3Spec
import io.legado.app.core.host.readingxystus3.Xystus3State

/**
 * 园径柱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，花坛 / 步道钳制、
 * 游廊感折算与狭窄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beds 钳到 [1, 12]，越界计 clamped。
 * - ② walkMm 钳到 [800, 3200]，越界计 clamped。
 * - ③ promenade = 花坛/12×0.4 + 步道/3200×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ walkMm < 1200 时 narrow=true，计 narrow（1200 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / narrow）/ Empty（未设花坛）/ Failed；未设花坛时步道动作被拒。
 */
class ReadingXystus3Host {

    private companion object {
        /** 花坛数下限（判据①）。 */
        const val BEDS_MIN = 1

        /** 花坛数上限（判据①）。 */
        const val BEDS_MAX = 12

        /** 步道宽下限 mm（判据②）。 */
        const val WALK_MIN = 800

        /** 步道宽上限 mm（判据②）。 */
        const val WALK_MAX = 3200

        /** 狭窄闸门：步道宽严格小于此值 mm 判 narrow（判据④）。 */
        const val NARROW_BELOW = 1200

        /** 花坛数折合游廊感权重（判据③）。 */
        const val WEIGHT_BEDS = 0.4f

        /** 步道宽折合游廊感权重（判据③）。 */
        const val WEIGHT_WALK = 0.6f

        /** 花坛数归一分母（判据③）。 */
        const val BEDS_NORM = 12f

        /** 步道宽归一分母 mm（判据③）。 */
        const val WALK_NORM = 3200f

        /** 游廊感归一上限（判据③）。 */
        const val PROMENADE_MAX = 1f
    }

    /** 当前园径快照（不可变，外部只读）；未设花坛时规格为零值。 */
    var state: Xystus3State = Xystus3State(
        spec = Xystus3Spec(beds = 0, walkMm = 0),
        promenade = 0f,
        narrow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingxystus3Stage = Readingxystus3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingxystus3Mark = Readingxystus3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingxystus3Stats = Readingxystus3Stats.Empty
        private set

    /** 当前归一后的花坛数。 */
    private var beds: Int = 0

    /** 花坛数是否已设置；未设置落 Empty（判据⑥）。 */
    private var bedsSet: Boolean = false

    /** 当前归一后的步道宽 mm。 */
    private var walk: Int = 0

    /** 步道宽是否已设置；未设置前不触发游廊感折算与狭窄判定（边界守卫）。 */
    private var walkSet: Boolean = false

    /** 当前游廊感折算值。 */
    private var promenade: Float = 0f

    /** 当前是否狭窄。 */
    private var narrow: Boolean = false

    /** 降级置位：发生过 clamped / narrow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingxystus3Event): Xystus3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingxystus3Event.SetBeds -> onSetBeds(event.n)
            is Readingxystus3Event.SetWalk -> onSetWalk(event.mm)
            Readingxystus3Event.Reset -> onReset()
        }
    }

    private fun onSetBeds(n: Int): Xystus3State {
        if (stage == Readingxystus3Stage.Failed) {
            return reject()
        }
        val clamped = n < BEDS_MIN || n > BEDS_MAX
        val bedsClamped = n.coerceIn(BEDS_MIN, BEDS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (bedsSet && beds == bedsClamped && walk == this.walk) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingxystus3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        beds = bedsClamped
        bedsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (narrow) {
            degraded = true
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
        }
        lastMark = when {
            narrow -> Readingxystus3Mark.NARROW
            clamped -> Readingxystus3Mark.CLAMPED
            else -> Readingxystus3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWalk(mm: Int): Xystus3State {
        if (stage == Readingxystus3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设花坛时步道动作被拒，快照保持空态。
        if (!bedsSet) {
            return reject()
        }
        val clamped = mm < WALK_MIN || mm > WALK_MAX
        val walkClamped = mm.coerceIn(WALK_MIN, WALK_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (walkSet && walk == walkClamped && beds == this.beds) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingxystus3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        walk = walkClamped
        walkSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (narrow) {
            degraded = true
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
        }
        lastMark = when {
            narrow -> Readingxystus3Mark.NARROW
            clamped -> Readingxystus3Mark.CLAMPED
            else -> Readingxystus3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 游廊感 = min(1, 花坛/12×0.4 + 步道/3200×0.6)；狭窄 = 步道 < 1200（判据③④）。 */
    private fun recompute() {
        if (!bedsSet) {
            promenade = 0f
            narrow = false
            return
        }
        // W586 教训：第二字段未设前不回读狭窄判定，避免拿默认值误判。
        if (!walkSet) {
            promenade = 0f
            narrow = false
            return
        }
        val bedsPart = beds.toFloat() / BEDS_NORM * WEIGHT_BEDS
        val walkPart = walk.toFloat() / WALK_NORM * WEIGHT_WALK
        val raw = bedsPart + walkPart
        promenade = minOf(PROMENADE_MAX, raw).coerceIn(0f, PROMENADE_MAX)
        narrow = walk < NARROW_BELOW
    }

    private fun onReset(): Xystus3State {
        beds = 0
        bedsSet = false
        walk = 0
        walkSet = false
        promenade = 0f
        narrow = false
        degraded = false
        stage = Readingxystus3Stage.Empty
        reason = null
        lastMark = Readingxystus3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingxystus3Stage.Failed) {
            return
        }
        stage = when {
            !bedsSet -> Readingxystus3Stage.Empty
            degraded -> Readingxystus3Stage.Degraded
            else -> Readingxystus3Stage.Ready
        }
    }

    private fun reject(): Xystus3State {
        lastMark = Readingxystus3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Xystus3State {
        state = Xystus3State(
            spec = Xystus3Spec(beds = beds, walkMm = walk),
            promenade = promenade,
            narrow = narrow,
        )
        return state
    }
}
