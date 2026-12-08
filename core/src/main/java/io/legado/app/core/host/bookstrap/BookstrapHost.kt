package io.legado.app.core.host.bookstrap

import io.legado.app.core.host.bookstrap.BandSpec
import io.legado.app.core.host.bookstrap.BookstrapEvent
import io.legado.app.core.host.bookstrap.BookstrapMark
import io.legado.app.core.host.bookstrap.BookstrapStage
import io.legado.app.core.host.bookstrap.BookstrapStats
import io.legado.app.core.host.bookstrap.StrapState

/**
 * 书脊起脊带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一与带宽缩放
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① thicknessMm 钳到 [8, 80] mm，越界计 clamped。
 * - ② position 钳到 [0, 1]，越界计 clamped。
 * - ③ widthMm 缩放后钳到 [2, 12] mm，越界计 clamped。
 * - ④ 带宽 = base × (thickness / 80 + 0.5)，书越厚带越宽，结果再钳到 [2, 12]。
 * - ⑤ 同 index 重复保留先到者，计 deduped。
 * - ⑥ 四态 Ready / Degraded（clamped / deduped）/ Empty（未设厚度）/ Failed。
 */
class BookstrapHost {

    private companion object {
        /** 书厚下限 mm（判据①）。 */
        const val THICKNESS_MIN = 8f

        /** 书厚上限 mm（判据①）。 */
        const val THICKNESS_MAX = 80f

        /** 带位下限（判据②）。 */
        const val POSITION_MIN = 0f

        /** 带位上限（判据②）。 */
        const val POSITION_MAX = 1f

        /** 带宽下限 mm（判据③）。 */
        const val WIDTH_MIN = 2f

        /** 带宽上限 mm（判据③）。 */
        const val WIDTH_MAX = 12f

        /** 厚度参照值：80 mm（判据④）。 */
        const val THICKNESS_REF = 80f

        /** 未设厚度时的回退缩放系数（判据④，厚度缺位不按满厚算）。 */
        const val FALLBACK_FACTOR = 1f
    }

    /** 当前书脊带快照（不可变，外部只读）。 */
    var state: StrapState = StrapState(bands = emptyList(), thicknessMm = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookstrapStage = BookstrapStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookstrapMark = BookstrapMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookstrapStats = BookstrapStats.Empty
        private set

    /** 当前书厚；null 表示未设厚度（Empty）。 */
    private var thickness: Float? = null

    /** 已归一的起脊带序列（baseWidth 保留供改厚后重算）。 */
    private var bands: List<StrapBand> = emptyList()

    /** 降级置位：发生过 clamped / deduped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 内部保留条目：序号 / 归一化带位 / 原始带宽基数。 */
    private data class StrapBand(
        val index: Int,
        val position: Float,
        val baseWidth: Float,
    )

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改内部带序列，钳制与去重口径只此一处。 */
    fun dispatch(event: BookstrapEvent): StrapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookstrapEvent.SetThickness -> onSetThickness(event.mm)
            is BookstrapEvent.DataReady -> onDataReady(event.bands)
            is BookstrapEvent.Reset -> onReset()
        }
    }

    private fun onSetThickness(rawMm: Float): StrapState {
        if (stage == BookstrapStage.Failed) {
            return reject()
        }
        if (!rawMm.isFinite()) {
            fail("书厚含非有限浮点值：$rawMm")
            return state
        }
        val clamped = rawMm < THICKNESS_MIN || rawMm > THICKNESS_MAX
        thickness = rawMm.coerceIn(THICKNESS_MIN, THICKNESS_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = BookstrapMark.CLAMPED
        } else {
            lastMark = BookstrapMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(rawBands: List<BandSpec>): StrapState {
        if (stage == BookstrapStage.Failed) {
            return reject()
        }
        for (raw in rawBands) {
            if (!raw.position.isFinite() || !raw.widthMm.isFinite()) {
                fail("起脊带含非有限浮点值：$raw")
                return state
            }
        }

        var positionClamped = false
        var widthClamped = false
        var deduped = 0
        val byIndex = LinkedHashMap<Int, StrapBand>()
        for (raw in rawBands) {
            val posChanged = raw.position < POSITION_MIN || raw.position > POSITION_MAX
            val position = raw.position.coerceIn(POSITION_MIN, POSITION_MAX)
            if (posChanged) {
                positionClamped = true
            }
            val rawScaled = raw.widthMm * factor()
            if (rawScaled < WIDTH_MIN || rawScaled > WIDTH_MAX) {
                widthClamped = true
            }
            val normalized = StrapBand(index = raw.index, position = position, baseWidth = raw.widthMm)
            val existing = byIndex[raw.index]
            if (existing == null) {
                byIndex[raw.index] = normalized
            } else {
                deduped += 1
            }
        }

        bands = byIndex.values.toList()

        if (positionClamped || widthClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        lastMark = when {
            deduped > 0 -> BookstrapMark.DEDUPED
            positionClamped || widthClamped -> BookstrapMark.CLAMPED
            else -> BookstrapMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): StrapState {
        bands = emptyList()
        thickness = null
        degraded = false
        stage = BookstrapStage.Empty
        reason = null
        lastMark = BookstrapMark.PLAIN
        return publish()
    }

    /** 当前厚度缩放系数：thickness / 80 + 0.5；未设厚度时回退 1（判据④）。 */
    private fun factor(): Float {
        val current = thickness ?: return FALLBACK_FACTOR
        return current / THICKNESS_REF + 0.5f
    }

    private fun refreshStage() {
        if (stage == BookstrapStage.Failed) {
            return
        }
        stage = when {
            thickness == null -> BookstrapStage.Empty
            degraded -> BookstrapStage.Degraded
            else -> BookstrapStage.Ready
        }
    }

    private fun reject(): StrapState {
        lastMark = BookstrapMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BookstrapStage.Failed
        lastMark = BookstrapMark.INVALID
    }

    private fun publish(): StrapState {
        val published = bands.map { band ->
            BandSpec(
                index = band.index,
                position = band.position,
                widthMm = (band.baseWidth * factor()).coerceIn(WIDTH_MIN, WIDTH_MAX),
            )
        }
        state = StrapState(bands = published, thicknessMm = thickness ?: 0f)
        return state
    }
}
