package io.legado.app.core.host.inkfade

/**
 * 墨晕衰减宿主（纯 JVM 整数参数；为什么这样做：事件进、快照出，半径钳位、流逝时长与
 * 当前半径 / 不透明度折算收口在本类，接线侧只能发事件不能就地改状态；适用条件：不自行
 * 取系统钟，出生时刻与当前时刻一律由事件入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 初始半径钳到 [RADIUS_MIN, RADIUS_MAX]，越界计 clamped。
 * - ② elapsedMs = nowMs − bornAtMs；nowMs 早于出生时刻（倒流）钳到 0，计 clamped。
 * - ③ 当前半径 = initialRadius × remaining / FADE_MS，整数折算。
 * - ④ 不透明度 = OPACITY_MAX × remaining / FADE_MS，钳到 [0, 1000]。
 * - ⑤ elapsedMs ≥ FADE_MS 时 expired=true，半径与不透明度归零。
 * - ⑥ 四态 Ready / Degraded（clamped 或倒流）/ Empty（未开始）/ Failed（硬边界非法）。
 */
class InkfadeHost {

    private companion object {
        /** 初始半径下限（判据①）。 */
        const val RADIUS_MIN = 1

        /** 初始半径上限（判据①）。 */
        const val RADIUS_MAX = 2000

        /** 全程衰减时长（毫秒）（判据③④⑤）。 */
        const val FADE_MS = 2000L

        /** 不透明度满值（判据④）。 */
        const val OPACITY_MAX = 1000

        /** 半径硬边界：超出即 Failed（判据⑥）。 */
        const val HARD_RADIUS = 1_000_000
    }

    /** 当前墨晕快照（不可变，外部只读）。 */
    var state: FadeState = FadeState(
        initialRadius = 0,
        bornAtMs = 0L,
        elapsedMs = 0L,
        radius = 0,
        opacity = 0,
        expired = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkfadeStage = InkfadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkfadeMark = InkfadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkfadeStats = InkfadeStats.Empty
        private set

    /** 是否已开始墨晕；未开始落 Empty（判据⑥）。 */
    private var hasFade: Boolean = false

    /** 降级置位：发生过 clamped / 倒流即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastRadius: Int = 0
    private var lastBorn: Long = 0L

    /** 当前钳位后规格与最近一步折算结果。 */
    private var safeRadius: Int = 0
    private var safeBorn: Long = 0L
    private var lastElapsed: Long = 0L
    private var lastRadiusNow: Int = 0
    private var lastOpacity: Int = 0
    private var expired: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkfadeEvent): FadeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkfadeEvent.StartFade -> onStart(event.initialRadius, event.bornAtMs)
            is InkfadeEvent.Tick -> onTick(event.nowMs)
            InkfadeEvent.Reset -> onReset()
        }
    }

    private fun onStart(initialRadius: Int, bornAtMs: Long): FadeState {
        if (stage == InkfadeStage.Failed) {
            return reject()
        }
        if (Math.abs(initialRadius) > HARD_RADIUS) {
            return fail("初始半径超出硬边界：$initialRadius")
        }

        val clamped = initialRadius < RADIUS_MIN || initialRadius > RADIUS_MAX
        safeRadius = initialRadius.coerceIn(RADIUS_MIN, RADIUS_MAX)
        safeBorn = bornAtMs

        val idempotent = hasLast && lastRadius == initialRadius && lastBorn == bornAtMs
        hasLast = true
        lastRadius = initialRadius
        lastBorn = bornAtMs

        lastElapsed = 0L
        lastRadiusNow = safeRadius
        lastOpacity = OPACITY_MAX
        expired = false
        hasFade = true
        degraded = degraded || clamped

        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkfadeMark.IDEMPOTENT
            }
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkfadeMark.CLAMPED
            }
            else -> lastMark = InkfadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTick(nowMs: Long): FadeState {
        if (stage == InkfadeStage.Failed) {
            return reject()
        }
        if (!hasFade) {
            return reject()
        }

        val rawElapsed = nowMs - safeBorn
        val reversed = rawElapsed < 0L
        val elapsed = if (reversed) 0L else rawElapsed
        val remaining = (FADE_MS - elapsed).coerceAtLeast(0L)
        lastElapsed = elapsed
        lastRadiusNow = (safeRadius * remaining / FADE_MS).toInt()
        lastOpacity = (OPACITY_MAX * remaining / FADE_MS).toInt().coerceIn(0, OPACITY_MAX)
        expired = elapsed >= FADE_MS

        if (reversed) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkfadeMark.CLAMPED
        } else {
            lastMark = InkfadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, tickCount = stats.tickCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): FadeState {
        hasFade = false
        degraded = false
        hasLast = false
        safeRadius = 0
        safeBorn = 0L
        lastElapsed = 0L
        lastRadiusNow = 0
        lastOpacity = 0
        expired = false
        stage = InkfadeStage.Empty
        reason = ""
        lastMark = InkfadeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkfadeStage.Failed) {
            return
        }
        stage = when {
            !hasFade -> InkfadeStage.Empty
            degraded -> InkfadeStage.Degraded
            else -> InkfadeStage.Ready
        }
    }

    private fun reject(): FadeState {
        lastMark = InkfadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): FadeState {
        stage = InkfadeStage.Failed
        reason = message
        lastMark = InkfadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): FadeState {
        state = FadeState(
            initialRadius = safeRadius,
            bornAtMs = safeBorn,
            elapsedMs = lastElapsed,
            radius = lastRadiusNow,
            opacity = lastOpacity,
            expired = expired,
        )
        return state
    }
}
