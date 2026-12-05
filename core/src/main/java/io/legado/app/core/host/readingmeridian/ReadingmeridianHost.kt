package io.legado.app.core.host.readingmeridian

import io.legado.app.core.host.readingmeridian.MeridianSpec
import io.legado.app.core.host.readingmeridian.MeridianState
import io.legado.app.core.host.readingmeridian.ReadingmeridianEvent
import io.legado.app.core.host.readingmeridian.ReadingmeridianMark
import io.legado.app.core.host.readingmeridian.ReadingmeridianStage
import io.legado.app.core.host.readingmeridian.ReadingmeridianStats

/**
 * 阅读子午状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，小时归一与
 * 节律档位折算收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hour 归一化到 [0, 24)，越界取模回绕，计 wrapped。
 * - ② band 分四段：晨(5–11) / 昼(11–17) / 夕(17–21) / 夜(21–5)，其他回落 "夜" 计 invalid。
 * - ③ intensity 按段固定：晨 0.8 / 昼 0.6 / 夕 0.7 / 夜 0.35。
 * - ④ 同 hour 幂等，计 idempotent。
 * - ⑤ 未设小时时状态为 Empty，intensity 恒 0。
 * - ⑥ 四态 Ready / Degraded（wrapped / invalid）/ Empty（未设小时）/ Failed。
 */
class ReadingmeridianHost {

    private companion object {
        /** 一日小时数（判据①）。 */
        const val HOURS_PER_DAY = 24

        /** 晨段强度（判据③）。 */
        const val INTENSITY_MORNING = 0.8f

        /** 昼段强度（判据③）。 */
        const val INTENSITY_NOON = 0.6f

        /** 夕段强度（判据③）。 */
        const val INTENSITY_DUSK = 0.7f

        /** 夜段强度（判据③）。 */
        const val INTENSITY_NIGHT = 0.35f
    }

    /** 当前子午快照（不可变，外部只读）；未设小时时档位为空、强度为 0。 */
    var state: MeridianState = MeridianState(MeridianSpec(hour = 0), band = "", intensity = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingmeridianStage = ReadingmeridianStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingmeridianMark = ReadingmeridianMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingmeridianStats = ReadingmeridianStats.Empty
        private set

    /** 当前归一化小时；null 表示未设小时（Empty）。 */
    private var hour: Int? = null

    /** 是否已设过小时；未设落 Empty（判据⑤⑥）。 */
    private var hourSet: Boolean = false

    /** 当前档位与强度，供快照发布复用。 */
    private var currentBand: String = ""

    private var currentIntensity: Float = 0f

    /** 降级置位：发生过 wrapped / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingmeridianEvent): MeridianState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingmeridianEvent.SetHour -> onSetHour(event.h)
            is ReadingmeridianEvent.Reset -> onReset()
        }
    }

    private fun onSetHour(rawHour: Int): MeridianState {
        if (stage == ReadingmeridianStage.Failed) {
            return reject()
        }
        // 判据④：同一小时重复下发，幂等不改状态。
        if (hourSet && rawHour == hour) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingmeridianMark.IDEMPOTENT
            return publish()
        }
        val wrapped = rawHour < 0 || rawHour >= HOURS_PER_DAY
        val normalized = wrapHour(rawHour)
        hour = normalized
        hourSet = true

        val fellBack = resolveBand(normalized)

        if (wrapped) {
            degraded = true
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
        }
        if (fellBack) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = when {
            wrapped -> ReadingmeridianMark.WRAPPED
            fellBack -> ReadingmeridianMark.INVALID
            else -> ReadingmeridianMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MeridianState {
        hour = null
        hourSet = false
        currentBand = ""
        currentIntensity = 0f
        degraded = false
        reason = null
        stage = ReadingmeridianStage.Empty
        lastMark = ReadingmeridianMark.PLAIN
        return publish()
    }

    /** 负小时按 24 小时制补一圈回绕（判据①）。 */
    private fun wrapHour(rawHour: Int): Int = ((rawHour % HOURS_PER_DAY) + HOURS_PER_DAY) % HOURS_PER_DAY

    /** 档位与强度折算：晨 5–11 / 昼 11–17 / 夕 17–21 / 夜 21–5；未命中回落 "夜"，返回是否回落（判据②③）。 */
    private fun resolveBand(h: Int): Boolean = when {
        h in 5..10 -> {
            currentBand = "晨"
            currentIntensity = INTENSITY_MORNING
            false
        }
        h in 11..16 -> {
            currentBand = "昼"
            currentIntensity = INTENSITY_NOON
            false
        }
        h in 17..20 -> {
            currentBand = "夕"
            currentIntensity = INTENSITY_DUSK
            false
        }
        h in 21..23 || h in 0..4 -> {
            currentBand = "夜"
            currentIntensity = INTENSITY_NIGHT
            false
        }
        else -> {
            currentBand = "夜"
            currentIntensity = INTENSITY_NIGHT
            true
        }
    }

    private fun refreshStage() {
        if (stage == ReadingmeridianStage.Failed) {
            return
        }
        stage = when {
            !hourSet -> ReadingmeridianStage.Empty
            degraded -> ReadingmeridianStage.Degraded
            else -> ReadingmeridianStage.Ready
        }
    }

    private fun reject(): MeridianState {
        lastMark = ReadingmeridianMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): MeridianState {
        val spec = MeridianSpec(hour = hour ?: 0)
        val intensity = if (hourSet) currentIntensity else 0f
        state = MeridianState(spec = spec, band = currentBand, intensity = intensity)
        return state
    }
}
