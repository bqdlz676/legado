package io.legado.app.core.host.shelfanthemion3

import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Event
import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Mark
import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Stage
import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Stats
import io.legado.app.core.host.shelfanthemion3.Anthemion3Spec
import io.legado.app.core.host.shelfanthemion3.Anthemion3State

/**
 * 花叶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，瓣数 / 卷度钳制与
 * 僵直判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petals 钳到 [2, 16]，越界计 clamped。
 * - ② curlMm 钳到 [5, 80]，越界计 clamped。
 * - ③ flourish = 瓣数/16×0.6 + 卷度/80×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ curlMm < 15 时 stiff=true，计 stiff（15 不判）。
 * - ⑤ 同瓣数 / 卷度重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / stiff）/ Empty（未设瓣数）/ Failed；卷度先于瓣数被挡回。
 */
class Shelfanthemion3Host {

    private companion object {
        /** 瓣数下限（判据①）。 */
        const val PETAL_MIN = 2

        /** 瓣数上限（判据①）。 */
        const val PETAL_MAX = 16

        /** 卷度下限毫米（判据②）。 */
        const val CURL_MIN = 5

        /** 卷度上限毫米（判据②）。 */
        const val CURL_MAX = 80

        /** 僵直阈值：卷度严格小于此值判 stiff（判据④）。 */
        const val STIFF_BELOW = 15

        /** 瓣数折合繁茂度权重（判据③）。 */
        const val WEIGHT_PETALS = 0.6f

        /** 卷度折合繁茂度权重（判据③）。 */
        const val WEIGHT_CURL = 0.4f

        /** 繁茂度满分（判据③）。 */
        const val SCORE_MAX = 1f
    }

    /** 当前花叶饰快照（不可变，外部只读）；未设瓣数时规格为零值。 */
    var state: Anthemion3State = Anthemion3State(
        spec = Anthemion3Spec(petals = 0, curlMm = 0),
        flourish = 0f,
        stiff = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfanthemion3Stage = Shelfanthemion3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfanthemion3Mark = Shelfanthemion3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfanthemion3Stats = Shelfanthemion3Stats.Empty
        private set

    /** 当前瓣数；null 表示未设瓣数（Empty）。 */
    private var petals: Int? = null

    /** 当前卷度毫米（判据②）。 */
    private var curl: Int = 0

    /** 是否已设过瓣数；未设落 Empty（判据⑥）。 */
    private var petalsSet: Boolean = false

    /** 卷度是否已设过；用于区分首次下发与同值幂等。 */
    private var curlSet: Boolean = false

    /** 降级置位：发生过 clamped / stiff 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfanthemion3Event): Anthemion3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfanthemion3Event.SetPetals -> onSetPetals(event.n)
            is Shelfanthemion3Event.SetCurl -> onSetCurl(event.mm)
            is Shelfanthemion3Event.Reset -> onReset()
        }
    }

    private fun onSetPetals(raw: Int): Anthemion3State {
        if (stage == Shelfanthemion3Stage.Failed) {
            return reject()
        }
        val stored = petals
        if (petalsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfanthemion3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PETAL_MIN || raw > PETAL_MAX
        petals = raw.coerceIn(PETAL_MIN, PETAL_MAX)
        petalsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfanthemion3Mark.CLAMPED else Shelfanthemion3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCurl(raw: Int): Anthemion3State {
        if (stage == Shelfanthemion3Stage.Failed) {
            return reject()
        }
        // 判据⑥：卷度先于瓣数被挡回——未设瓣数态下的卷度动作落 rejected。
        if (!petalsSet) {
            return reject()
        }
        if (curlSet && raw == curl) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfanthemion3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CURL_MIN || raw > CURL_MAX
        curl = raw.coerceIn(CURL_MIN, CURL_MAX)
        curlSet = true
        val stiff = curl < STIFF_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (stiff) {
            degraded = true
            stats = stats.copy(stiffCount = stats.stiffCount + 1)
        }
        lastMark = when {
            stiff -> Shelfanthemion3Mark.STIFF
            clamped -> Shelfanthemion3Mark.CLAMPED
            else -> Shelfanthemion3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Anthemion3State {
        petals = null
        curl = 0
        petalsSet = false
        curlSet = false
        degraded = false
        reason = null
        stage = Shelfanthemion3Stage.Empty
        lastMark = Shelfanthemion3Mark.PLAIN
        return publish()
    }

    /** 繁茂度：瓣数/16×0.6 + 卷度/80×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun flourishOf(): Float {
        val storedPetals = petals ?: 0
        val petalsPart = storedPetals / PETAL_MAX.toFloat() * WEIGHT_PETALS
        val curlPart = curl.toFloat() / CURL_MAX.toFloat() * WEIGHT_CURL
        val raw = minOf(SCORE_MAX, petalsPart + curlPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 僵直：卷度严格小于 15（判据④）。 */
    private fun stiffOf(): Boolean = curl < STIFF_BELOW

    private fun refreshStage() {
        if (stage == Shelfanthemion3Stage.Failed) {
            return
        }
        stage = when {
            !petalsSet -> Shelfanthemion3Stage.Empty
            degraded -> Shelfanthemion3Stage.Degraded
            else -> Shelfanthemion3Stage.Ready
        }
    }

    private fun reject(): Anthemion3State {
        lastMark = Shelfanthemion3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfanthemion3Stage.Failed
        lastMark = Shelfanthemion3Mark.INVALID
    }

    private fun publish(): Anthemion3State {
        val spec = Anthemion3Spec(petals = petals ?: 0, curlMm = curl)
        state = Anthemion3State(
            spec = spec,
            flourish = flourishOf(),
            stiff = stiffOf(),
        )
        return state
    }
}
