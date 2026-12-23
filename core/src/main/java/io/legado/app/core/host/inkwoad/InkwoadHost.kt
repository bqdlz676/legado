package io.legado.app.core.host.inkwoad

import kotlin.math.min

/**
 * 菘蓝墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，天数 / 石灰钳制、
 * 靛蓝深度折算与发绿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① fermentDays 钳到 [1, 30]，越界计 clamped。
 * - ② limeRatio 钳到 [0, 0.5]，越界计 clamped。
 * - ③ indigo = min(1, 天数/30×0.6 + 石灰/0.5×0.4)，钳到 [0, 1]。
 * - ④ limeRatio > 0.35f 时 greened=true，计 greened。
 * - ⑤ 同天同灰幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / greened）/ Empty（未设发酵）/ Failed。
 */
class InkwoadHost {

    private companion object {
        /** 发酵天数下限（判据①）。 */
        const val DAYS_MIN = 1

        /** 发酵天数上限（判据①）。 */
        const val DAYS_MAX = 30

        /** 天数折算基准：30 天时天数项为 1（判据③）。 */
        const val DAYS_BASE = 30f

        /** 天数项权重（判据③）。 */
        const val DAYS_WEIGHT = 0.6f

        /** 石灰比例下限（判据②）。 */
        const val LIME_MIN = 0f

        /** 石灰比例上限（判据②）。 */
        const val LIME_MAX = 0.5f

        /** 石灰折算基准：0.5 时石灰项为 1（判据③）。 */
        const val LIME_BASE = 0.5f

        /** 石灰项权重（判据③）。 */
        const val LIME_WEIGHT = 0.4f

        /** 靛蓝深度下限（判据③）。 */
        const val INDIGO_MIN = 0f

        /** 靛蓝深度上限（判据③）。 */
        const val INDIGO_MAX = 1f

        /** 发绿闸门：石灰比例严格大于 0.35f 才计入发绿（判据④）。 */
        const val GREEN_GATE = 0.35f
    }

    /** 当前菘蓝墨快照（不可变，外部只读）。 */
    var state: WoadState = WoadState(
        spec = WoadSpec(fermentDays = DAYS_MIN, limeRatio = LIME_MIN),
        indigo = 0f,
        greened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwoadStage = InkwoadStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwoadMark = InkwoadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwoadStats = InkwoadStats.Empty
        private set

    /** 当前发酵天数（已钳制）。 */
    private var days: Int = DAYS_MIN

    /** 当前石灰比例（已钳制）。 */
    private var lime: Float = LIME_MIN

    /** 是否已设发酵（判据⑥ Empty 口径）。 */
    private var daysKnown: Boolean = false

    /** 是否已设石灰；未设前不触发发绿标记，避免空数据误报。 */
    private var limeKnown: Boolean = false

    /** 当前发绿标记（快照回读）。 */
    private var greened: Boolean = false

    /** 当前靛蓝深度（快照回读）。 */
    private var indigo: Float = 0f

    /** 上一条原始天数；用于判据⑤幂等比对。 */
    private var rawDays: Int? = null

    /** 上一条原始石灰；用于判据⑤幂等比对。 */
    private var rawLime: Float? = null

    /** 降级置位：发生过 clamped / greened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwoadEvent): WoadState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwoadEvent.SetDays -> onSetDays(event.n)
            is InkwoadEvent.SetLime -> onSetLime(event.v)
            InkwoadEvent.Reset -> onReset()
        }
    }

    private fun onSetDays(n: Int): WoadState {
        if (stage == InkwoadStage.Failed) {
            return reject()
        }
        daysKnown = true

        // 判据⑤：连续同天同灰幂等，早退不改状态，避免重复累加发绿 / 钳制计数。
        val idempotent = rawDays != null && rawDays == n && rawLime != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwoadMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < DAYS_MIN || n > DAYS_MAX
        days = n.coerceIn(DAYS_MIN, DAYS_MAX)
        rawDays = n

        recomputeIndigo()
        // 发绿由石灰闸门判定：天数事件只回读快照标记，不重复累计发绿计数，避免同态双计。
        greened = limeKnown && lime > GREEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkwoadMark.CLAMPED
        } else {
            lastMark = InkwoadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLime(v: Float): WoadState {
        if (stage == InkwoadStage.Failed) {
            return reject()
        }
        // 判据⑥：未设发酵时石灰上报被拒，快照保持 Empty。
        if (!daysKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("石灰比例非有限值：$v")
            return state
        }
        limeKnown = true

        // 判据⑤：连续同灰同天幂等，早退不改状态。
        val idempotent = rawDays != null && rawLime != null && rawLime == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwoadMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < LIME_MIN || v > LIME_MAX
        lime = v.coerceIn(LIME_MIN, LIME_MAX)
        rawLime = v

        recomputeIndigo()
        greened = lime > GREEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwoadMark.CLAMPED
            }
            greened -> {
                degraded = true
                stats = stats.copy(greenedCount = stats.greenedCount + 1)
                lastMark = InkwoadMark.GREENED
            }
            else -> lastMark = InkwoadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：靛蓝深度 = min(1, 天数/30×0.6 + 石灰/0.5×0.4)，再钳到 [0, 1]。 */
    private fun recomputeIndigo() {
        val daysPart = days.toFloat() / DAYS_BASE * DAYS_WEIGHT
        val limePart = lime / LIME_BASE * LIME_WEIGHT
        val rawIndigo = daysPart + limePart
        indigo = min(INDIGO_MAX, rawIndigo.coerceIn(INDIGO_MIN, INDIGO_MAX))
    }

    private fun onReset(): WoadState {
        days = DAYS_MIN
        lime = LIME_MIN
        daysKnown = false
        limeKnown = false
        greened = false
        indigo = 0f
        rawDays = null
        rawLime = null
        degraded = false
        stage = InkwoadStage.Empty
        reason = null
        lastMark = InkwoadMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkwoadStage.Failed) {
            return
        }
        stage = when {
            !daysKnown -> InkwoadStage.Empty
            degraded -> InkwoadStage.Degraded
            else -> InkwoadStage.Ready
        }
    }

    private fun reject(): WoadState {
        lastMark = InkwoadMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkwoadStage.Failed
        lastMark = InkwoadMark.INVALID
    }

    private fun publish(): WoadState {
        state = WoadState(
            spec = WoadSpec(fermentDays = days, limeRatio = lime),
            indigo = indigo,
            greened = greened,
        )
        return state
    }
}
