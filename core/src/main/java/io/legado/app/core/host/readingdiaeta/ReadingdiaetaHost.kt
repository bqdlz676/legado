package io.legado.app.core.host.readingdiaeta

import kotlin.math.min

/**
 * 日间小屋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，窗数 / 遮阳钳制、
 * 昼读照度折算与眩光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① windows 钳到 [1, 8]，越界计 clamped。
 * - ② shadePct 钳到 [0, 100]，越界计 clamped。
 * - ③ luminance = min(1, 窗数/8×0.6 + (100-遮阳)/100×0.4)，再钳到 [0, 1]。
 * - ④ luminance > 0.85 时 glare=true，计 glare。
 * - ⑤ 同窗同遮阳幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / glare）/ Empty（未设窗数）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingdiaetaHost {

    private companion object {

        /** 窗数下限（判据①）。 */
        const val WIN_MIN = 1

        /** 窗数上限（判据①）。 */
        const val WIN_MAX = 8

        /** 窗数折算基准：8 窗时窗数项为 1（判据③）。 */
        const val WIN_BASE = 8f

        /** 窗数项权重（判据③）。 */
        const val WIN_WEIGHT = 0.6f

        /** 遮阳百分比下限（判据②）。 */
        const val SHADE_MIN = 0

        /** 遮阳百分比上限（判据②）。 */
        const val SHADE_MAX = 100

        /** 遮阳折算基准：100% 遮阳时透光项为 0（判据③）。 */
        const val SHADE_BASE = 100f

        /** 透光项权重（判据③）。 */
        const val SHADE_WEIGHT = 0.4f

        /** 眩光闸门：照度严格大于 0.85 才计入眩光（判据④）。 */
        const val GLARE_GATE = 0.85f

        /** 照度下限（判据③）。 */
        const val LUM_MIN = 0f

        /** 照度上限（判据③）。 */
        const val LUM_MAX = 1f
    }

    /** 当前小屋快照（不可变，外部只读）。 */
    var state: DiaetaState = DiaetaState(
        spec = DiaetaSpec(windows = WIN_MIN, shadePct = SHADE_MIN),
        luminance = 0f,
        glare = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingdiaetaStage = ReadingdiaetaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingdiaetaMark = ReadingdiaetaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingdiaetaStats = ReadingdiaetaStats.Empty
        private set

    /** 当前窗数（已钳制）。 */
    private var windows: Int = WIN_MIN

    /** 当前遮阳百分比（已钳制）。 */
    private var shade: Int = SHADE_MIN

    /** 是否已设窗数（判据⑥ Empty 口径）。 */
    private var windowsKnown: Boolean = false

    /** 当前眩光标记（快照回读）。 */
    private var glare: Boolean = false

    /** 当前昼读照度（快照回读）。 */
    private var luminance: Float = 0f

    /** 上一条原始窗数；用于判据⑤幂等比对。 */
    private var rawWindows: Int? = null

    /** 上一条原始遮阳；用于判据⑤幂等比对。 */
    private var rawShade: Int? = null

    /** 降级置位：发生过 clamped / glare 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingdiaetaEvent): DiaetaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingdiaetaEvent.SetWindows -> onSetWindows(event.n)
            is ReadingdiaetaEvent.SetShade -> onSetShade(event.pct)
            ReadingdiaetaEvent.Reset -> onReset()
        }
    }

    private fun onSetWindows(n: Int): DiaetaState {
        if (stage == ReadingdiaetaStage.Failed) {
            return reject()
        }
        windowsKnown = true

        // 判据⑤：连续同窗同遮阳幂等，早退不改状态，避免重复累加眩光 / 钳制计数。
        val idempotent = rawWindows != null && rawWindows == n && rawShade != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiaetaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WIN_MIN || n > WIN_MAX
        windows = n.coerceIn(WIN_MIN, WIN_MAX)
        rawWindows = n

        recomputeLuminance()
        // 眩光仅在由非眩光转入眩光时计一次；持续眩光或回落不重复累加。
        val nowGlare = luminance > GLARE_GATE
        if (nowGlare && !glare) {
            stats = stats.copy(glareCount = stats.glareCount + 1)
        }
        glare = nowGlare
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingdiaetaMark.CLAMPED
            }
            glare -> {
                degraded = true
                lastMark = ReadingdiaetaMark.GLARE
            }
            else -> lastMark = ReadingdiaetaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetShade(pct: Int): DiaetaState {
        if (stage == ReadingdiaetaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设窗数时遮阳上报被拒，快照保持 Empty。
        if (!windowsKnown) {
            return reject()
        }

        // 判据⑤：连续同遮阳同窗幂等，早退不改状态。
        val idempotent = rawWindows != null && rawShade != null && rawShade == pct
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiaetaMark.IDEMPOTENT
            return publish()
        }

        val clamped = pct < SHADE_MIN || pct > SHADE_MAX
        shade = pct.coerceIn(SHADE_MIN, SHADE_MAX)
        rawShade = pct

        recomputeLuminance()
        val nowGlare = luminance > GLARE_GATE
        if (nowGlare && !glare) {
            stats = stats.copy(glareCount = stats.glareCount + 1)
        }
        glare = nowGlare
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingdiaetaMark.CLAMPED
            }
            glare -> {
                degraded = true
                lastMark = ReadingdiaetaMark.GLARE
            }
            else -> lastMark = ReadingdiaetaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：luminance = min(1, 窗数/8×0.6 + (100-遮阳)/100×0.4)，再钳到 [0, 1]。 */
    private fun recomputeLuminance() {
        val winPart = windows.toFloat() / WIN_BASE * WIN_WEIGHT
        val shadePart = (SHADE_MAX - shade).toFloat() / SHADE_BASE * SHADE_WEIGHT
        val rawLuminance = winPart + shadePart
        luminance = min(LUM_MAX, rawLuminance.coerceIn(LUM_MIN, LUM_MAX))
    }

    private fun onReset(): DiaetaState {
        windows = WIN_MIN
        shade = SHADE_MIN
        windowsKnown = false
        glare = false
        luminance = 0f
        rawWindows = null
        rawShade = null
        degraded = false
        stage = ReadingdiaetaStage.Empty
        reason = null
        lastMark = ReadingdiaetaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingdiaetaStage.Failed) {
            return
        }
        stage = when {
            !windowsKnown -> ReadingdiaetaStage.Empty
            degraded -> ReadingdiaetaStage.Degraded
            else -> ReadingdiaetaStage.Ready
        }
    }

    private fun reject(): DiaetaState {
        lastMark = ReadingdiaetaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = ReadingdiaetaStage.Failed
        lastMark = ReadingdiaetaMark.INVALID
    }

    private fun publish(): DiaetaState {
        state = DiaetaState(
            spec = DiaetaSpec(windows = windows, shadePct = shade),
            luminance = luminance,
            glare = glare,
        )
        return state
    }
}
