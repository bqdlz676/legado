package io.legado.app.core.host.inkcudbear

import io.legado.app.core.host.inkcudbear.CudbearSpec
import io.legado.app.core.host.inkcudbear.CudbearState
import io.legado.app.core.host.inkcudbear.InkcudbearEvent
import io.legado.app.core.host.inkcudbear.InkcudbearMark
import io.legado.app.core.host.inkcudbear.InkcudbearStage
import io.legado.app.core.host.inkcudbear.InkcudbearStats
import kotlin.math.min

/**
 * 紫胶墨状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，饱和度 / 发灰公式与钳制回落规则收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① extractRatio 钳到 [0, 1]，越界计 clamped。
 * - ② alkaliRatio 钳到 [0, 0.4]，越界计 clamped。
 * - ③ saturation = min(1, 浸取×0.7 + 碱液/0.4×0.3)，钳到 [0,1]。
 * - ④ alkaliRatio > 0.3 时 greyed = true，计 greyed。
 * - ⑤ 同一 (浸取, 碱液) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / greyed）/ Empty（未设浸取）/ Failed。
 */
class InkcudbearHost {

    private companion object {
        /** 浸取浓度下限（判据①）。 */
        const val EXTRACT_MIN = 0f

        /** 浸取浓度上限（判据①）。 */
        const val EXTRACT_MAX = 1f

        /** 浸取项权重（判据③）。 */
        const val EXTRACT_WEIGHT = 0.7f

        /** 碱液比例下限（判据②）。 */
        const val ALKALI_MIN = 0f

        /** 碱液比例上限（判据②）。 */
        const val ALKALI_MAX = 0.4f

        /** 碱液折算基准：0.4 时碱液项为 1（判据③）。 */
        const val ALKALI_BASE = 0.4f

        /** 碱液项权重（判据③）。 */
        const val ALKALI_WEIGHT = 0.3f

        /** 饱和度下限（判据③）。 */
        const val SAT_MIN = 0f

        /** 饱和度上限（判据③）。 */
        const val SAT_MAX = 1f

        /** 发灰闸门：碱液比例严格大于 0.3 才判发灰（判据④）。 */
        const val GREY_GATE = 0.3f
    }

    /** 当前紫胶墨快照（不可变，外部只读）。 */
    var state: CudbearState = CudbearState(
        spec = CudbearSpec(extractRatio = EXTRACT_MIN, alkaliRatio = ALKALI_MIN),
        saturation = 0f,
        greyed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcudbearStage = InkcudbearStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcudbearMark = InkcudbearMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcudbearStats = InkcudbearStats.Empty
        private set

    /** 浸取是否已设置；未设置落 Empty（判据⑥）。 */
    private var extractSet: Boolean = false

    /** 碱液是否已设置；未设前不触发发灰计数，避免空数据误报。 */
    private var alkaliKnown: Boolean = false

    /** 当前归一后的浸取浓度比。 */
    private var extract: Float = 0f

    /** 当前归一后的碱液比例。 */
    private var alkali: Float = 0f

    /** 当前紫调饱和度。 */
    private var saturation: Float = 0f

    /** 当前是否发灰。 */
    private var greyed: Boolean = false

    /** 降级置位：发生过 clamped / greyed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcudbearEvent): CudbearState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcudbearEvent.SetExtract -> onSetExtract(event.v)
            is InkcudbearEvent.SetAlkali -> onSetAlkali(event.v)
            InkcudbearEvent.Reset -> onReset()
        }
    }

    private fun onSetExtract(v: Float): CudbearState {
        if (stage == InkcudbearStage.Failed) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("浸取浓度含非有限浮点：$v")
            return state
        }

        val clamped = v < EXTRACT_MIN || v > EXTRACT_MAX
        val extractClamped = v.coerceIn(EXTRACT_MIN, EXTRACT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (extractSet && extract == extractClamped && alkali == this.alkali) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcudbearMark.IDEMPOTENT
            return publish()
        }

        extract = extractClamped
        extractSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (greyed) {
            degraded = true
            stats = stats.copy(greyedCount = stats.greyedCount + 1)
        }
        lastMark = when {
            clamped -> InkcudbearMark.CLAMPED
            greyed -> InkcudbearMark.GREYED
            else -> InkcudbearMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlkali(v: Float): CudbearState {
        if (stage == InkcudbearStage.Failed) {
            return reject()
        }
        // 判据⑥：未设浸取时碱液动作被拒，快照保持空态。
        if (!extractSet) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("碱液比例含非有限浮点：$v")
            return state
        }

        val clamped = v < ALKALI_MIN || v > ALKALI_MAX
        val alkaliClamped = v.coerceIn(ALKALI_MIN, ALKALI_MAX)
        // 判据⑤：归一后规格完全相同才幂等；碱液尚未显式设过时不计幂等。
        if (alkaliKnown && alkali == alkaliClamped && extract == this.extract) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcudbearMark.IDEMPOTENT
            return publish()
        }

        alkali = alkaliClamped
        alkaliKnown = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (greyed) {
            degraded = true
            stats = stats.copy(greyedCount = stats.greyedCount + 1)
        }
        lastMark = when {
            clamped -> InkcudbearMark.CLAMPED
            greyed -> InkcudbearMark.GREYED
            else -> InkcudbearMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：饱和度 = 浸取×0.7 + 碱液/0.4×0.3，钳到 [0,1]；发灰 = 碱液 > 0.3（判据④）。 */
    private fun recompute() {
        val extractPart = extract * EXTRACT_WEIGHT
        val alkaliPart = alkali / ALKALI_BASE * ALKALI_WEIGHT
        val raw = extractPart + alkaliPart
        saturation = min(SAT_MAX, raw.coerceIn(SAT_MIN, SAT_MAX))
        greyed = alkali > GREY_GATE
    }

    private fun onReset(): CudbearState {
        extractSet = false
        alkaliKnown = false
        extract = 0f
        alkali = 0f
        saturation = 0f
        greyed = false
        degraded = false
        stage = InkcudbearStage.Empty
        reason = null
        lastMark = InkcudbearMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcudbearStage.Failed) {
            return
        }
        stage = when {
            !extractSet -> InkcudbearStage.Empty
            degraded -> InkcudbearStage.Degraded
            else -> InkcudbearStage.Ready
        }
    }

    private fun reject(): CudbearState {
        lastMark = InkcudbearMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkcudbearStage.Failed
        lastMark = InkcudbearMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CudbearState {
        state = CudbearState(
            spec = CudbearSpec(extractRatio = extract, alkaliRatio = alkali),
            saturation = saturation,
            greyed = greyed,
        )
        return state
    }
}
