package io.legado.app.core.host.inkgallnut

import io.legado.app.core.host.inkgallnut.GallnutSpec
import io.legado.app.core.host.inkgallnut.GallnutState
import io.legado.app.core.host.inkgallnut.InkgallnutEvent
import io.legado.app.core.host.inkgallnut.InkgallnutMark
import io.legado.app.core.host.inkgallnut.InkgallnutStage
import io.legado.app.core.host.inkgallnut.InkgallnutStats
import kotlin.math.min

/**
 * 五倍子墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倍子量 / 铁盐比钳制、
 * 沉着度折算与泛红判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① gallNutG 钳到 [0, 60]，越界计 clamped。
 * - ② ironSaltRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ blackness = min(1, 倍子/60×0.5 + 铁盐比×0.5)，钳到 [0, 1]。
 * - ④ ironSaltRatio > 0.85 且 gallNutG < 20 时 reddish=true，计 reddish。
 * - ⑤ 同倍同铁幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / reddish）/ Empty（未设倍子）/ Failed。
 */
class InkgallnutHost {

    private companion object {
        /** 倍子量下限（克，判据①）。 */
        const val GALL_MIN = 0f

        /** 倍子量上限（克，判据①）。 */
        const val GALL_MAX = 60f

        /** 倍子量折算基准：60g 时倍子项为 1（判据③）。 */
        const val GALL_BASE = 60f

        /** 铁盐比下限（判据②）。 */
        const val IRON_MIN = 0f

        /** 铁盐比上限（判据②）。 */
        const val IRON_MAX = 1f

        /** 倍子项权重（判据③）。 */
        const val GALL_WEIGHT = 0.5f

        /** 铁盐项权重（判据③）。 */
        const val IRON_WEIGHT = 0.5f

        /** 沉着度下限（判据③）。 */
        const val BLACK_MIN = 0f

        /** 沉着度上限（判据③）。 */
        const val BLACK_MAX = 1f

        /** 泛红铁盐闸门：铁盐比严格大于 0.85 才计入（判据④）。 */
        const val REDDISH_IRON_GATE = 0.85f

        /** 泛红倍子闸门：倍子量严格小于 20g 才计入（判据④）。 */
        const val REDDISH_GALL_GATE = 20f
    }

    /** 当前五倍子墨快照（不可变，外部只读）。 */
    var state: GallnutState = GallnutState(
        spec = GallnutSpec(gallNutG = GALL_MIN, ironSaltRatio = IRON_MIN),
        blackness = 0f,
        reddish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkgallnutStage = InkgallnutStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkgallnutMark = InkgallnutMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkgallnutStats = InkgallnutStats.Empty
        private set

    /** 当前倍子量（已钳制）。 */
    private var gall: Float = GALL_MIN

    /** 当前铁盐比（已钳制）。 */
    private var iron: Float = IRON_MIN

    /** 是否已设倍子（判据⑥ Empty 口径）。 */
    private var gallKnown: Boolean = false

    /** 是否已设铁盐；未设前不触发泛红标记，避免空数据误报。 */
    private var ironKnown: Boolean = false

    /** 当前泛红标记（快照回读）。 */
    private var reddish: Boolean = false

    /** 当前沉着度（快照回读）。 */
    private var blackness: Float = 0f

    /** 上一条原始倍子量；用于判据⑤幂等比对。 */
    private var rawGall: Float? = null

    /** 上一条原始铁盐比；用于判据⑤幂等比对。 */
    private var rawIron: Float? = null

    /** 降级置位：发生过 clamped / reddish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkgallnutEvent): GallnutState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkgallnutEvent.SetGallnut -> onSetGallnut(event.g)
            is InkgallnutEvent.SetIron -> onSetIron(event.r)
            InkgallnutEvent.Reset -> onReset()
        }
    }

    private fun onSetGallnut(g: Float): GallnutState {
        if (stage == InkgallnutStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("倍子量非有限值：$g")
            return state
        }
        gallKnown = true

        // 判据⑤：连续同倍同铁幂等，早退不改状态，避免重复累加泛红 / 钳制计数。
        val idempotent = rawGall != null && rawGall == g && rawIron != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgallnutMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GALL_MIN || g > GALL_MAX
        gall = g.coerceIn(GALL_MIN, GALL_MAX)
        rawGall = g

        recomputeBlackness()
        // 泛红由铁盐闸门共同判定：倍子事件只回读快照标记，不重复累计泛红计数，避免同态双计。
        reddish = ironKnown && iron > REDDISH_IRON_GATE && gall < REDDISH_GALL_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkgallnutMark.CLAMPED
        } else {
            lastMark = InkgallnutMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIron(r: Float): GallnutState {
        if (stage == InkgallnutStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("铁盐比非有限值：$r")
            return state
        }
        // 判据⑥：未设倍子时铁盐上报被拒，快照保持 Empty。
        if (!gallKnown) {
            return reject()
        }
        ironKnown = true

        // 判据⑤：连续同铁同倍幂等，早退不改状态。
        val idempotent = rawGall != null && rawIron != null && rawIron == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgallnutMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < IRON_MIN || r > IRON_MAX
        iron = r.coerceIn(IRON_MIN, IRON_MAX)
        rawIron = r

        recomputeBlackness()
        reddish = iron > REDDISH_IRON_GATE && gall < REDDISH_GALL_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgallnutMark.CLAMPED
            }
            reddish -> {
                degraded = true
                stats = stats.copy(reddishCount = stats.reddishCount + 1)
                lastMark = InkgallnutMark.REDDISH
            }
            else -> lastMark = InkgallnutMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉着度 = min(1, 倍子/60×0.5 + 铁盐比×0.5)，再钳到 [0, 1]。 */
    private fun recomputeBlackness() {
        val gallPart = gall / GALL_BASE * GALL_WEIGHT
        val ironPart = iron * IRON_WEIGHT
        val rawBlack = gallPart + ironPart
        blackness = min(BLACK_MAX, rawBlack.coerceIn(BLACK_MIN, BLACK_MAX))
    }

    private fun onReset(): GallnutState {
        gall = GALL_MIN
        iron = IRON_MIN
        gallKnown = false
        ironKnown = false
        reddish = false
        blackness = 0f
        rawGall = null
        rawIron = null
        degraded = false
        stage = InkgallnutStage.Empty
        reason = null
        lastMark = InkgallnutMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkgallnutStage.Failed) {
            return
        }
        stage = when {
            !gallKnown -> InkgallnutStage.Empty
            degraded -> InkgallnutStage.Degraded
            else -> InkgallnutStage.Ready
        }
    }

    private fun reject(): GallnutState {
        lastMark = InkgallnutMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkgallnutStage.Failed
        lastMark = InkgallnutMark.INVALID
    }

    private fun publish(): GallnutState {
        state = GallnutState(
            spec = GallnutSpec(gallNutG = gall, ironSaltRatio = iron),
            blackness = blackness,
            reddish = reddish,
        )
        return state
    }
}
