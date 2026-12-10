package io.legado.app.core.host.ribbonclip

/**
 * 绸夹状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，夹持力估算、夹伤判定与建议开口
 * 公式及钳位回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① thickness <= 0 判非法输入，进 Failed。
 * - ② opening 钳到 [1, 400]，非正计 invalid，越上界计 clamped。
 * - ③ 夹持力：挤压段 300 + 挤压量 * 40，松旷段 100 - 松旷量 * 5，钳到 [0, 1000]。
 * - ④ 夹伤判据：force > 900；松脱判据：force < 200。
 * - ⑤ 建议开口：夹伤按超出量放宽，松脱按缺口收窄，安全区维持现值。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed；包间互不 import。
 */
class RibbonclipHost {

    private companion object {
        /** 松脱力下限：低于此值视为夹不牢（判据④）。 */
        const val FORCE_LOOSE = 200

        /** 夹伤力上限：高于此值视为夹伤（判据④）。 */
        const val FORCE_HURT = 900

        /** 挤压段基础力。 */
        const val BASE_SQUEEZE = 300

        /** 松旷段基础力。 */
        const val BASE_SLACK = 100

        /** 每单位挤压量的力增量。 */
        const val SQUEEZE_K = 40

        /** 每单位松旷量的力减量。 */
        const val SLACK_K = 5

        /** 力值下限。 */
        const val FORCE_MIN = 0

        /** 力值上限（判据③）。 */
        const val FORCE_MAX = 1000

        /** 开口下限（px）。 */
        const val OPEN_MIN = 1

        /** 开口上限（px）。 */
        const val OPEN_MAX = 400
    }

    /** 当前夹持评估快照（不可变，外部只读）。 */
    var state: RibbonclipState = RibbonclipState(
        spec = RibbonclipSpec(opening = 0, thickness = 0),
        force = 0,
        injured = false,
        loose = false,
        safe = false,
        suggestedOpening = 0,
        clamped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonclipStage = RibbonclipStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonclipMark = RibbonclipMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonclipStats = RibbonclipStats.Empty
        private set

    /** 是否已试夹；未试夹落 Empty（判据⑥）。 */
    private var fitted: Boolean = false

    /** 当前归一后的开口。 */
    private var opening: Int = 0

    /** 当前被夹书厚。 */
    private var thickness: Int = 0

    /** 降级置位：发生过 clamped / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonclipEvent): RibbonclipState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonclipEvent.Fit -> onFit(event.opening, event.thickness, event.nowMs)
            is RibbonclipEvent.TuneOpening -> onTune(event.opening, event.nowMs)
            RibbonclipEvent.Reset -> onReset()
        }
    }

    private fun onFit(openIn: Int, thickIn: Int, nowMs: Long): RibbonclipState {
        if (stage == RibbonclipStage.Failed) {
            return reject()
        }
        if (thickIn <= 0) {
            fail("被夹书厚必须为正：$thickIn")
            return state
        }

        val invalid = openIn <= 0
        val upperClamped = openIn > OPEN_MAX
        val o = openIn.coerceIn(OPEN_MIN, OPEN_MAX)
        if (fitted && o == opening && thickIn == thickness) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonclipMark.IDEMPOTENT
            return publish()
        }

        opening = o
        thickness = thickIn
        fitted = true
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (upperClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            invalid -> RibbonclipMark.INVALID
            upperClamped -> RibbonclipMark.CLAMPED
            else -> RibbonclipMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onTune(openIn: Int, nowMs: Long): RibbonclipState {
        if (stage == RibbonclipStage.Failed) {
            return reject()
        }
        if (!fitted) {
            return reject()
        }

        val invalid = openIn <= 0
        val upperClamped = openIn > OPEN_MAX
        val o = openIn.coerceIn(OPEN_MIN, OPEN_MAX)
        if (!invalid && !upperClamped && o == opening) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonclipMark.IDEMPOTENT
            return publish()
        }

        opening = o
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (upperClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            invalid -> RibbonclipMark.INVALID
            upperClamped -> RibbonclipMark.CLAMPED
            else -> RibbonclipMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    /** 夹持力、伤脱判定与建议开口自规格推出（判据③④⑤）；向上取整仅在分子为正时调用，分母为常量。 */
    private fun recompute() {
        val compression = thickness - opening
        val raw = if (compression >= 0) {
            BASE_SQUEEZE + compression * SQUEEZE_K
        } else {
            BASE_SLACK + compression * SLACK_K
        }
        val force = raw.coerceIn(FORCE_MIN, FORCE_MAX)
        val injured = force > FORCE_HURT
        val loose = force < FORCE_LOOSE
        val safe = !injured && !loose
        val suggested = when {
            injured -> thickness + ceilDiv(force - FORCE_HURT, SQUEEZE_K)
            loose -> thickness - ceilDiv(FORCE_LOOSE - force, SLACK_K)
            else -> opening
        }.coerceIn(OPEN_MIN, OPEN_MAX)
        state = state.copy(
            force = force,
            injured = injured,
            loose = loose,
            safe = safe,
            suggestedOpening = suggested,
        )
    }

    /** 正整数向上取整：a > 0，b > 0，避免整除向下取整把补偿量算少。 */
    private fun ceilDiv(a: Int, b: Int): Int = (a + b - 1) / b

    private fun onReset(): RibbonclipState {
        fitted = false
        opening = 0
        thickness = 0
        degraded = false
        stage = RibbonclipStage.Empty
        reason = ""
        lastMark = RibbonclipMark.PLAIN
        state = RibbonclipState(
            spec = RibbonclipSpec(opening = 0, thickness = 0),
            force = 0,
            injured = false,
            loose = false,
            safe = false,
            suggestedOpening = 0,
            clamped = false,
        )
        return state
    }

    private fun refreshStage() {
        if (stage == RibbonclipStage.Failed) {
            return
        }
        stage = when {
            !fitted -> RibbonclipStage.Empty
            degraded -> RibbonclipStage.Degraded
            else -> RibbonclipStage.Ready
        }
    }

    private fun reject(): RibbonclipState {
        lastMark = RibbonclipMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonclipStage.Failed
        lastMark = RibbonclipMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): RibbonclipState {
        state = RibbonclipState(
            spec = RibbonclipSpec(opening = opening, thickness = thickness),
            force = state.force,
            injured = state.injured,
            loose = state.loose,
            safe = state.safe,
            suggestedOpening = state.suggestedOpening,
            clamped = degraded,
        )
        return state
    }
}
