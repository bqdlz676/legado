package io.legado.app.core.host.readingcryptoporticus

import io.legado.app.core.host.readingcryptoporticus.CryptoporticusSpec
import io.legado.app.core.host.readingcryptoporticus.CryptoporticusState
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusEvent
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusMark
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusStage
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusStats
import kotlin.math.min

/**
 * 地下廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊长 / 天窗钳制、
 * 阴凉静读折算与潮湿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① corridorLengthM 钳到 [10, 200]，越界计 clamped。
 * - ② skylightCount 钳到 [0, 20]，越界计 clamped。
 * - ③ coolness = min(1, 廊长/200×0.5 + (20−天窗)/20×0.5)，钳到 [0, 1]。
 * - ④ skylightCount < 2 时 damp=true，计 damp。
 * - ⑤ 同长同窗幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / damp）/ Empty（未设廊长）/ Failed。
 */
class ReadingcryptoporticusHost {

    private companion object {
        /** 廊长下限（米，判据①）。 */
        const val LENGTH_MIN = 10

        /** 廊长上限（米，判据①）。 */
        const val LENGTH_MAX = 200

        /** 廊长折算基准：200m 时长项为 1（判据③）。 */
        const val LENGTH_BASE = 200f

        /** 廊长项权重（判据③）。 */
        const val LENGTH_WEIGHT = 0.5f

        /** 天窗数下限（判据②）。 */
        const val SKY_MIN = 0

        /** 天窗数上限（判据②）。 */
        const val SKY_MAX = 20

        /** 天窗折算基准：20 洞时天窗项为 0（判据③）。 */
        const val SKY_BASE = 20f

        /** 天窗项权重（判据③）。 */
        const val SKY_WEIGHT = 0.5f

        /** 阴凉下限（判据③）。 */
        const val COOL_MIN = 0f

        /** 阴凉上限（判据③）。 */
        const val COOL_MAX = 1f

        /** 潮湿闸门：天窗数严格小于 2 才计入潮湿（判据④）。 */
        const val DAMP_GATE = 2
    }

    /** 当前地下廊快照（不可变，外部只读）。 */
    var state: CryptoporticusState = CryptoporticusState(
        spec = CryptoporticusSpec(corridorLengthM = LENGTH_MIN, skylightCount = SKY_MIN),
        coolness = 0f,
        damp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcryptoporticusStage = ReadingcryptoporticusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcryptoporticusMark = ReadingcryptoporticusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcryptoporticusStats = ReadingcryptoporticusStats.Empty
        private set

    /** 当前廊长（已钳制）。 */
    private var length: Int = LENGTH_MIN

    /** 当前天窗数（已钳制）。 */
    private var skylights: Int = SKY_MIN

    /** 是否已设廊长（判据⑥ Empty 口径）。 */
    private var lengthKnown: Boolean = false

    /** 是否已设天窗；未设前不触发潮湿标记，避免空数据误报。 */
    private var skylightsKnown: Boolean = false

    /** 当前潮湿标记（快照回读）。 */
    private var damp: Boolean = false

    /** 当前阴凉静读（快照回读）。 */
    private var coolness: Float = 0f

    /** 上一条原始廊长；用于判据⑤幂等比对。 */
    private var rawLength: Int? = null

    /** 上一条原始天窗数；用于判据⑤幂等比对。 */
    private var rawSkylights: Int? = null

    /** 降级置位：发生过 clamped / damp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcryptoporticusEvent): CryptoporticusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcryptoporticusEvent.SetLength -> onSetLength(event.n)
            is ReadingcryptoporticusEvent.SetSkylights -> onSetSkylights(event.n)
            ReadingcryptoporticusEvent.Reset -> onReset()
        }
    }

    private fun onSetLength(n: Int): CryptoporticusState {
        if (stage == ReadingcryptoporticusStage.Failed) {
            return reject()
        }
        lengthKnown = true

        // 判据⑤：连续同长同窗幂等，早退不改状态，避免重复累加潮湿 / 钳制计数。
        val idempotent = rawLength != null && rawLength == n && rawSkylights != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcryptoporticusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LENGTH_MIN || n > LENGTH_MAX
        length = n.coerceIn(LENGTH_MIN, LENGTH_MAX)
        rawLength = n

        recomputeCoolness()
        // 潮湿由天窗闸门判定：廊长事件只回读快照标记，不重复累计潮湿计数，避免同态双计。
        damp = skylightsKnown && skylights < DAMP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcryptoporticusMark.CLAMPED
            }
            damp -> {
                degraded = true
                stats = stats.copy(dampCount = stats.dampCount + 1)
                lastMark = ReadingcryptoporticusMark.DAMP
            }
            else -> lastMark = ReadingcryptoporticusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSkylights(n: Int): CryptoporticusState {
        if (stage == ReadingcryptoporticusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设廊长时天窗上报被拒，快照保持 Empty。
        if (!lengthKnown) {
            return reject()
        }

        // 判据⑤：连续同窗同长幂等，早退不改状态。
        val idempotent = rawLength != null && rawSkylights != null && rawSkylights == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcryptoporticusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SKY_MIN || n > SKY_MAX
        skylights = n.coerceIn(SKY_MIN, SKY_MAX)
        rawSkylights = n

        recomputeCoolness()
        damp = skylights < DAMP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcryptoporticusMark.CLAMPED
            }
            damp -> {
                degraded = true
                stats = stats.copy(dampCount = stats.dampCount + 1)
                lastMark = ReadingcryptoporticusMark.DAMP
            }
            else -> lastMark = ReadingcryptoporticusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：阴凉 = min(1, 廊长/200×0.5 + (20−天窗)/20×0.5)，再钳到 [0, 1]。 */
    private fun recomputeCoolness() {
        val lengthPart = length.toFloat() / LENGTH_BASE * LENGTH_WEIGHT
        val skyPart = (SKY_BASE - skylights.toFloat()) / SKY_BASE * SKY_WEIGHT
        val rawCoolness = lengthPart + skyPart
        coolness = min(COOL_MAX, rawCoolness.coerceIn(COOL_MIN, COOL_MAX))
    }

    private fun onReset(): CryptoporticusState {
        length = LENGTH_MIN
        skylights = SKY_MIN
        lengthKnown = false
        skylightsKnown = false
        damp = false
        coolness = 0f
        rawLength = null
        rawSkylights = null
        degraded = false
        stage = ReadingcryptoporticusStage.Empty
        reason = null
        lastMark = ReadingcryptoporticusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcryptoporticusStage.Failed) {
            return
        }
        stage = when {
            !lengthKnown -> ReadingcryptoporticusStage.Empty
            degraded -> ReadingcryptoporticusStage.Degraded
            else -> ReadingcryptoporticusStage.Ready
        }
    }

    private fun reject(): CryptoporticusState {
        lastMark = ReadingcryptoporticusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingcryptoporticusStage.Failed
        lastMark = ReadingcryptoporticusMark.INVALID
    }

    private fun publish(): CryptoporticusState {
        state = CryptoporticusState(
            spec = CryptoporticusSpec(corridorLengthM = length, skylightCount = skylights),
            coolness = coolness,
            damp = damp,
        )
        return state
    }
}
