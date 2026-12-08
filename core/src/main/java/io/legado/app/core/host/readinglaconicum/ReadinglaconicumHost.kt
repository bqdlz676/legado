package io.legado.app.core.host.readinglaconicum

import io.legado.app.core.host.readinglaconicum.LaconicumSpec
import io.legado.app.core.host.readinglaconicum.LaconicumState
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumEvent
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumMark
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumStage
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumStats

/**
 * 阅读干蒸室状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，干燥度 / 焦脆公式与钳制回落规则收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① chamberTempC 钳到 [20, 120]，越界计 clamped。
 * - ② heatSourceCount 钳到 [0, 6]，越界计 clamped。
 * - ③ dryness = min(1, (120-室温)/100×0.4 + 热源数/6×0.6)，钳到 [0,1]。
 * - ④ chamberTempC > 85℃ 时 brittle = true，计 brittle。
 * - ⑤ 同一 (chamberTempC, heatSourceCount) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / brittle）/ Empty（未设室温）/ Failed。
 *
 * 边界说明：本契约两个入参均为 Int，不存在非有限浮点输入；Failed 分支保留给
 * 内部不变量破裂（如归一结果出现 NaN），公开事件集当前不会进入 Failed。
 */
class ReadinglaconicumHost {

    private companion object {
        /** 室温下限（℃，判据①）。 */
        const val TEMP_MIN = 20

        /** 室温上限（℃，判据①）。 */
        const val TEMP_MAX = 120

        /** 热源数下限（判据②）。 */
        const val SOURCES_MIN = 0

        /** 热源数上限（判据②）。 */
        const val SOURCES_MAX = 6

        /** 干燥度归一上限（判据③）。 */
        const val DRY_MAX = 1f

        /** 焦脆温度阈值（℃，判据④）。 */
        const val BRITTLE_TEMP = 85
    }

    /** 当前干蒸室快照（不可变，外部只读）。 */
    var state: LaconicumState = LaconicumState(
        spec = LaconicumSpec(chamberTempC = 0, heatSourceCount = 0),
        dryness = 0f,
        brittle = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinglaconicumStage = ReadinglaconicumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinglaconicumMark = ReadinglaconicumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinglaconicumStats = ReadinglaconicumStats.Empty
        private set

    /** 室温是否已设置；未设置落 Empty（判据⑥）。 */
    private var tempSet: Boolean = false

    /** 热源数是否已设置；未设置前首条热源事件不算幂等（判据⑤）。 */
    private var sourcesSet: Boolean = false

    /** 当前归一后的室温（℃）。 */
    private var chamberTemp: Int = 0

    /** 当前归一后的热源数。 */
    private var sources: Int = 0

    /** 当前书页干燥度。 */
    private var dryness: Float = 0f

    /** 当前是否焦脆。 */
    private var brittle: Boolean = false

    /** 降级置位：发生过 clamped / brittle 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinglaconicumEvent): LaconicumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinglaconicumEvent.SetTemp -> onSetTemp(event.t)
            is ReadinglaconicumEvent.SetSources -> onSetSources(event.n)
            ReadinglaconicumEvent.Reset -> onReset()
        }
    }

    private fun onSetTemp(t: Int): LaconicumState {
        if (stage == ReadinglaconicumStage.Failed) {
            return reject()
        }
        val clamped = t < TEMP_MIN || t > TEMP_MAX
        val tempClamped = t.coerceIn(TEMP_MIN, TEMP_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (tempSet && chamberTemp == tempClamped && sources == this.sources) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinglaconicumMark.IDEMPOTENT
            return publish()
        }

        chamberTemp = tempClamped
        tempSet = true
        recompute()
        // 判据④：次维热源未上报时不据默认零值判焦脆；齐套后按 false→true 跃迁落账一次。
        val wasBrittle = brittle
        val brittleNow = sourcesSet && chamberTemp > BRITTLE_TEMP
        brittle = brittleNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (brittleNow) {
            degraded = true
            if (!wasBrittle) {
                stats = stats.copy(brittleCount = stats.brittleCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadinglaconicumMark.CLAMPED
            brittleNow -> ReadinglaconicumMark.BRITTLE
            else -> ReadinglaconicumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSources(n: Int): LaconicumState {
        if (stage == ReadinglaconicumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设室温时热源数动作被拒，快照保持空态。
        if (!tempSet) {
            return reject()
        }

        val clamped = n < SOURCES_MIN || n > SOURCES_MAX
        val sourcesClamped = n.coerceIn(SOURCES_MIN, SOURCES_MAX)
        // 判据⑤：归一后规格完全相同才幂等；热源数未设前首条事件不记幂等。
        if (sourcesSet && sources == sourcesClamped && chamberTemp == this.chamberTemp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinglaconicumMark.IDEMPOTENT
            return publish()
        }

        sources = sourcesClamped
        sourcesSet = true
        recompute()
        val wasBrittle = brittle
        val brittleNow = chamberTemp > BRITTLE_TEMP
        brittle = brittleNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (brittleNow) {
            degraded = true
            if (!wasBrittle) {
                stats = stats.copy(brittleCount = stats.brittleCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadinglaconicumMark.CLAMPED
            brittleNow -> ReadinglaconicumMark.BRITTLE
            else -> ReadinglaconicumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 干燥度 = (120-室温)/100×0.4 + 热源数/6×0.6，钳到 [0,1]；焦脆 = 室温 > 85（判据③④）。 */
    private fun recompute() {
        val raw = (TEMP_MAX.toFloat() - chamberTemp.toFloat()) / 100f * 0.4f +
            sources.toFloat() / 6f * 0.6f
        dryness = raw.coerceIn(0f, DRY_MAX)
    }

    private fun onReset(): LaconicumState {
        tempSet = false
        sourcesSet = false
        chamberTemp = 0
        sources = 0
        dryness = 0f
        brittle = false
        degraded = false
        stage = ReadinglaconicumStage.Empty
        reason = null
        lastMark = ReadinglaconicumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinglaconicumStage.Failed) {
            return
        }
        stage = when {
            !tempSet -> ReadinglaconicumStage.Empty
            degraded -> ReadinglaconicumStage.Degraded
            else -> ReadinglaconicumStage.Ready
        }
    }

    private fun reject(): LaconicumState {
        lastMark = ReadinglaconicumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadinglaconicumStage.Failed
        lastMark = ReadinglaconicumMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): LaconicumState {
        state = LaconicumState(
            spec = LaconicumSpec(chamberTempC = chamberTemp, heatSourceCount = sources),
            dryness = dryness,
            brittle = brittle,
        )
        return state
    }
}
