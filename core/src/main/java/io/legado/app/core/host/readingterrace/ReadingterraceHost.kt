package io.legado.app.core.host.readingterrace

import io.legado.app.core.host.readingterrace.ReadingterraceEvent
import io.legado.app.core.host.readingterrace.ReadingterraceMark
import io.legado.app.core.host.readingterrace.ReadingterraceStage
import io.legado.app.core.host.readingterrace.ReadingterraceStats
import io.legado.app.core.host.readingterrace.TerraceSpec
import io.legado.app.core.host.readingterrace.TerraceState

/**
 * 阅读露台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，露台宽 / 围板高钳制与
 * 外露判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① terraceWidthDp 钳到 [400, 2000]，越界计 clamped。
 * - ② parapetHeightDp 钳到 [0, 300]，越界计 clamped。
 * - ③ privacy = min(1, 围板高/300 × 0.7 + (1 − 露台宽/2000) × 0.3)，钳到 [0, 1]。
 * - ④ privacy < 0.3 时 exposed=true，计 exposed；外露判定需两维齐套，且只在
 *   false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同 width+parapet 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / exposed）/ Empty（未设露台宽）/ Failed。
 */
class ReadingterraceHost {

    private companion object {
        /** 露台宽下限（判据①）。 */
        const val WIDTH_MIN = 400f

        /** 露台宽上限（判据①）。 */
        const val WIDTH_MAX = 2000f

        /** 围板高下限（判据②）。 */
        const val PARA_MIN = 0f

        /** 围板高上限（判据②）。 */
        const val PARA_MAX = 300f

        /** 外露私密感阈值（判据④）：严格小于才外露。 */
        const val EXPOSED_PRIVACY = 0.3f
    }

    /** 当前露台快照（不可变，外部只读）。 */
    var state: TerraceState = TerraceState(
        spec = TerraceSpec(terraceWidthDp = WIDTH_MIN, parapetHeightDp = PARA_MIN),
        privacy = 0f,
        exposed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingterraceStage = ReadingterraceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingterraceMark = ReadingterraceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingterraceStats = ReadingterraceStats.Empty
        private set

    /** 露台宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasWidth: Boolean = false

    /** 围板高是否已上报；外露判定需两维齐套（判据④）。 */
    private var parapetSet: Boolean = false

    /** 当前露台宽（钳制后）。 */
    private var width: Float = WIDTH_MIN

    /** 当前围板高（钳制后）。 */
    private var parapet: Float = PARA_MIN

    /** 上一条原始露台宽；用于判据⑤幂等比对。 */
    private var lastRawWidth: Float? = null

    /** 上一条原始围板高；用于判据⑤幂等比对。 */
    private var lastRawParapet: Float? = null

    /** 降级置位：发生过 clamped / exposed 即保持，Reset 才清。 */
    private var degraded: Boolean = false
    /** ④ 的负向标记上次值：用于 false→true 跃迁落账，Reset 清。 */
    private var exposed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingterraceEvent): TerraceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingterraceEvent.SetWidth -> onSetWidth(event.w)
            is ReadingterraceEvent.SetParapet -> onSetParapet(event.h)
            ReadingterraceEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): TerraceState {
        if (stage == ReadingterraceStage.Failed) {
            return reject()
        }
        if (!w.isFinite()) {
            return fail("露台宽非有限值：$w")
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        hasWidth = true
        val idempotent = lastRawWidth != null && lastRawParapet != null &&
            lastRawWidth == w && lastRawParapet == parapet
        lastRawWidth = w
        lastRawParapet = parapet

        // 判据④：次维未上报时不据默认零值判外露；齐套后按 false→true 跃迁落账一次。
        val wasExposed = exposed
        val exposedNow = parapetSet && computePrivacy() < EXPOSED_PRIVACY
        exposed = exposedNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingterraceMark.CLAMPED
            }
            exposedNow -> {
                degraded = true
                if (!wasExposed) {
                    stats = stats.copy(exposedCount = stats.exposedCount + 1)
                }
                lastMark = ReadingterraceMark.EXPOSED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingterraceMark.IDEMPOTENT
            }
            else -> lastMark = ReadingterraceMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetParapet(h: Float): TerraceState {
        if (stage == ReadingterraceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设露台宽时围板动作被拒，快照保持空态。
        if (!hasWidth) {
            return reject()
        }
        if (!h.isFinite()) {
            return fail("围板高非有限值：$h")
        }

        val clamped = h < PARA_MIN || h > PARA_MAX
        parapet = h.coerceIn(PARA_MIN, PARA_MAX)
        parapetSet = true
        val idempotent = lastRawWidth != null && lastRawParapet != null &&
            lastRawWidth == width && lastRawParapet == h
        lastRawWidth = width
        lastRawParapet = h

        val wasExposed = exposed
        val exposedNow = computePrivacy() < EXPOSED_PRIVACY
        exposed = exposedNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingterraceMark.CLAMPED
            }
            exposedNow -> {
                degraded = true
                if (!wasExposed) {
                    stats = stats.copy(exposedCount = stats.exposedCount + 1)
                }
                lastMark = ReadingterraceMark.EXPOSED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingterraceMark.IDEMPOTENT
            }
            else -> lastMark = ReadingterraceMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): TerraceState {
        exposed = false
        width = WIDTH_MIN
        parapet = PARA_MIN
        hasWidth = false
        parapetSet = false
        lastRawWidth = null
        lastRawParapet = null
        degraded = false
        stage = ReadingterraceStage.Empty
        reason = null
        lastMark = ReadingterraceMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingterraceStage.Failed) {
            return
        }
        stage = when {
            !hasWidth -> ReadingterraceStage.Empty
            degraded -> ReadingterraceStage.Degraded
            else -> ReadingterraceStage.Ready
        }
    }

    private fun reject(): TerraceState {
        lastMark = ReadingterraceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): TerraceState {
        stage = ReadingterraceStage.Failed
        reason = message
        lastMark = ReadingterraceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): TerraceState {
        // 空态派生量回零：未设露台宽时不按钳制下限默认值重算私密感。
        val privacy = if (hasWidth) computePrivacy() else 0f
        state = TerraceState(
            spec = TerraceSpec(terraceWidthDp = width, parapetHeightDp = parapet),
            privacy = privacy,
            exposed = hasWidth && exposed,
        )
        return state
    }

    /** 私密感 = 围板高/300 × 0.7 + (1 − 露台宽/2000) × 0.3，封顶 1 后钳到 [0, 1]（判据③）。 */
    private fun computePrivacy(): Float {
        val raw = parapet / PARA_MAX * 0.7f + (1f - width / WIDTH_MAX) * 0.3f
        return raw.coerceIn(0f, 1f)
    }
}
