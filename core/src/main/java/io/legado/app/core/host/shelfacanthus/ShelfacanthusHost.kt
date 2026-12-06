package io.legado.app.core.host.shelfacanthus

import io.legado.app.core.host.shelfacanthus.AcanthusSpec
import io.legado.app.core.host.shelfacanthus.AcanthusState
import io.legado.app.core.host.shelfacanthus.ShelfacanthusEvent
import io.legado.app.core.host.shelfacanthus.ShelfacanthusMark
import io.legado.app.core.host.shelfacanthus.ShelfacanthusStage
import io.legado.app.core.host.shelfacanthus.ShelfacanthusStats
import kotlin.math.min

/**
 * 茛苕叶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，叶裂 / 卷曲钳制、
 * 繁密折算与板滞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lobeCount 钳到 [3, 18]，越界计 clamped。
 * - ② curlRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ richness = min(1, 裂/18×0.5 + 卷×0.5)，钳到 [0, 1]。
 * - ④ curlRatio < 0.2f 时 stiff=true，计 stiff。
 * - ⑤ 同裂同卷幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / stiff）/ Empty（未设叶裂）/ Failed。
 */
class ShelfacanthusHost {

    private companion object {
        /** 叶裂数下限（判据①）。 */
        const val LOBE_MIN = 3

        /** 叶裂数上限（判据①）。 */
        const val LOBE_MAX = 18

        /** 叶裂折算分母：18 裂时叶裂项满额（判据③）。 */
        const val LOBE_DENOM = 18f

        /** 叶裂项权重（判据③）。 */
        const val LOBE_WEIGHT = 0.5f

        /** 卷曲度下限（判据②）。 */
        const val CURL_MIN = 0f

        /** 卷曲度上限（判据②）。 */
        const val CURL_MAX = 1f

        /** 卷曲项权重（判据③）。 */
        const val CURL_WEIGHT = 0.5f

        /** 繁密归一下限（判据③）。 */
        const val RICH_MIN = 0f

        /** 繁密归一上限（判据③）。 */
        const val RICH_MAX = 1f

        /** 板滞闸门：卷曲度严格小于 0.2 才判板滞（判据④）。 */
        const val STIFF_GATE = 0.2f
    }

    /** 当前茛苕叶快照（不可变，外部只读）。 */
    var state: AcanthusState = AcanthusState(
        spec = AcanthusSpec(lobeCount = LOBE_MIN, curlRatio = CURL_MIN),
        richness = 0f,
        stiff = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfacanthusStage = ShelfacanthusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfacanthusMark = ShelfacanthusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfacanthusStats = ShelfacanthusStats.Empty
        private set

    /** 当前叶裂数（已钳制）。 */
    private var lobe: Int = LOBE_MIN

    /** 当前卷曲度（已钳制）。 */
    private var curl: Float = CURL_MIN

    /** 是否已设叶裂（判据⑥ Empty 口径）。 */
    private var lobeKnown: Boolean = false

    /** 是否已设卷曲；未设前不触发板滞标记，避免空数据误报。 */
    private var curlKnown: Boolean = false

    /** 当前板滞标记（快照回读）。 */
    private var stiff: Boolean = false

    /** 当前雕饰繁密度（快照回读）。 */
    private var richness: Float = 0f

    /** 上一条原始叶裂数；用于判据⑤幂等比对。 */
    private var rawLobes: Int? = null

    /** 上一条原始卷曲度；用于判据⑤幂等比对。 */
    private var rawCurl: Float? = null

    /** 降级置位：发生过 clamped / stiff 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfacanthusEvent): AcanthusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfacanthusEvent.SetLobes -> onSetLobes(event.n)
            is ShelfacanthusEvent.SetCurl -> onSetCurl(event.v)
            ShelfacanthusEvent.Reset -> onReset()
        }
    }

    private fun onSetLobes(n: Int): AcanthusState {
        if (stage == ShelfacanthusStage.Failed) {
            return reject()
        }
        lobeKnown = true

        // 判据⑤：连续同裂同卷幂等，早退不改状态，避免重复累加板滞 / 钳制计数。
        val idempotent = rawLobes != null && rawLobes == n && rawCurl != null && rawCurl == curl
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfacanthusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LOBE_MIN || n > LOBE_MAX
        lobe = n.coerceIn(LOBE_MIN, LOBE_MAX)
        rawLobes = n
        rawCurl = curl

        recomputeRichness()
        // 板滞由卷曲闸门判定；叶裂事件只回读快照标记，不重复累计板滞计数，避免同态双计。
        stiff = curlKnown && curl < STIFF_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfacanthusMark.CLAMPED
        } else {
            lastMark = ShelfacanthusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCurl(v: Float): AcanthusState {
        if (stage == ShelfacanthusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设叶裂时卷曲上报被拒，快照保持 Empty。
        if (!lobeKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("卷曲度非有限值：$v")
            return state
        }
        curlKnown = true

        // 判据⑤：连续同卷同裂幂等，早退不改状态。
        val idempotent = rawLobes != null && rawCurl != null && rawCurl == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfacanthusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < CURL_MIN || v > CURL_MAX
        curl = v.coerceIn(CURL_MIN, CURL_MAX)
        rawCurl = v

        recomputeRichness()
        stiff = curl < STIFF_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfacanthusMark.CLAMPED
            }
            stiff -> {
                degraded = true
                stats = stats.copy(stiffCount = stats.stiffCount + 1)
                lastMark = ShelfacanthusMark.STIFF
            }
            else -> lastMark = ShelfacanthusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：繁密 = min(1, 裂/18×0.5 + 卷×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRichness() {
        val lobePart = lobe.toFloat() / LOBE_DENOM * LOBE_WEIGHT
        val curlPart = curl * CURL_WEIGHT
        val rawRichness = lobePart + curlPart
        richness = min(RICH_MAX, rawRichness.coerceIn(RICH_MIN, RICH_MAX))
    }

    private fun onReset(): AcanthusState {
        lobe = LOBE_MIN
        curl = CURL_MIN
        lobeKnown = false
        curlKnown = false
        stiff = false
        richness = 0f
        rawLobes = null
        rawCurl = null
        degraded = false
        stage = ShelfacanthusStage.Empty
        reason = null
        lastMark = ShelfacanthusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfacanthusStage.Failed) {
            return
        }
        stage = when {
            !lobeKnown -> ShelfacanthusStage.Empty
            degraded -> ShelfacanthusStage.Degraded
            else -> ShelfacanthusStage.Ready
        }
    }

    private fun reject(): AcanthusState {
        lastMark = ShelfacanthusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfacanthusStage.Failed
        lastMark = ShelfacanthusMark.INVALID
    }

    private fun publish(): AcanthusState {
        state = AcanthusState(
            spec = AcanthusSpec(lobeCount = lobe, curlRatio = curl),
            richness = richness,
            stiff = stiff,
        )
        return state
    }
}
