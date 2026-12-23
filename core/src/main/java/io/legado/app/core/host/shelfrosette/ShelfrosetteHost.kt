package io.legado.app.core.host.shelfrosette

import io.legado.app.core.host.shelfrosette.RosetteSpec
import io.legado.app.core.host.shelfrosette.RosetteState
import io.legado.app.core.host.shelfrosette.ShelfrosetteEvent
import io.legado.app.core.host.shelfrosette.ShelfrosetteMark
import io.legado.app.core.host.shelfrosette.ShelfrosetteStage
import io.legado.app.core.host.shelfrosette.ShelfrosetteStats
import kotlin.math.min

/**
 * 圆花饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，花瓣 / 凸起钳制、
 * 饱满折算与失圆判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petalCount 钳到 [4, 24]，越界计 clamped。
 * - ② bossHeightMm 钳到 [0, 30]，越界计 clamped。
 * - ③ fullness = min(1, 瓣/24×0.5 + 凸/30×0.5)，钳到 [0, 1]。
 * - ④ 花瓣数为奇数时 offRound=true，计 offRound。
 * - ⑤ 同瓣同凸幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / offRound）/ Empty（未设花瓣）/ Failed。
 */
class ShelfrosetteHost {

    private companion object {
        /** 花瓣数下限（判据①）。 */
        const val PETAL_MIN = 4

        /** 花瓣数上限（判据①）。 */
        const val PETAL_MAX = 24

        /** 花瓣折算基准：24 瓣时花瓣项为 1（判据③）。 */
        const val PETAL_BASE = 24f

        /** 花瓣项权重（判据③）。 */
        const val PETAL_WEIGHT = 0.5f

        /** 凸起高度下限（判据②）。 */
        const val BOSS_MIN = 0f

        /** 凸起高度上限（判据②）。 */
        const val BOSS_MAX = 30f

        /** 凸起折算基准：30 毫米时凸起项为 1（判据③）。 */
        const val BOSS_BASE = 30f

        /** 凸起项权重（判据③）。 */
        const val BOSS_WEIGHT = 0.5f

        /** 饱满归一下限（判据③）。 */
        const val FULL_MIN = 0f

        /** 饱满归一上限（判据③）。 */
        const val FULL_MAX = 1f
    }

    /** 当前圆花饰快照（不可变，外部只读）。 */
    var state: RosetteState = RosetteState(
        spec = RosetteSpec(petalCount = PETAL_MIN, bossHeightMm = BOSS_MIN),
        fullness = 0f,
        offRound = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfrosetteStage = ShelfrosetteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfrosetteMark = ShelfrosetteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfrosetteStats = ShelfrosetteStats.Empty
        private set

    /** 当前花瓣数（已钳制）。 */
    private var petals: Int = PETAL_MIN

    /** 当前凸起高度（已钳制）。 */
    private var boss: Float = BOSS_MIN

    /** 是否已设花瓣（判据⑥ Empty 口径）。 */
    private var petalsKnown: Boolean = false

    /** 是否已设凸起；未设前不触发失圆标记，避免空数据误报。 */
    private var bossKnown: Boolean = false

    /** 当前失圆标记（快照回读）。 */
    private var offRound: Boolean = false

    /** 当前花饰饱满度（快照回读）。 */
    private var fullness: Float = 0f

    /** 上一条原始花瓣数；用于判据⑤幂等比对。 */
    private var rawPetals: Int? = null

    /** 上一条原始凸起高度；用于判据⑤幂等比对。 */
    private var rawBoss: Float? = null

    /** 降级置位：发生过 clamped / offRound 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfrosetteEvent): RosetteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfrosetteEvent.SetPetals -> onSetPetals(event.n)
            is ShelfrosetteEvent.SetBoss -> onSetBoss(event.v)
            ShelfrosetteEvent.Reset -> onReset()
        }
    }

    private fun onSetPetals(n: Int): RosetteState {
        if (stage == ShelfrosetteStage.Failed) {
            return reject()
        }
        petalsKnown = true

        // 判据⑤：连续同瓣同凸幂等，早退不改状态，避免重复累加失圆 / 钳制计数。
        val idempotent = rawPetals != null && rawPetals == n && rawBoss != null && rawBoss == boss
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfrosetteMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PETAL_MIN || n > PETAL_MAX
        petals = n.coerceIn(PETAL_MIN, PETAL_MAX)
        rawPetals = n
        rawBoss = boss

        recomputeFullness()
        // 失圆由花瓣闸门判定；凸起事件只回读快照标记，不重复累计失圆计数，避免同态双计。
        offRound = petals % 2 != 0
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfrosetteMark.CLAMPED
            }
            offRound -> {
                degraded = true
                stats = stats.copy(offRoundCount = stats.offRoundCount + 1)
                lastMark = ShelfrosetteMark.OFF_ROUND
            }
            else -> lastMark = ShelfrosetteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBoss(v: Float): RosetteState {
        if (stage == ShelfrosetteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设花瓣时凸起上报被拒，快照保持 Empty。
        if (!petalsKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("凸起高度非有限值：$v")
            return state
        }
        bossKnown = true

        // 判据⑤：连续同凸同瓣幂等，早退不改状态。
        val idempotent = rawPetals != null && rawBoss != null && rawBoss == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfrosetteMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BOSS_MIN || v > BOSS_MAX
        boss = v.coerceIn(BOSS_MIN, BOSS_MAX)
        rawBoss = v

        recomputeFullness()
        offRound = petalsKnown && petals % 2 != 0
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfrosetteMark.CLAMPED
        } else {
            lastMark = ShelfrosetteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：饱满 = min(1, 瓣/24×0.5 + 凸/30×0.5)，再钳到 [0, 1]。 */
    private fun recomputeFullness() {
        val petalPart = petals.toFloat() / PETAL_BASE * PETAL_WEIGHT
        val bossPart = boss / BOSS_BASE * BOSS_WEIGHT
        val rawFullness = petalPart + bossPart
        fullness = min(FULL_MAX, rawFullness.coerceIn(FULL_MIN, FULL_MAX))
    }

    private fun onReset(): RosetteState {
        petals = PETAL_MIN
        boss = BOSS_MIN
        petalsKnown = false
        bossKnown = false
        offRound = false
        fullness = 0f
        rawPetals = null
        rawBoss = null
        degraded = false
        stage = ShelfrosetteStage.Empty
        reason = null
        lastMark = ShelfrosetteMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfrosetteStage.Failed) {
            return
        }
        stage = when {
            !petalsKnown -> ShelfrosetteStage.Empty
            degraded -> ShelfrosetteStage.Degraded
            else -> ShelfrosetteStage.Ready
        }
    }

    private fun reject(): RosetteState {
        lastMark = ShelfrosetteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfrosetteStage.Failed
        lastMark = ShelfrosetteMark.INVALID
    }

    private fun publish(): RosetteState {
        state = RosetteState(
            spec = RosetteSpec(petalCount = petals, bossHeightMm = boss),
            fullness = fullness,
            offRound = offRound,
        )
        return state
    }
}
