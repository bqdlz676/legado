package io.legado.app.core.host.readingthermopolium

import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumEvent
import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumMark
import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumStage
import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumStats
import io.legado.app.core.host.readingthermopolium.ThermopoliumSpec
import io.legado.app.core.host.readingthermopolium.ThermopoliumState
import kotlin.math.min

/**
 * 阅读酒食店状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，酒瓮 / 吧台钳制、
 * 坐饮热度折算与拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① jarCount 钳到 [2, 60]，越界计 clamped。
 * - ② counterLengthMm 钳到 [600, 6000]，越界计 clamped。
 * - ③ warmth = min(1, 瓮数/60×0.5 + 吧台/6000×0.5)，钳到 [0, 1]。
 * - ④ 瓮数 > 40 时 jammed=true，计 jammed。
 * - ⑤ 同瓮同台幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / jammed）/ Empty（未设酒瓮）/ Failed。
 *
 * 边界口径：本包两入参均为 Int，不存在非有限浮点，故 Failed 收口分支在本轮无触发入口，
 * 仅保留枚举与 reason 槽位以对齐兄弟包四态形状；若后续引入可空 / 越界外部输入再补 fail 路径。
 */
class ReadingthermopoliumHost {

    private companion object {
        /** 酒瓮数下限（判据①）。 */
        const val JARS_MIN = 2

        /** 酒瓮数上限（判据①）。 */
        const val JARS_MAX = 60

        /** 吧台长度下限 毫米（判据②）。 */
        const val COUNTER_MIN = 600

        /** 吧台长度上限 毫米（判据②）。 */
        const val COUNTER_MAX = 6000

        /** 瓮数满档基准：60 瓮时瓮项为 1（判据③）。 */
        const val JARS_BASE = 60f

        /** 吧台满档基准：6000mm 时吧项为 1（判据③）。 */
        const val COUNTER_BASE = 6000f

        /** 瓮项权重（判据③）。 */
        const val JARS_WEIGHT = 0.5f

        /** 吧项权重（判据③）。 */
        const val COUNTER_WEIGHT = 0.5f

        /** 热度下限（判据③）。 */
        const val WARMTH_MIN = 0f

        /** 热度上限（判据③）。 */
        const val WARMTH_MAX = 1f

        /** 拥挤闸门：瓮数严格大于 40 才判拥挤（判据④）。 */
        const val JAM_GATE = 40
    }

    /** 当前酒食店快照（不可变，外部只读）。 */
    var state: ThermopoliumState = ThermopoliumState(
        spec = ThermopoliumSpec(jarCount = JARS_MIN, counterLengthMm = COUNTER_MAX),
        warmth = 0f,
        jammed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingthermopoliumStage = ReadingthermopoliumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingthermopoliumMark = ReadingthermopoliumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingthermopoliumStats = ReadingthermopoliumStats.Empty
        private set

    /** 当前酒瓮数（已钳制）。 */
    private var jars: Int = JARS_MIN

    /** 当前吧台长度（已钳制）。 */
    private var counter: Int = COUNTER_MAX

    /** 是否已设酒瓮（判据⑥ Empty 口径）。 */
    private var jarsKnown: Boolean = false

    /** 是否已设吧台；吧台未上报前不参与拥挤判定，避免空数据误报。 */
    private var counterKnown: Boolean = false

    /** 当前拥挤标记（快照回读）。 */
    private var jammed: Boolean = false

    /** 当前坐饮热度（快照回读）。 */
    private var warmth: Float = 0f

    /** 上一条原始瓮数；用于判据⑤幂等比对。 */
    private var rawJars: Int? = null

    /** 上一条原始吧台；用于判据⑤幂等比对。 */
    private var rawCounter: Int? = null

    /** 降级置位：发生过 clamped / jammed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingthermopoliumEvent): ThermopoliumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingthermopoliumEvent.SetJars -> onSetJars(event.n)
            is ReadingthermopoliumEvent.SetCounter -> onSetCounter(event.v)
            ReadingthermopoliumEvent.Reset -> onReset()
        }
    }

    private fun onSetJars(n: Int): ThermopoliumState {
        if (stage == ReadingthermopoliumStage.Failed) {
            return reject()
        }
        jarsKnown = true

        // 判据⑤：连续同瓮同台幂等，早退不改状态，避免重复累加拥挤 / 钳制计数。
        val idempotent = rawJars != null && rawJars == n && rawCounter != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingthermopoliumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < JARS_MIN || n > JARS_MAX
        jars = n.coerceIn(JARS_MIN, JARS_MAX)
        rawJars = n

        recomputeWarmth()
        val wasJammed = jammed
        refreshJammed()
        val jammedNow = jammed
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingthermopoliumMark.CLAMPED
            }
            jammedNow -> {
                degraded = true
                if (!wasJammed) {
                    stats = stats.copy(jammedCount = stats.jammedCount + 1)
                }
                lastMark = ReadingthermopoliumMark.JAMMED
            }
            else -> lastMark = ReadingthermopoliumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCounter(v: Int): ThermopoliumState {
        if (stage == ReadingthermopoliumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设酒瓮时吧台上报名被拒，快照保持 Empty。
        if (!jarsKnown) {
            return reject()
        }
        counterKnown = true

        // 判据⑤：连续同台同瓮幂等，早退不改状态。
        val idempotent = rawJars != null && rawCounter != null && rawCounter == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingthermopoliumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < COUNTER_MIN || v > COUNTER_MAX
        counter = v.coerceIn(COUNTER_MIN, COUNTER_MAX)
        rawCounter = v

        recomputeWarmth()
        val wasJammed = jammed
        refreshJammed()
        val jammedNow = jammed
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingthermopoliumMark.CLAMPED
            }
            jammedNow -> {
                degraded = true
                if (!wasJammed) {
                    stats = stats.copy(jammedCount = stats.jammedCount + 1)
                }
                lastMark = ReadingthermopoliumMark.JAMMED
            }
            else -> lastMark = ReadingthermopoliumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：热度 = min(1, 瓮数/60×0.5 + 吧台/6000×0.5)，再钳到 [0, 1]。 */
    private fun recomputeWarmth() {
        val jarsPart = jars / JARS_BASE * JARS_WEIGHT
        val counterPart = counter / COUNTER_BASE * COUNTER_WEIGHT
        val rawWarmth = jarsPart + counterPart
        warmth = min(WARMTH_MAX, rawWarmth.coerceIn(WARMTH_MIN, WARMTH_MAX))
    }

    /** 判据④：瓮数 > 40 判拥挤；标记只在此回读，计数由 when 分支落账。 */
    private fun refreshJammed() {
        jammed = jars > JAM_GATE
    }

    private fun onReset(): ThermopoliumState {
        jars = JARS_MIN
        counter = COUNTER_MAX
        jarsKnown = false
        counterKnown = false
        jammed = false
        warmth = 0f
        rawJars = null
        rawCounter = null
        degraded = false
        stage = ReadingthermopoliumStage.Empty
        reason = null
        lastMark = ReadingthermopoliumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingthermopoliumStage.Failed) {
            return
        }
        stage = when {
            !jarsKnown -> ReadingthermopoliumStage.Empty
            degraded -> ReadingthermopoliumStage.Degraded
            else -> ReadingthermopoliumStage.Ready
        }
    }

    private fun reject(): ThermopoliumState {
        lastMark = ReadingthermopoliumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ThermopoliumState {
        state = ThermopoliumState(
            spec = ThermopoliumSpec(jarCount = jars, counterLengthMm = counter),
            warmth = warmth,
            jammed = jammed,
        )
        return state
    }
}
