package io.legado.app.core.host.readingpergola

import io.legado.app.core.host.readingpergola.PergolaSpec
import io.legado.app.core.host.readingpergola.PergolaState
import io.legado.app.core.host.readingpergola.ReadingpergolaEvent
import io.legado.app.core.host.readingpergola.ReadingpergolaMark
import io.legado.app.core.host.readingpergola.ReadingpergolaStage
import io.legado.app.core.host.readingpergola.ReadingpergolaStats

/**
 * 庭院阅读藤架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架高 / 藤蔓钳制
 * 与过暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pergolaHeightDp 钳到 [220, 500]，越界计 clamped。
 * - ② vineCover 钳到 [0, 1]，越界计 clamped。
 * - ③ shade = min(1, 藤蔓 × (1 − (架高−220)/280 × 0.3))，钳到 [0, 1]。
 * - ④ shade > 0.85 时 tooDark=true，计 tooDark。
 * - ⑤ 同 height+vine 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / tooDark）/ Empty（未设架高）/ Failed。
 */
class ReadingpergolaHost {

    private companion object {
        /** 架高下限（判据①）。 */
        const val HEIGHT_MIN = 220f

        /** 架高上限（判据①）。 */
        const val HEIGHT_MAX = 500f

        /** 藤蔓下限（判据②）。 */
        const val VINE_MIN = 0f

        /** 藤蔓上限（判据②）。 */
        const val VINE_MAX = 1f

        /** 过暗遮阴度阈值（判据④）：严格大于才过暗。 */
        const val DARK_SHADE = 0.85f
    }

    /** 当前藤架快照（不可变，外部只读）。 */
    var state: PergolaState = PergolaState(
        spec = PergolaSpec(pergolaHeightDp = HEIGHT_MIN, vineCover = VINE_MIN),
        shade = 0f,
        tooDark = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpergolaStage = ReadingpergolaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpergolaMark = ReadingpergolaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpergolaStats = ReadingpergolaStats.Empty
        private set

    /** 架高是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasHeight: Boolean = false

    /** 当前架高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前藤蔓覆盖度（钳制后）。 */
    private var vine: Float = VINE_MIN

    /** 当前过暗标记（快照回读；记忆前值供边沿收口，避免同态二次累计）。 */
    private var tooDark: Boolean = false

    /** 上一条原始架高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 上一条原始藤蔓；用于判据⑤幂等比对。 */
    private var lastRawVine: Float? = null

    /** 降级置位：发生过 clamped / tooDark 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpergolaEvent): PergolaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpergolaEvent.SetHeight -> onSetHeight(event.h)
            is ReadingpergolaEvent.SetVine -> onSetVine(event.v)
            ReadingpergolaEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): PergolaState {
        if (stage == ReadingpergolaStage.Failed) {
            return reject()
        }
        if (!h.isFinite()) {
            return fail("架高非有限值：$h")
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        hasHeight = true
        val idempotent = lastRawHeight != null && lastRawVine != null &&
            lastRawHeight == h && lastRawVine == vine
        lastRawHeight = h
        lastRawVine = vine

        val wasTooDark = tooDark
        tooDark = computeShade() > DARK_SHADE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpergolaMark.CLAMPED
            }
            tooDark && !wasTooDark -> {
                degraded = true
                stats = stats.copy(tooDarkCount = stats.tooDarkCount + 1)
                lastMark = ReadingpergolaMark.TOODARK
            }
            tooDark -> {
                degraded = true
                lastMark = ReadingpergolaMark.TOODARK
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingpergolaMark.IDEMPOTENT
            }
            else -> lastMark = ReadingpergolaMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetVine(v: Float): PergolaState {
        if (stage == ReadingpergolaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设架高时藤蔓动作被拒，快照保持空态。
        if (!hasHeight) {
            return reject()
        }
        if (!v.isFinite()) {
            return fail("藤蔓非有限值：$v")
        }

        val clamped = v < VINE_MIN || v > VINE_MAX
        vine = v.coerceIn(VINE_MIN, VINE_MAX)
        val idempotent = lastRawHeight != null && lastRawVine != null &&
            lastRawHeight == height && lastRawVine == v
        lastRawHeight = height
        lastRawVine = v

        val wasTooDark = tooDark
        tooDark = computeShade() > DARK_SHADE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpergolaMark.CLAMPED
            }
            tooDark && !wasTooDark -> {
                degraded = true
                stats = stats.copy(tooDarkCount = stats.tooDarkCount + 1)
                lastMark = ReadingpergolaMark.TOODARK
            }
            tooDark -> {
                degraded = true
                lastMark = ReadingpergolaMark.TOODARK
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingpergolaMark.IDEMPOTENT
            }
            else -> lastMark = ReadingpergolaMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): PergolaState {
        height = HEIGHT_MIN
        vine = VINE_MIN
        hasHeight = false
        tooDark = false
        lastRawHeight = null
        lastRawVine = null
        degraded = false
        stage = ReadingpergolaStage.Empty
        reason = null
        lastMark = ReadingpergolaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingpergolaStage.Failed) {
            return
        }
        stage = when {
            !hasHeight -> ReadingpergolaStage.Empty
            degraded -> ReadingpergolaStage.Degraded
            else -> ReadingpergolaStage.Ready
        }
    }

    private fun reject(): PergolaState {
        lastMark = ReadingpergolaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): PergolaState {
        stage = ReadingpergolaStage.Failed
        reason = message
        lastMark = ReadingpergolaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PergolaState {
        val shade = computeShade()
        state = PergolaState(
            spec = PergolaSpec(pergolaHeightDp = height, vineCover = vine),
            shade = shade,
            tooDark = tooDark,
        )
        return state
    }

    /** 遮阴度 = 藤蔓 × (1 − (架高−220)/280 × 0.3)，钳到 [0, 1]（判据③）。 */
    private fun computeShade(): Float {
        val raw = vine * (1f - ((height - HEIGHT_MIN) / 280f) * 0.3f)
        return raw.coerceIn(0f, 1f)
    }
}
