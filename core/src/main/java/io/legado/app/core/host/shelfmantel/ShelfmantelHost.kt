package io.legado.app.core.host.shelfmantel

import io.legado.app.core.host.shelfmantel.MantelSpec
import io.legado.app.core.host.shelfmantel.MantelState
import io.legado.app.core.host.shelfmantel.ShelfmantelEvent
import io.legado.app.core.host.shelfmantel.ShelfmantelMark
import io.legado.app.core.host.shelfmantel.ShelfmantelStage
import io.legado.app.core.host.shelfmantel.ShelfmantelStats

/**
 * 书架壁炉架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架长 / 器物数钳制
 * 与压弯判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mantelWidthMm 钳到 [300, 1800]，越界计 clamped。
 * - ② objectCount 钳到 [0, 20]，越界计 clamped。
 * - ③ loadRatio = min(1, 器物数 × 0.6 / (架长 / 600))，钳到 [0, 1]。
 * - ④ loadRatio > 0.75 时 sags=true，计 sags。
 * - ⑤ 同 width+count 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / sags）/ Empty（未设架长）/ Failed。
 *
 * 幂等口径（D5）：幂等分支只计 idempotentCount，successCount 仅非幂等路径累计；
 * 幂等不顶掉 clamped / sags 坏标记判定。
 */
class ShelfmantelHost {

    private companion object {
        /** 架长下限（判据①）。 */
        const val WIDTH_MIN = 300f

        /** 架长上限（判据①）。 */
        const val WIDTH_MAX = 1800f

        /** 器物数下限（判据②）。 */
        const val COUNT_MIN = 0

        /** 器物数上限（判据②）。 */
        const val COUNT_MAX = 20

        /** 压弯承载比阈值（判据④）：严格大于才压弯。 */
        const val SAG_RATIO = 0.75f
    }

    /** 当前壁炉架快照（不可变，外部只读）。 */
    var state: MantelState = MantelState(
        spec = MantelSpec(mantelWidthMm = WIDTH_MIN, objectCount = COUNT_MIN),
        loadRatio = 0f,
        sags = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfmantelStage = ShelfmantelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfmantelMark = ShelfmantelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmantelStats = ShelfmantelStats.Empty
        private set

    /** 架长是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasWidth: Boolean = false

    /** 器物数是否已上报；下垂判定需两维齐套（判据④）。 */
    private var countKnown: Boolean = false

    /** 当前架长（钳制后）。 */
    private var width: Float = WIDTH_MIN

    /** 当前器物数（钳制后）。 */
    private var count: Int = COUNT_MIN

    /** 上一条原始架长；用于判据⑤幂等比对。 */
    private var lastRawWidth: Float? = null

    /** 上一条原始器物数；用于判据⑤幂等比对。 */
    private var lastRawCount: Int? = null

    /** 降级置位：发生过 clamped / sags 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfmantelEvent): MantelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfmantelEvent.SetWidth -> onSetWidth(event.mm)
            is ShelfmantelEvent.DataReady -> onDataReady(event.n)
            ShelfmantelEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(mm: Float): MantelState {
        if (stage == ShelfmantelStage.Failed) {
            return reject()
        }
        if (!mm.isFinite()) {
            return fail("架长非有限值：$mm")
        }

        val wasSags = computeLoad() > SAG_RATIO
        val clamped = mm < WIDTH_MIN || mm > WIDTH_MAX
        width = mm.coerceIn(WIDTH_MIN, WIDTH_MAX)
        hasWidth = true
        val idempotent = lastRawWidth != null && lastRawCount != null &&
            lastRawWidth == mm && lastRawCount == count
        lastRawWidth = mm
        lastRawCount = count

        // 判据④：器物数未上报时不据默认零值判下垂；齐套后按 false→true 跃迁落账一次。
        val sagsNow = countKnown && computeLoad() > SAG_RATIO
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmantelMark.CLAMPED
            }
            sagsNow -> {
                degraded = true
                if (!wasSags) {
                    stats = stats.copy(sagsCount = stats.sagsCount + 1)
                }
                lastMark = ShelfmantelMark.SAGS
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfmantelMark.IDEMPOTENT
            }
            else -> lastMark = ShelfmantelMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onDataReady(n: Int): MantelState {
        if (stage == ShelfmantelStage.Failed) {
            return reject()
        }
        // 判据⑥：未设架长时器物上报被拒，快照保持空态。
        if (!hasWidth) {
            return reject()
        }

        val wasSags = computeLoad() > SAG_RATIO
        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        countKnown = true
        val idempotent = lastRawWidth != null && lastRawCount != null &&
            lastRawWidth == width && lastRawCount == n
        lastRawWidth = width
        lastRawCount = n

        val sagsNow = computeLoad() > SAG_RATIO
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmantelMark.CLAMPED
            }
            sagsNow -> {
                degraded = true
                if (!wasSags) {
                    stats = stats.copy(sagsCount = stats.sagsCount + 1)
                }
                lastMark = ShelfmantelMark.SAGS
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfmantelMark.IDEMPOTENT
            }
            else -> lastMark = ShelfmantelMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): MantelState {
        width = WIDTH_MIN
        count = COUNT_MIN
        hasWidth = false
        countKnown = false
        lastRawWidth = null
        lastRawCount = null
        degraded = false
        stage = ShelfmantelStage.Empty
        reason = null
        lastMark = ShelfmantelMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfmantelStage.Failed) {
            return
        }
        stage = when {
            !hasWidth -> ShelfmantelStage.Empty
            degraded -> ShelfmantelStage.Degraded
            else -> ShelfmantelStage.Ready
        }
    }

    private fun reject(): MantelState {
        lastMark = ShelfmantelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): MantelState {
        stage = ShelfmantelStage.Failed
        reason = message
        lastMark = ShelfmantelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): MantelState {
        val load = computeLoad()
        state = MantelState(
            spec = MantelSpec(mantelWidthMm = width, objectCount = count),
            loadRatio = load,
            sags = load > SAG_RATIO,
        )
        return state
    }

    /** 承载比 = 器物数 × 0.6 / (架长 / 600)，钳到 [0, 1]（判据③）；架长钳后 ≥ 300，不除零。 */
    private fun computeLoad(): Float {
        val raw = (count * 0.6f) / (width / 600f)
        return raw.coerceIn(0f, 1f)
    }
}
