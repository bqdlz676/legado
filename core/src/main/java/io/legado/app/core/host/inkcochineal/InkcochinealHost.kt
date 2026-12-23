package io.legado.app.core.host.inkcochineal

import io.legado.app.core.host.inkcochineal.CochinealSpec
import io.legado.app.core.host.inkcochineal.CochinealState
import io.legado.app.core.host.inkcochineal.InkcochinealEvent
import io.legado.app.core.host.inkcochineal.InkcochinealMark
import io.legado.app.core.host.inkcochineal.InkcochinealStage
import io.legado.app.core.host.inkcochineal.InkcochinealStats
import kotlin.math.min

/**
 * 胭脂虫墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，虫胶 / 明矾钳制、
 * 红艳度折算与沉淀判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lacRatio 钳到 [0, 1]，越界计 clamped。
 * - ② alumRatio 钳到 [0, 0.6]，越界计 clamped。
 * - ③ vividness = min(1, 虫胶×0.7 + 明矾/0.6×0.3)，钳到 [0, 1]。
 * - ④ alumRatio > 0.35f 时 precipitated=true，计 precipitated。
 * - ⑤ 同虫胶同明矾幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / precipitated）/ Empty（未设虫胶）/ Failed。
 */
class InkcochinealHost {

    private companion object {
        /** 虫胶下限（比值，判据①）。 */
        const val LAC_MIN = 0f

        /** 虫胶上限（比值，判据①）。 */
        const val LAC_MAX = 1f

        /** 虫胶项权重（判据③）。 */
        const val LAC_WEIGHT = 0.7f

        /** 明矾下限（比值，判据②）。 */
        const val ALUM_MIN = 0f

        /** 明矾上限（比值，判据②）。 */
        const val ALUM_MAX = 0.6f

        /** 明矾折算基准：0.6 时明矾项为 1（判据③）。 */
        const val ALUM_BASE = 0.6f

        /** 明矾项权重（判据③）。 */
        const val ALUM_WEIGHT = 0.3f

        /** 红艳度下限（判据③）。 */
        const val VIVID_MIN = 0f

        /** 红艳度上限（判据③）。 */
        const val VIVID_MAX = 1f

        /** 沉淀闸门：明矾比例严格大于 0.35 才计入沉淀（判据④）。 */
        const val PRECIP_GATE = 0.35f
    }

    /** 当前墨色快照（不可变，外部只读）。 */
    var state: CochinealState = CochinealState(
        spec = CochinealSpec(lacRatio = LAC_MIN, alumRatio = ALUM_MIN),
        vividness = 0f,
        precipitated = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcochinealStage = InkcochinealStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcochinealMark = InkcochinealMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcochinealStats = InkcochinealStats.Empty
        private set

    /** 当前虫胶（已钳制）。 */
    private var lac: Float = LAC_MIN

    /** 当前明矾（已钳制）。 */
    private var alum: Float = ALUM_MIN

    /** 是否已设虫胶（判据⑥ Empty 口径）。 */
    private var lacKnown: Boolean = false

    /** 当前沉淀标记（快照回读）。 */
    private var precipitated: Boolean = false

    /** 当前红艳度（快照回读）。 */
    private var vividness: Float = 0f

    /** 上一条原始虫胶；用于判据⑤幂等比对。 */
    private var rawLac: Float? = null

    /** 上一条原始明矾；用于判据⑤幂等比对。 */
    private var rawAlum: Float? = null

    /** 降级置位：发生过 clamped / precipitated 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcochinealEvent): CochinealState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcochinealEvent.SetLac -> onSetLac(event.v)
            is InkcochinealEvent.SetAlum -> onSetAlum(event.v)
            InkcochinealEvent.Reset -> onReset()
        }
    }

    private fun onSetLac(v: Float): CochinealState {
        if (stage == InkcochinealStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("虫胶非有限值：$v")
            return state
        }
        lacKnown = true

        // 判据⑤：连续同虫胶同明矾幂等，早退不改状态，避免重复累加沉淀 / 钳制计数。
        val idempotent = rawLac != null && rawLac == v && rawAlum != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcochinealMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < LAC_MIN || v > LAC_MAX
        lac = v.coerceIn(LAC_MIN, LAC_MAX)
        rawLac = v

        recomputeVividness()
        // 沉淀由明矾闸门判定：虫胶事件只回读快照标记，不重复累计沉淀计数，避免同态双计。
        precipitated = alum > PRECIP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcochinealMark.CLAMPED
            }
            precipitated -> {
                degraded = true
                stats = stats.copy(precipitatedCount = stats.precipitatedCount + 1)
                lastMark = InkcochinealMark.PRECIPITATED
            }
            else -> lastMark = InkcochinealMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlum(v: Float): CochinealState {
        if (stage == InkcochinealStage.Failed) {
            return reject()
        }
        // 判据⑥：未设虫胶时明矾上报被拒，快照保持 Empty。
        if (!lacKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("明矾非有限值：$v")
            return state
        }

        // 判据⑤：连续同明矾同虫胶幂等，早退不改状态。
        val idempotent = rawLac != null && rawAlum != null && rawAlum == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcochinealMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < ALUM_MIN || v > ALUM_MAX
        alum = v.coerceIn(ALUM_MIN, ALUM_MAX)
        rawAlum = v

        recomputeVividness()
        precipitated = alum > PRECIP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcochinealMark.CLAMPED
            }
            precipitated -> {
                degraded = true
                stats = stats.copy(precipitatedCount = stats.precipitatedCount + 1)
                lastMark = InkcochinealMark.PRECIPITATED
            }
            else -> lastMark = InkcochinealMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：红艳度 = min(1, 虫胶×0.7 + 明矾/0.6×0.3)，再钳到 [0, 1]。 */
    private fun recomputeVividness() {
        val lacPart = lac * LAC_WEIGHT
        val alumPart = alum / ALUM_BASE * ALUM_WEIGHT
        val rawVivid = lacPart + alumPart
        vividness = min(VIVID_MAX, rawVivid.coerceIn(VIVID_MIN, VIVID_MAX))
    }

    private fun onReset(): CochinealState {
        lac = LAC_MIN
        alum = ALUM_MIN
        lacKnown = false
        precipitated = false
        vividness = 0f
        rawLac = null
        rawAlum = null
        degraded = false
        stage = InkcochinealStage.Empty
        reason = null
        lastMark = InkcochinealMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcochinealStage.Failed) {
            return
        }
        stage = when {
            !lacKnown -> InkcochinealStage.Empty
            degraded -> InkcochinealStage.Degraded
            else -> InkcochinealStage.Ready
        }
    }

    private fun reject(): CochinealState {
        lastMark = InkcochinealMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkcochinealStage.Failed
        lastMark = InkcochinealMark.INVALID
    }

    private fun publish(): CochinealState {
        state = CochinealState(
            spec = CochinealSpec(lacRatio = lac, alumRatio = alum),
            vividness = vividness,
            precipitated = precipitated,
        )
        return state
    }
}
