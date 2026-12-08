package io.legado.app.core.host.readingscriniolum

import io.legado.app.core.host.readingscriniolum.ScriniolumSpec
import io.legado.app.core.host.readingscriniolum.ScriniolumState
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumEvent
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumMark
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumStage
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumStats
import kotlin.math.min

/**
 * 卷册小架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数 / 积尘钳制与
 * 霉味判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelves 钳到 [1, 10]，越界计 clamped。
 * - ② dust 钳到 [0, 100]，越界计 clamped；未设层数时先到的积尘事件被拒。
 * - ③ order = 层数/10×0.4 + (100 − 积尘)/100×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ dust > 60 时 musty=true，计 musty。
 * - ⑤ 同 shelves / dust 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / musty）/ Empty（未设层数）/ Failed。
 */
class ReadingscriniolumHost {

    private companion object {
        /** 层数下限（判据①）。 */
        const val SHELVES_MIN = 1

        /** 层数上限（判据①）。 */
        const val SHELVES_MAX = 10

        /** 积尘下限（判据②）。 */
        const val DUST_MIN = 0

        /** 积尘上限（判据②）。 */
        const val DUST_MAX = 100

        /** 霉味阈值：积尘严格大于此值判 musty（判据④）。 */
        const val MUSTY_ABOVE = 60

        /** 层数折合整洁度权重（判据③）。 */
        const val WEIGHT_SHELVES = 0.4f

        /** 积尘折合整洁度权重（判据③）。 */
        const val WEIGHT_DUST = 0.6f
    }

    /** 当前卷册小架快照（不可变，外部只读）；未设层数时规格为零值。 */
    var state: ScriniolumState = ScriniolumState(
        spec = ScriniolumSpec(shelves = 0, dust = 0),
        order = 0f,
        musty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingscriniolumStage = ReadingscriniolumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingscriniolumMark = ReadingscriniolumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingscriniolumStats = ReadingscriniolumStats.Empty
        private set

    /** 当前层数；null 表示未设层数（Empty）。 */
    private var shelves: Int? = null

    /** 当前积尘（判据②）。 */
    private var dust: Int = 0

    /** 是否已设过层数；未设落 Empty（判据⑥）。 */
    private var shelvesSet: Boolean = false

    /** 积尘是否已设过；用于区分首次下发与同值幂等。 */
    private var dustSet: Boolean = false

    /** 降级置位：发生过 clamped / musty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingscriniolumEvent): ScriniolumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingscriniolumEvent.SetShelves -> onSetShelves(event.n)
            is ReadingscriniolumEvent.SetDust -> onSetDust(event.v)
            ReadingscriniolumEvent.Reset -> onReset()
        }
    }

    private fun onSetShelves(raw: Int): ScriniolumState {
        if (stage == ReadingscriniolumStage.Failed) {
            return reject()
        }
        val stored = shelves
        if (shelvesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscriniolumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SHELVES_MIN || raw > SHELVES_MAX
        shelves = raw.coerceIn(SHELVES_MIN, SHELVES_MAX)
        shelvesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingscriniolumMark.CLAMPED else ReadingscriniolumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDust(raw: Int): ScriniolumState {
        if (stage == ReadingscriniolumStage.Failed) {
            return reject()
        }
        if (!shelvesSet) {
            return reject()
        }
        if (dustSet && raw == dust) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscriniolumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < DUST_MIN || raw > DUST_MAX
        dust = raw.coerceIn(DUST_MIN, DUST_MAX)
        dustSet = true
        val musty = dust > MUSTY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (musty) {
            degraded = true
            stats = stats.copy(mustyCount = stats.mustyCount + 1)
        }
        lastMark = when {
            musty -> ReadingscriniolumMark.MUSTY
            clamped -> ReadingscriniolumMark.CLAMPED
            else -> ReadingscriniolumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ScriniolumState {
        shelves = null
        dust = 0
        shelvesSet = false
        dustSet = false
        degraded = false
        reason = null
        stage = ReadingscriniolumStage.Empty
        lastMark = ReadingscriniolumMark.PLAIN
        return publish()
    }

    /** 整洁度：层数/10×0.4 + (100 − 积尘)/100×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun orderOf(): Float {
        val shelvesPart = (shelves ?: 0).toFloat() / 10f * WEIGHT_SHELVES
        val dustPart = (100 - dust).toFloat() / 100f * WEIGHT_DUST
        val raw = min(1f, shelvesPart + dustPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 霉味：积尘严格大于 60（判据④）。 */
    private fun mustyOf(): Boolean = dust > MUSTY_ABOVE

    private fun refreshStage() {
        if (stage == ReadingscriniolumStage.Failed) {
            return
        }
        stage = when {
            !shelvesSet -> ReadingscriniolumStage.Empty
            degraded -> ReadingscriniolumStage.Degraded
            else -> ReadingscriniolumStage.Ready
        }
    }

    private fun reject(): ScriniolumState {
        lastMark = ReadingscriniolumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ScriniolumState {
        val spec = ScriniolumSpec(shelves = shelves ?: 0, dust = dust)
        state = ScriniolumState(spec = spec, order = orderOf(), musty = mustyOf())
        return state
    }
}
