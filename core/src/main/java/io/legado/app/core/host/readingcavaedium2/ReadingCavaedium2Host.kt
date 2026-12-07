package io.legado.app.core.host.readingcavaedium2

import io.legado.app.core.host.readingcavaedium2.Cavaedium2Spec
import io.legado.app.core.host.readingcavaedium2.Cavaedium2State
import io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Mark
import io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Stage
import io.legado.app.core.host.readingcavaedium2.Readingcavaedium2Event
import io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Stats

/**
 * 中庭（cavaedium2）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，天井数 / 屋面宽钳制与渗漏判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① impluvia 钳到 [1, 6]，越界计 clamped。
 * - ② roofMm 钳到 [2000, 8000]，越界计 clamped。
 * - ③ atrium = min(1, 天井数/6×0.4 + 屋面宽/8000×0.6)，钳到 [0,1]。
 * - ④ roofMm 严格小于 3000 时 leaky=true，计 leaky（3000 不判）。
 * - ⑤ 同一 (impluvia, roofMm) 幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（有 clamped / leaky）/ Empty（未设天井）/ Failed。
 * - ⑦ 未设天井时屋面宽动作被拒，计 rejected。
 */
class ReadingCavaedium2Host {

    private companion object {
        /** 天井数下限（判据①）。 */
        const val IMPLUVIA_MIN = 1

        /** 天井数上限（判据①）。 */
        const val IMPLUVIA_MAX = 6

        /** 屋面宽下限（判据②）。 */
        const val ROOF_MIN = 2000

        /** 屋面宽上限（判据②）。 */
        const val ROOF_MAX = 8000

        /** 渗漏阈值：屋面宽严格小于此值判 leaky（判据④）。 */
        const val LEAKY_BELOW = 3000

        /** 天井数折合中庭感权重（判据③）。 */
        const val WEIGHT_IMPLUVIA = 0.4f

        /** 屋面宽折合中庭感权重（判据③）。 */
        const val WEIGHT_ROOF = 0.6f

        /** 天井数归一满量程（判据③）。 */
        const val IMPLUVIA_FULL = 6f

        /** 屋面宽归一满量程（判据③）。 */
        const val ROOF_FULL = 8000f
    }

    /** 当前中庭快照（不可变，外部只读）；未设天井时规格为零值。 */
    var state: Cavaedium2State = Cavaedium2State(
        spec = Cavaedium2Spec(impluvia = 0, roofMm = 0),
        atrium = 0f,
        leaky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingCavaedium2Stage = ReadingCavaedium2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingCavaedium2Mark = ReadingCavaedium2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingCavaedium2Stats = ReadingCavaedium2Stats.Empty
        private set

    /** 当前天井数；null 表示未设天井（Empty）。 */
    private var impluvia: Int? = null

    /** 当前归一后的屋面宽 mm（判据②）。 */
    private var roof: Int = ROOF_MIN

    /** 屋面宽是否已设过；用于渗漏守卫与首次下发区分。 */
    private var roofSet: Boolean = false

    /** 降级置位：发生过 clamped / leaky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingcavaedium2Event): Cavaedium2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingcavaedium2Event.SetImpluvia -> onSetImpluvia(event.n)
            is Readingcavaedium2Event.SetRoof -> onSetRoof(event.mm)
            Readingcavaedium2Event.Reset -> onReset()
        }
    }

    private fun onSetImpluvia(raw: Int): Cavaedium2State {
        if (stage == ReadingCavaedium2Stage.Failed) {
            return reject()
        }
        val stored = impluvia
        val clamped = raw < IMPLUVIA_MIN || raw > IMPLUVIA_MAX
        val impluviaClamped = raw.coerceIn(IMPLUVIA_MIN, IMPLUVIA_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stored != null && impluviaClamped == stored && roof == this.roof) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingCavaedium2Mark.IDEMPOTENT
            return publish()
        }

        impluvia = impluviaClamped
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 渗漏只由屋面宽决定，天井数 setter 不触发 leaky 计数与 LEAKY 标记（W586 守卫口径）。
        lastMark = if (clamped) ReadingCavaedium2Mark.CLAMPED else ReadingCavaedium2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRoof(raw: Int): Cavaedium2State {
        if (stage == ReadingCavaedium2Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设天井时屋面宽动作被拒，快照保持空态。
        if (impluvia == null) {
            return reject()
        }

        val clamped = raw < ROOF_MIN || raw > ROOF_MAX
        val roofClamped = raw.coerceIn(ROOF_MIN, ROOF_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (roofSet && roofClamped == roof && impluvia == this.impluvia) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingCavaedium2Mark.IDEMPOTENT
            return publish()
        }

        roof = roofClamped
        roofSet = true
        val leaky = leakyOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (leaky) {
            degraded = true
            stats = stats.copy(leakyCount = stats.leakyCount + 1)
        }
        lastMark = when {
            leaky -> ReadingCavaedium2Mark.LEAKY
            clamped -> ReadingCavaedium2Mark.CLAMPED
            else -> ReadingCavaedium2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 中庭感：天井数/6×0.4 + 屋面宽/8000×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun atriumOf(): Float {
        val impluviaPart = (impluvia ?: 0).toFloat() / IMPLUVIA_FULL * WEIGHT_IMPLUVIA
        val roofPart = roof.toFloat() / ROOF_FULL * WEIGHT_ROOF
        val raw = minOf(1f, impluviaPart + roofPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 渗漏：屋面宽严格小于 3000；屋面宽未设过守卫为 false（判据④）。 */
    private fun leakyOf(): Boolean = roofSet && roof < LEAKY_BELOW

    private fun onReset(): Cavaedium2State {
        impluvia = null
        roof = ROOF_MIN
        roofSet = false
        degraded = false
        stage = ReadingCavaedium2Stage.Empty
        reason = null
        lastMark = ReadingCavaedium2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingCavaedium2Stage.Failed) {
            return
        }
        stage = when {
            impluvia == null -> ReadingCavaedium2Stage.Empty
            degraded -> ReadingCavaedium2Stage.Degraded
            else -> ReadingCavaedium2Stage.Ready
        }
    }

    private fun reject(): Cavaedium2State {
        lastMark = ReadingCavaedium2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingCavaedium2Stage.Failed
        lastMark = ReadingCavaedium2Mark.INVALID
    }

    private fun publish(): Cavaedium2State {
        state = Cavaedium2State(
            spec = Cavaedium2Spec(impluvia = impluvia ?: 0, roofMm = roof),
            atrium = atriumOf(),
            leaky = leakyOf(),
        )
        return state
    }
}
