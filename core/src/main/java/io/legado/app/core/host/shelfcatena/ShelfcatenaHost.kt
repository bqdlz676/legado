package io.legado.app.core.host.shelfcatena

import io.legado.app.core.host.shelfcatena.CatenaEvent
import io.legado.app.core.host.shelfcatena.CatenaMark
import io.legado.app.core.host.shelfcatena.CatenaStage
import io.legado.app.core.host.shelfcatena.CatenaSpec
import io.legado.app.core.host.shelfcatena.CatenaState
import io.legado.app.core.host.shelfcatena.ShelfcatenaStats

/**
 * 链索状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，链节数 / 节长钳制与
 * 脆弱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① links 钳到 [2, 20]，越界计 clamped。
 * - ② linkMm 钳到 [10, 90]，越界计 clamped；未设链节时先到的节长动作被拒。
 * - ③ continuity = 链节数/20×0.55 + 节长/90×0.45，取 min(1) 后钳到 [0,1]。
 * - ④ linkMm < 25 时 brittle=true，计 brittle（25 不判）。
 * - ⑤ 同 links / link 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / brittle）/ Empty（未设链节）/ Failed。
 */
class ShelfcatenaHost {

    private companion object {
        /** 链节数下限（判据①）。 */
        const val LINKS_MIN = 2

        /** 链节数上限（判据①）。 */
        const val LINKS_MAX = 20

        /** 节长下限（判据②）。 */
        const val LINK_MIN = 10

        /** 节长上限（判据②）。 */
        const val LINK_MAX = 90

        /** 脆弱阈值：节长严格小于此值判 brittle（判据④）。 */
        const val BRITTLE_BELOW = 25

        /** 链节数折合连续度权重（判据③）。 */
        const val WEIGHT_LINKS = 0.55f

        /** 节长折合连续度权重（判据③）。 */
        const val WEIGHT_LINK = 0.45f
    }

    /** 当前链索快照（不可变，外部只读）；未设链节时规格为零值。 */
    var state: CatenaState = CatenaState(
        spec = CatenaSpec(links = 0, linkMm = 0),
        continuity = 0f,
        brittle = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CatenaStage = CatenaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CatenaMark = CatenaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcatenaStats = ShelfcatenaStats.Empty
        private set

    /** 当前链节数；null 表示未设链节（Empty）。 */
    private var links: Int? = null

    /** 当前节长（判据②）。 */
    private var linkMm: Int = LINK_MIN

    /** 是否已设过链节数；未设落 Empty（判据⑥）。 */
    private var linksSet: Boolean = false

    /** 节长是否已设过；用于区分首次下发与同值幂等。 */
    private var linkSet: Boolean = false

    /** 降级置位：发生过 clamped / brittle 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CatenaEvent): CatenaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CatenaEvent.SetLinks -> onSetLinks(event.n)
            is CatenaEvent.SetLink -> onSetLink(event.mm)
            is CatenaEvent.Reset -> onReset()
        }
    }

    private fun onSetLinks(raw: Int): CatenaState {
        if (stage == CatenaStage.Failed) {
            return reject()
        }
        val stored = links
        if (linksSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CatenaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < LINKS_MIN || raw > LINKS_MAX
        links = raw.coerceIn(LINKS_MIN, LINKS_MAX)
        linksSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) CatenaMark.CLAMPED else CatenaMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLink(raw: Int): CatenaState {
        if (stage == CatenaStage.Failed) {
            return reject()
        }
        if (!linksSet) {
            return reject()
        }
        if (linkSet && raw == linkMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CatenaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < LINK_MIN || raw > LINK_MAX
        linkMm = raw.coerceIn(LINK_MIN, LINK_MAX)
        linkSet = true
        val brittle = linkMm < BRITTLE_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (brittle) {
            degraded = true
            stats = stats.copy(brittleCount = stats.brittleCount + 1)
        }
        lastMark = when {
            brittle -> CatenaMark.BRITTLE
            clamped -> CatenaMark.CLAMPED
            else -> CatenaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CatenaState {
        links = null
        linkMm = LINK_MIN
        linksSet = false
        linkSet = false
        degraded = false
        reason = null
        stage = CatenaStage.Empty
        lastMark = CatenaMark.PLAIN
        return publish()
    }

    /** 连续度：链节数/20×0.55 + 节长/90×0.45，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun continuityOf(): Float {
        val linksPart = (links ?: 0).toFloat() / LINKS_MAX.toFloat() * WEIGHT_LINKS
        val linkPart = linkMm.toFloat() / LINK_MAX.toFloat() * WEIGHT_LINK
        val raw = minOf(1f, linksPart + linkPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 脆弱：节长严格小于 25（判据④）。 */
    private fun brittleOf(): Boolean = linkMm < BRITTLE_BELOW

    private fun refreshStage() {
        if (stage == CatenaStage.Failed) {
            return
        }
        stage = when {
            !linksSet -> CatenaStage.Empty
            degraded -> CatenaStage.Degraded
            else -> CatenaStage.Ready
        }
    }

    private fun reject(): CatenaState {
        lastMark = CatenaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): CatenaState {
        val spec = CatenaSpec(links = links ?: 0, linkMm = linkMm)
        state = CatenaState(spec = spec, continuity = continuityOf(), brittle = brittleOf())
        return state
    }
}
