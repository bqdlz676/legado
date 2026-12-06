package io.legado.app.core.host.shelfslat

import io.legado.app.core.host.shelfslat.ShelfslatEvent
import io.legado.app.core.host.shelfslat.ShelfslatMark
import io.legado.app.core.host.shelfslat.ShelfslatStage
import io.legado.app.core.host.shelfslat.ShelfslatState
import io.legado.app.core.host.shelfslat.ShelfslatStats
import io.legado.app.core.host.shelfslat.SlatSpec
import kotlin.math.min

/**
 * 书架条栅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，密度折减与裁剪
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① count ≤ 0 不放条栅，计 rejected。
 * - ② 基础条距钳到 [8, 48] dp，越界计 clamped。
 * - ③ 书数越多条距越密：实际条距 = 基础条距 × (1 − min(0.5, count/60))。
 * - ④ 背板明暗钳到 [0, 0.4]，越界计 clamped。
 * - ⑤ 条数上限 32，超出只保留前 32 条，计 trimmed。
 * - ⑥ 四态 Ready / Degraded（clamped / trimmed）/ Empty（无书）/ Failed。
 */
class ShelfslatHost {

    private companion object {
        /** 条距下限 dp（判据②）。 */
        const val SPACING_MIN = 8f

        /** 条距上限 dp（判据②）。 */
        const val SPACING_MAX = 48f

        /** 背板明暗上限（判据④）。 */
        const val DIM_MAX = 0.4f

        /** 条数硬上限（判据⑤）。 */
        const val MAX_SPECS = 32

        /** 缺省基础条距 dp。 */
        const val DEFAULT_BASE = 24f

        /** 密度折减封顶：count ≥ 30 本后条距不再继续变密（判据③）。 */
        const val DENSITY_CAP = 0.5f

        /** 密度折减折算分母：60 本（判据③）。 */
        const val DENSITY_BOOKS = 60f

        /** 明暗随书数加深的折算系数：每 100 本加深 1（判据④）。 */
        const val DIM_PER_BOOK = 100f
    }

    /** 当前条栅快照（不可变，外部只读）。 */
    var state: ShelfslatState = ShelfslatState(specs = emptyList(), dim = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfslatStage = ShelfslatStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfslatMark = ShelfslatMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfslatStats = ShelfslatStats.Empty
        private set

    /** 当前条栅序列。 */
    private var specs: List<SlatSpec> = emptyList()

    /** 当前背板明暗。 */
    private var dim: Float = 0f

    /** 当前基础条距 dp（判据②③）。 */
    private var baseSpacing: Float = DEFAULT_BASE

    /** 当前书架书数；0 表示无书（Empty 判据⑥）。 */
    private var bookCount: Int = 0

    /** 降级置位：发生过 clamped / trimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfslatEvent): ShelfslatState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfslatEvent.DataReady -> onDataReady(event.count)
            is ShelfslatEvent.SetSpacing -> onSetSpacing(event.dp)
            is ShelfslatEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(count: Int): ShelfslatState {
        if (stage == ShelfslatStage.Failed) {
            return reject()
        }
        // 判据①：无书不放条栅。
        if (count <= 0) {
            return reject()
        }

        bookCount = count
        val factor = densityFactor(count)
        val spacing = baseSpacing * factor

        val rawDim = count.toFloat() / DIM_PER_BOOK
        val dimClamped = rawDim > DIM_MAX
        dim = rawDim.coerceIn(0f, DIM_MAX)

        val rawSpecs = ArrayList<SlatSpec>(count)
        for (index in 0 until count) {
            rawSpecs.add(SlatSpec(index = index, spacingDp = spacing))
        }
        val trimmed = rawSpecs.size > MAX_SPECS
        specs = if (trimmed) rawSpecs.subList(0, MAX_SPECS).toList() else rawSpecs.toList()

        if (dimClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (trimmed) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + 1)
        }
        lastMark = when {
            trimmed -> ShelfslatMark.TRIMMED
            dimClamped -> ShelfslatMark.CLAMPED
            else -> ShelfslatMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpacing(dp: Float): ShelfslatState {
        if (stage == ShelfslatStage.Failed) {
            return reject()
        }
        if (dp.isNaN() || dp.isInfinite()) {
            fail("基础条距非有限值：$dp")
            return state
        }
        val clamped = dp < SPACING_MIN || dp > SPACING_MAX
        baseSpacing = dp.coerceIn(SPACING_MIN, SPACING_MAX)

        if (specs.isNotEmpty()) {
            val spacing = baseSpacing * densityFactor(bookCount)
            specs = specs.map { spec -> spec.copy(spacingDp = spacing) }
        }

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfslatMark.CLAMPED
        } else {
            lastMark = ShelfslatMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ShelfslatState {
        specs = emptyList()
        dim = 0f
        baseSpacing = DEFAULT_BASE
        bookCount = 0
        degraded = false
        stage = ShelfslatStage.Empty
        reason = null
        lastMark = ShelfslatMark.PLAIN
        return publish()
    }

    /** 判据③：密度折减系数，书数越多条距越密，折减封顶 0.5。 */
    private fun densityFactor(count: Int): Float {
        val ratio = count.toFloat() / DENSITY_BOOKS
        return 1f - min(DENSITY_CAP, ratio)
    }

    private fun refreshStage() {
        if (stage == ShelfslatStage.Failed) {
            return
        }
        stage = when {
            specs.isEmpty() -> ShelfslatStage.Empty
            degraded -> ShelfslatStage.Degraded
            else -> ShelfslatStage.Ready
        }
    }

    private fun reject(): ShelfslatState {
        lastMark = ShelfslatMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfslatStage.Failed
        lastMark = ShelfslatMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): ShelfslatState {
        state = ShelfslatState(specs = specs, dim = dim)
        return state
    }
}
