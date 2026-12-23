package io.legado.app.core.host.inkrealgar

import kotlin.math.min

/**
 * 雄黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雄黄量与酒研比
 * 钳制、橙红明度折算与析晶判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① realgarG 钳到 [0, 60]，越界计 clamped。
 * - ② wineRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ brightness = min(1, 雄黄/60×0.7 + 酒研比×0.3)，钳到 [0, 1]。
 * - ④ wineRatio < 0.15 时 crystallized=true，计 crystallized；析晶归属酒研比维度，
 *   需两维齐套后判定，且只在 false→true 跃迁时落一次账。
 * - ⑤ 同雄黄同酒研比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / crystallized）/ Empty（未设雄黄）/ Failed。
 */
class InkrealgarHost {

    private companion object {
        /** 雄黄量下限（判据①）。 */
        const val RG_MIN = 0f

        /** 雄黄量上限（判据①）。 */
        const val RG_MAX = 60f

        /** 酒研比下限（判据②）。 */
        const val WINE_MIN = 0f

        /** 酒研比上限（判据②）。 */
        const val WINE_MAX = 1f

        /** 雄黄折算分母：满明度对应雄黄 60g（判据③）。 */
        const val RG_BASE = 60f

        /** 雄黄权重（判据③）。 */
        const val RG_WEIGHT = 0.7f

        /** 酒研比权重（判据③）。 */
        const val WINE_WEIGHT = 0.3f

        /** 明度归一上限（判据③）。 */
        const val BRIGHT_MAX = 1f

        /** 析晶阈值：酒研比严格小于该值判析晶（判据④）。 */
        const val CRYST_GATE = 0.15f
    }

    /** 当前雄黄墨快照（不可变，外部只读）。 */
    var state: RealgarState = RealgarState(
        spec = RealgarSpec(realgarG = RG_MIN, wineRatio = WINE_MIN),
        brightness = 0f,
        crystallized = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkrealgarStage = InkrealgarStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkrealgarMark = InkrealgarMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkrealgarStats = InkrealgarStats.Empty
        private set

    /** 当前雄黄量（已钳制）。 */
    private var realgarG: Float = RG_MIN

    /** 当前酒研比（已钳制）。 */
    private var wineRatio: Float = WINE_MIN

    /** 是否已设雄黄量（判据⑥ Empty 口径）。 */
    private var realgarKnown: Boolean = false

    /** 酒研比是否已上报；析晶判定需两维齐套（判据④）。 */
    private var wineSet: Boolean = false

    /** 当前析晶标记（快照回读）。 */
    private var crystallized: Boolean = false

    /** 当前橙红明度（快照回读）。 */
    private var brightness: Float = 0f

    /** 上一条原始雄黄量；用于判据⑤幂等比对。 */
    private var rawRealgar: Float? = null

    /** 上一条原始酒研比；用于判据⑤幂等比对。 */
    private var rawWine: Float? = null

    /** 降级置位：发生过 clamped / crystallized 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkrealgarEvent): RealgarState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkrealgarEvent.SetRealgar -> onSetRealgar(event.g)
            is InkrealgarEvent.SetWine -> onSetWine(event.r)
            InkrealgarEvent.Reset -> onReset()
        }
    }

    private fun onSetRealgar(g: Float): RealgarState {
        if (stage == InkrealgarStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("雄黄量非有限值：$g")
            return state
        }
        realgarKnown = true

        val clamped = g < RG_MIN || g > RG_MAX
        realgarG = g.coerceIn(RG_MIN, RG_MAX)
        // 判据⑤：另一维度未设时按本维度重复口径计幂等；已设则须两维都与上次原始入参一致。
        val idempotent = rawRealgar != null && rawRealgar == g && (rawWine == null || rawWine == wineRatio)
        rawRealgar = g

        // 判据④：析晶归属酒研比维度；次维未上报时不据默认零值误置析晶 / 降级锁存。
        val wasCryst = crystallized
        val crystNow = wineSet && wineRatio < CRYST_GATE
        crystallized = crystNow
        recomputeBrightness()

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkrealgarMark.CLAMPED
            }
            crystNow -> {
                degraded = true
                if (!wasCryst) {
                    stats = stats.copy(crystallizedCount = stats.crystallizedCount + 1)
                }
                lastMark = InkrealgarMark.CRYSTALLIZED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkrealgarMark.IDEMPOTENT
            }
            else -> lastMark = InkrealgarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWine(r: Float): RealgarState {
        if (stage == InkrealgarStage.Failed) {
            return reject()
        }
        // 判据⑥：未设雄黄时酒研比上报被拒，快照保持 Empty。
        if (!realgarKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("酒研比非有限值：$r")
            return state
        }

        val clamped = r < WINE_MIN || r > WINE_MAX
        wineRatio = r.coerceIn(WINE_MIN, WINE_MAX)
        wineSet = true
        val idempotent = rawWine != null && rawWine == r && (rawRealgar == null || rawRealgar == realgarG)
        rawWine = r

        val wasCryst = crystallized
        val crystNow = wineRatio < CRYST_GATE
        crystallized = crystNow
        recomputeBrightness()

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkrealgarMark.CLAMPED
            }
            crystNow -> {
                degraded = true
                if (!wasCryst) {
                    stats = stats.copy(crystallizedCount = stats.crystallizedCount + 1)
                }
                lastMark = InkrealgarMark.CRYSTALLIZED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkrealgarMark.IDEMPOTENT
            }
            else -> lastMark = InkrealgarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): RealgarState {
        realgarG = RG_MIN
        wineRatio = WINE_MIN
        realgarKnown = false
        wineSet = false
        crystallized = false
        brightness = 0f
        rawRealgar = null
        rawWine = null
        degraded = false
        stage = InkrealgarStage.Empty
        reason = null
        lastMark = InkrealgarMark.PLAIN
        return publish()
    }

    /** 判据③：明度 = min(1, 雄黄/60×0.7 + 酒研比×0.3)，再钳到 [0, 1]。 */
    private fun recomputeBrightness() {
        val rgarRatio = realgarG / RG_BASE
        val raw = rgarRatio * RG_WEIGHT + wineRatio * WINE_WEIGHT
        brightness = min(BRIGHT_MAX, raw.coerceIn(0f, BRIGHT_MAX))
    }

    private fun refreshStage() {
        if (stage == InkrealgarStage.Failed) {
            return
        }
        stage = when {
            !realgarKnown -> InkrealgarStage.Empty
            degraded -> InkrealgarStage.Degraded
            else -> InkrealgarStage.Ready
        }
    }

    private fun reject(): RealgarState {
        lastMark = InkrealgarMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkrealgarStage.Failed
        lastMark = InkrealgarMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): RealgarState {
        // 空态派生量回零：未设雄黄时不按钳制下限默认值重算明度。
        val currentBrightness = if (realgarKnown) brightness else 0f
        state = RealgarState(
            spec = RealgarSpec(realgarG = realgarG, wineRatio = wineRatio),
            brightness = currentBrightness,
            crystallized = realgarKnown && crystallized,
        )
        return state
    }
}
