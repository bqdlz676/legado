package io.legado.app.core.host.readingauditorium3

import io.legado.app.core.host.readingauditorium3.Auditorium3Spec
import io.legado.app.core.host.readingauditorium3.Auditorium3State
import io.legado.app.core.host.readingauditorium3.Readingauditorium3Event
import io.legado.app.core.host.readingauditorium3.Readingauditorium3Mark
import io.legado.app.core.host.readingauditorium3.Readingauditorium3Stage
import io.legado.app.core.host.readingauditorium3.ReadingAuditorium3Stats

/**
 * 听众席状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数 / 起坡钳制、
 * 声场感折算与闷塞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tiers 钳到 [2, 14]，越界计 clamped。
 * - ② riseMm 钳到 [300, 1800]，越界计 clamped。
 * - ③ acoustics = min(1, 层数/14×0.45 + 起坡/1800×0.55)，再钳到 [0,1]。
 * - ④ riseMm < 500 时 muffled=true，计 muffled（500 不判）。
 * - ⑤ 同层数 / 起坡重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / muffled）/ Empty（未设层数）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingAuditorium3Host {

    private companion object {
        /** 层数下限（判据①）。 */
        const val TIER_MIN = 2

        /** 层数上限（判据①）。 */
        const val TIER_MAX = 14

        /** 起坡下限（毫米，判据②）。 */
        const val RISE_MIN = 300

        /** 起坡上限（毫米，判据②）。 */
        const val RISE_MAX = 1800

        /** 层数归一基准：14 层时层数项为 1（判据③）。 */
        const val TIER_BASE = 14f

        /** 起坡归一基准：1800 毫米时起坡项为 1（判据③）。 */
        const val RISE_BASE = 1800f

        /** 层数项权重（判据③）。 */
        const val TIER_WEIGHT = 0.45f

        /** 起坡项权重（判据③）。 */
        const val RISE_WEIGHT = 0.55f

        /** 闷塞闸门：起坡严格小于此值判 muffled（判据④）。 */
        const val MUFFLED_BELOW = 500

        /** 声场感下限（判据③）。 */
        const val ACOUSTICS_MIN = 0f

        /** 声场感上限（判据③）。 */
        const val ACOUSTICS_MAX = 1f
    }

    /** 当前听众席快照（不可变，外部只读）；未设层数时规格为区间下限值。 */
    var state: Auditorium3State = Auditorium3State(
        spec = Auditorium3Spec(tiers = TIER_MIN, riseMm = RISE_MIN),
        acoustics = 0f,
        muffled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingauditorium3Stage = Readingauditorium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingauditorium3Mark = Readingauditorium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingAuditorium3Stats = ReadingAuditorium3Stats.Empty
        private set

    /** 当前层数（已钳制）。 */
    private var tiers: Int = TIER_MIN

    /** 当前起坡（已钳制，毫米）。 */
    private var rise: Int = RISE_MIN

    /** 是否已设层数（判据⑥ Empty 口径）。 */
    private var tiersKnown: Boolean = false

    /** 是否已设起坡；未设前不触发闷塞回读，避免空数据误报。 */
    private var riseKnown: Boolean = false

    /** 当前闷塞标记（快照回读）。 */
    private var muffled: Boolean = false

    /** 当前声场感（快照回读）。 */
    private var acoustics: Float = 0f

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawTiers: Int? = null

    /** 上一条原始起坡；用于判据⑤幂等比对。 */
    private var rawRise: Int? = null

    /** 降级置位：发生过 clamped / muffled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingauditorium3Event): Auditorium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingauditorium3Event.SetTiers -> onSetTiers(event.n)
            is Readingauditorium3Event.SetRise -> onSetRise(event.mm)
            Readingauditorium3Event.Reset -> onReset()
        }
    }

    private fun onSetTiers(n: Int): Auditorium3State {
        if (stage == Readingauditorium3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且层数未变才幂等，早退不改状态，避免重复累加钳制 / 闷塞计数。
        val idempotent = rawTiers != null && rawTiers == n && riseKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingauditorium3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TIER_MIN || n > TIER_MAX
        tiers = n.coerceIn(TIER_MIN, TIER_MAX)
        rawTiers = n
        tiersKnown = true

        recomputeAcoustics()
        // 闷塞由起坡决定：起坡未设前不回读，避免首字段刚设置、第二字段仍是默认值时误判。
        val wasMuffled = muffled
        val muffledNow = riseKnown && rise < MUFFLED_BELOW
        muffled = muffledNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingauditorium3Mark.CLAMPED
            }
            muffledNow -> {
                degraded = true
                if (!wasMuffled) {
                    stats = stats.copy(muffledCount = stats.muffledCount + 1)
                }
                lastMark = Readingauditorium3Mark.MUFFLED
            }
            else -> lastMark = Readingauditorium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRise(mm: Int): Auditorium3State {
        if (stage == Readingauditorium3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设层数时起坡上报被拒，快照保持 Empty（起坡先于层数判 rejected）。
        if (!tiersKnown) {
            return reject()
        }

        val idempotent = rawTiers != null && rawRise != null && rawRise == mm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingauditorium3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < RISE_MIN || mm > RISE_MAX
        rise = mm.coerceIn(RISE_MIN, RISE_MAX)
        rawRise = mm
        riseKnown = true

        recomputeAcoustics()
        val wasMuffled = muffled
        val muffledNow = rise < MUFFLED_BELOW
        muffled = muffledNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingauditorium3Mark.CLAMPED
            }
            muffledNow -> {
                degraded = true
                if (!wasMuffled) {
                    stats = stats.copy(muffledCount = stats.muffledCount + 1)
                }
                lastMark = Readingauditorium3Mark.MUFFLED
            }
            else -> lastMark = Readingauditorium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：声场感 = min(1, 层数/14×0.45 + 起坡/1800×0.55)，再钳到 [0, 1]。 */
    private fun recomputeAcoustics() {
        val tierPart = tiers.toFloat() / TIER_BASE * TIER_WEIGHT
        val risePart = rise.toFloat() / RISE_BASE * RISE_WEIGHT
        val rawAcoustics = tierPart + risePart
        acoustics = minOf(ACOUSTICS_MAX, rawAcoustics.coerceIn(ACOUSTICS_MIN, ACOUSTICS_MAX))
    }

    private fun onReset(): Auditorium3State {
        tiers = TIER_MIN
        rise = RISE_MIN
        tiersKnown = false
        riseKnown = false
        muffled = false
        acoustics = 0f
        rawTiers = null
        rawRise = null
        degraded = false
        stage = Readingauditorium3Stage.Empty
        reason = null
        lastMark = Readingauditorium3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingauditorium3Stage.Failed) {
            return
        }
        stage = when {
            !tiersKnown -> Readingauditorium3Stage.Empty
            degraded -> Readingauditorium3Stage.Degraded
            else -> Readingauditorium3Stage.Ready
        }
    }

    private fun reject(): Auditorium3State {
        lastMark = Readingauditorium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = Readingauditorium3Stage.Failed
        lastMark = Readingauditorium3Mark.INVALID
    }

    private fun publish(): Auditorium3State {
        state = Auditorium3State(
            spec = Auditorium3Spec(tiers = tiers, riseMm = rise),
            acoustics = acoustics,
            muffled = muffled,
        )
        return state
    }
}
