package io.legado.app.core.host.shelfechinus

import io.legado.app.core.host.shelfechinus.EchinusSpec
import io.legado.app.core.host.shelfechinus.EchinusState
import io.legado.app.core.host.shelfechinus.ShelfechinusEvent
import io.legado.app.core.host.shelfechinus.ShelfechinusMark
import io.legado.app.core.host.shelfechinus.ShelfechinusStage
import io.legado.app.core.host.shelfechinus.ShelfechinusStats
import kotlin.math.min

/**
 * 卵形垫托状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，瓣数 / 鼓凸比钳制、
 * 承压过渡折算与开裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petalCount 钳到 [4, 48]，越界计 clamped。
 * - ② bulgeRatio 钳到 [0.05, 1.5]，越界计 clamped。
 * - ③ bearing = min(1, 瓣数/48×0.4 + (1.5-鼓凸比)/1.45×0.6)，钳到 [0, 1]。
 * - ④ petalCount > 24 时 cracked=true，计 cracked。
 * - ⑤ 同瓣同凸幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cracked）/ Empty（未设瓣数）/ Failed。
 */
class ShelfechinusHost {

    private companion object {
        /** 瓣数下限（判据①）。 */
        const val PETAL_MIN = 4

        /** 瓣数上限（判据①）。 */
        const val PETAL_MAX = 48

        /** 瓣数折算基准：48 瓣时瓣数项为 1（判据③）。 */
        const val PETAL_BASE = 48f

        /** 瓣数项权重（判据③）。 */
        const val PETAL_WEIGHT = 0.4f

        /** 鼓凸比下限（判据②）。 */
        const val BULGE_MIN = 0.05f

        /** 鼓凸比上限（判据②）。 */
        const val BULGE_MAX = 1.5f

        /** 鼓凸比跨距：上限减下限，用于鼓凸项归一（判据③）。 */
        const val BULGE_SPAN = 1.45f

        /** 鼓凸项权重（判据③）。 */
        const val BULGE_WEIGHT = 0.6f

        /** 承压过渡下限（判据③）。 */
        const val BEAR_MIN = 0f

        /** 承压过渡上限（判据③）。 */
        const val BEAR_MAX = 1f

        /** 开裂闸门：瓣数严格大于 24 才计入（判据④）。 */
        const val CRACK_GATE = 24
    }

    /** 当前垫托快照（不可变，外部只读）。 */
    var state: EchinusState = EchinusState(
        spec = EchinusSpec(petalCount = PETAL_MIN, bulgeRatio = BULGE_MIN),
        bearing = 0f,
        cracked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfechinusStage = ShelfechinusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfechinusMark = ShelfechinusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfechinusStats = ShelfechinusStats.Empty
        private set

    /** 当前瓣数（已钳制）。 */
    private var petals: Int = PETAL_MIN

    /** 当前鼓凸比（已钳制）。 */
    private var bulge: Float = BULGE_MIN

    /** 是否已设瓣数（判据⑥ Empty 口径）。 */
    private var petalsKnown: Boolean = false

    /** 是否已设鼓凸比；未设前不触发开裂回读，避免空数据误报。 */
    private var bulgeKnown: Boolean = false

    /** 当前开裂标记（快照回读）。 */
    private var cracked: Boolean = false

    /** 当前承压过渡度（快照回读）。 */
    private var bearing: Float = 0f

    /** 上一条原始瓣数；用于判据⑤幂等比对。 */
    private var rawPetals: Int? = null

    /** 上一条原始鼓凸比；用于判据⑤幂等比对。 */
    private var rawBulge: Float? = null

    /** 降级置位：发生过 clamped / cracked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfechinusEvent): EchinusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfechinusEvent.SetPetals -> onSetPetals(event.n)
            is ShelfechinusEvent.SetBulge -> onSetBulge(event.v)
            ShelfechinusEvent.Reset -> onReset()
        }
    }

    private fun onSetPetals(n: Int): EchinusState {
        if (stage == ShelfechinusStage.Failed) {
            return reject()
        }
        petalsKnown = true

        // 判据⑤：连续同瓣同凸幂等，早退不改状态，避免重复累加开裂 / 钳制计数。
        val idempotent = rawPetals != null && rawPetals == n && rawBulge != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfechinusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PETAL_MIN || n > PETAL_MAX
        petals = n.coerceIn(PETAL_MIN, PETAL_MAX)
        rawPetals = n

        recomputeBearing()
        // 开裂由瓣数闸门判定：鼓凸事件回读本标记，不重复累计开裂计数，避免同态双计。
        cracked = petals > CRACK_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfechinusMark.CLAMPED
            }
            cracked -> {
                degraded = true
                stats = stats.copy(crackedCount = stats.crackedCount + 1)
                lastMark = ShelfechinusMark.CRACKED
            }
            else -> lastMark = ShelfechinusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBulge(v: Float): EchinusState {
        if (stage == ShelfechinusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设瓣数时鼓凸比上报被拒，快照保持 Empty。
        if (!petalsKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("鼓凸比非有限值：$v")
            return state
        }
        bulgeKnown = true

        // 判据⑤：连续同凸同瓣幂等，早退不改状态。
        val idempotent = rawPetals != null && rawBulge != null && rawBulge == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfechinusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BULGE_MIN || v > BULGE_MAX
        bulge = v.coerceIn(BULGE_MIN, BULGE_MAX)
        rawBulge = v

        recomputeBearing()
        cracked = petals > CRACK_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfechinusMark.CLAMPED
            }
            cracked -> {
                degraded = true
                stats = stats.copy(crackedCount = stats.crackedCount + 1)
                lastMark = ShelfechinusMark.CRACKED
            }
            else -> lastMark = ShelfechinusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：承压过渡 = min(1, 瓣数/48×0.4 + (1.5-鼓凸比)/1.45×0.6)，再钳到 [0, 1]。 */
    private fun recomputeBearing() {
        val petalPart = petals.toFloat() / PETAL_BASE * PETAL_WEIGHT
        val bulgePart = (BULGE_MAX - bulge) / BULGE_SPAN * BULGE_WEIGHT
        val rawBearing = petalPart + bulgePart
        bearing = min(BEAR_MAX, rawBearing.coerceIn(BEAR_MIN, BEAR_MAX))
    }

    private fun onReset(): EchinusState {
        petals = PETAL_MIN
        bulge = BULGE_MIN
        petalsKnown = false
        bulgeKnown = false
        cracked = false
        bearing = 0f
        rawPetals = null
        rawBulge = null
        degraded = false
        stage = ShelfechinusStage.Empty
        reason = null
        lastMark = ShelfechinusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfechinusStage.Failed) {
            return
        }
        stage = when {
            !petalsKnown -> ShelfechinusStage.Empty
            degraded -> ShelfechinusStage.Degraded
            else -> ShelfechinusStage.Ready
        }
    }

    private fun reject(): EchinusState {
        lastMark = ShelfechinusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfechinusStage.Failed
        lastMark = ShelfechinusMark.INVALID
    }

    private fun publish(): EchinusState {
        state = EchinusState(
            spec = EchinusSpec(petalCount = petals, bulgeRatio = bulge),
            bearing = bearing,
            cracked = cracked,
        )
        return state
    }
}
