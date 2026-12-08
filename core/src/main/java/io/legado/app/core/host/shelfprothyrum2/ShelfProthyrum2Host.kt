package io.legado.app.core.host.shelfprothyrum2

import io.legado.app.core.host.shelfprothyrum2.Prothyrum2Spec
import io.legado.app.core.host.shelfprothyrum2.Prothyrum2State
import io.legado.app.core.host.shelfprothyrum2.Shelfprothyrum2Event
import io.legado.app.core.host.shelfprothyrum2.Shelfprothyrum2Mark
import io.legado.app.core.host.shelfprothyrum2.Shelfprothyrum2Stage
import io.legado.app.core.host.shelfprothyrum2.ShelfProthyrum2Stats
import kotlin.math.min

/**
 * 门廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数 / 雨棚宽钳制与
 * 光秃判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① posts 钳到 [2, 10]，越界计 clamped。
 * - ② canopyMm 钳到 [300, 1600]，越界计 clamped；未设柱数时 SetCanopy 拒入。
 * - ③ portal = 柱数/10×0.45 + 雨棚宽/1600×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ canopyMm < 500 时 bare=true，计 bare（500 不判）。
 * - ⑤ 同柱数 / 同雨棚宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / bare）/ Empty（未设柱数）/ Failed。
 */
class ShelfProthyrum2Host {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val POST_MIN = 2

        /** 柱数上限（判据①）。 */
        const val POST_MAX = 10

        /** 雨棚宽下限毫米（判据②）。 */
        const val CANOPY_MIN = 300

        /** 雨棚宽上限毫米（判据②）。 */
        const val CANOPY_MAX = 1600

        /** 光秃阈值：雨棚宽严格小于此值判 bare（判据④）。 */
        const val BARE_BELOW = 500

        /** 柱数折合门庭感权重（判据③）。 */
        const val WEIGHT_POST = 0.45f

        /** 雨棚宽折合门庭感权重（判据③）。 */
        const val WEIGHT_CANOPY = 0.55f
    }

    /** 当前门廊快照（不可变，外部只读）；未设柱数时规格为零值。 */
    var state: Prothyrum2State = Prothyrum2State(
        spec = Prothyrum2Spec(posts = 0, canopyMm = 0),
        portal = 0f,
        bare = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfprothyrum2Stage = Shelfprothyrum2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfprothyrum2Mark = Shelfprothyrum2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfProthyrum2Stats = ShelfProthyrum2Stats.Empty
        private set

    /** 当前柱数；null 表示未设柱数（Empty）。 */
    private var posts: Int? = null

    /** 当前雨棚宽毫米（判据②）。 */
    private var canopyMm: Int = 0

    /** 是否已设过柱数；未设落 Empty（判据⑥）。 */
    private var postsSet: Boolean = false

    /** 雨棚宽是否已设过；光秃守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var canopySet: Boolean = false

    /** 降级置位：发生过 clamped / bare 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfprothyrum2Event): Prothyrum2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfprothyrum2Event.SetPosts -> onSetPosts(event.n)
            is Shelfprothyrum2Event.SetCanopy -> onSetCanopy(event.mm)
            is Shelfprothyrum2Event.Reset -> onReset()
        }
    }

    private fun onSetPosts(raw: Int): Prothyrum2State {
        if (stage == Shelfprothyrum2Stage.Failed) {
            return reject()
        }
        val stored = posts
        if (postsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfprothyrum2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < POST_MIN || raw > POST_MAX
        posts = raw.coerceIn(POST_MIN, POST_MAX)
        postsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfprothyrum2Mark.CLAMPED else Shelfprothyrum2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCanopy(raw: Int): Prothyrum2State {
        if (stage == Shelfprothyrum2Stage.Failed) {
            return reject()
        }
        // 判据②：雨棚宽须后于柱数设置；未设柱数先下发雨棚宽，拒入不改状态。
        if (!postsSet) {
            return reject()
        }
        if (canopySet && raw == canopyMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfprothyrum2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CANOPY_MIN || raw > CANOPY_MAX
        canopyMm = raw.coerceIn(CANOPY_MIN, CANOPY_MAX)
        canopySet = true
        val bare = canopyMm < BARE_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (bare) {
            degraded = true
            stats = stats.copy(bareCount = stats.bareCount + 1)
        }
        lastMark = when {
            bare -> Shelfprothyrum2Mark.BARE
            clamped -> Shelfprothyrum2Mark.CLAMPED
            else -> Shelfprothyrum2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Prothyrum2State {
        posts = null
        canopyMm = 0
        postsSet = false
        canopySet = false
        degraded = false
        reason = null
        stage = Shelfprothyrum2Stage.Empty
        lastMark = Shelfprothyrum2Mark.PLAIN
        return publish()
    }

    /** 门庭感：柱数/10×0.45 + 雨棚宽/1600×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun portalOf(): Float {
        val postPart = (posts ?: 0).toFloat() / 10f * WEIGHT_POST
        val canopyPart = canopyMm.toFloat() / 1600f * WEIGHT_CANOPY
        val raw = min(1f, postPart + canopyPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 光秃：雨棚宽严格小于 500，且雨棚宽确已设置（判据④）。 */
    private fun bareOf(): Boolean = canopySet && canopyMm < BARE_BELOW

    private fun refreshStage() {
        if (stage == Shelfprothyrum2Stage.Failed) {
            return
        }
        stage = when {
            !postsSet -> Shelfprothyrum2Stage.Empty
            degraded -> Shelfprothyrum2Stage.Degraded
            else -> Shelfprothyrum2Stage.Ready
        }
    }

    private fun reject(): Prothyrum2State {
        lastMark = Shelfprothyrum2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfprothyrum2Stage.Failed
        lastMark = Shelfprothyrum2Mark.INVALID
    }

    private fun publish(): Prothyrum2State {
        val spec = Prothyrum2Spec(posts = posts ?: 0, canopyMm = canopyMm)
        state = Prothyrum2State(spec = spec, portal = portalOf(), bare = bareOf())
        return state
    }
}
