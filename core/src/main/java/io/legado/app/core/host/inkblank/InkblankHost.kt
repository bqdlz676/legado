package io.legado.app.core.host.inkblank

/**
 * 空态评估宿主（纯 JVM 整数参数；为什么这样做：事件进、快照出，三类空态归因的优先级
 * 与文案键 / 建议键收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统
 * 时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① particleCount == 0 → 文案键 ink.blank.zero_particles。
 * - ② strength == 0 → 文案键 ink.blank.zero_strength。
 * - ③ width × height < TINY_AREA → 文案键 ink.blank.tiny_canvas。
 * - ④ 优先级：粒子数为 0 > 强度为 0 > 画布过小 > 无空态。
 * - ⑤ 任一参数为负落 Failed；不做静默兜底。
 * - ⑥ 四态 Ready（无空态）/ Degraded（命中兜底文案）/ Empty（未评估）/ Failed（非法输入）。
 */
class InkblankHost {

    private companion object {
        /** 画布面积过小阈值（判据③）。 */
        const val TINY_AREA = 100
    }

    /** 当前评估快照（不可变，外部只读）。 */
    var state: InkblankState = InkblankState(
        reason = InkblankReason.NONE,
        copyKey = "ink.blank.none",
        hintKey = "ink.blank.none.hint",
        particleCount = 0,
        strength = 0,
        canvasArea = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkblankStage = InkblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkblankMark = InkblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkblankStats = InkblankStats.Empty
        private set

    /** 是否已评估过；未评估落 Empty（判据⑥）。 */
    private var hasAssessed: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastParticles: Int = 0
    private var lastStrength: Int = 0
    private var lastWidth: Int = 0
    private var lastHeight: Int = 0

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkblankEvent): InkblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkblankEvent.Assess -> onAssess(event.particleCount, event.strength, event.width, event.height)
            InkblankEvent.Reset -> onReset()
        }
    }

    private fun onAssess(particleCount: Int, strength: Int, width: Int, height: Int): InkblankState {
        if (stage == InkblankStage.Failed) {
            return reject()
        }
        if (particleCount < 0 || strength < 0 || width < 0 || height < 0) {
            return fail("评估参数含负值：$particleCount / $strength / $width / $height")
        }

        val reason = when {
            particleCount == 0 -> InkblankReason.ZERO_PARTICLES
            strength == 0 -> InkblankReason.ZERO_STRENGTH
            width * height < TINY_AREA -> InkblankReason.TINY_CANVAS
            else -> InkblankReason.NONE
        }
        val copyKey = copyKeyFor(reason)
        val hintKey = hintKeyFor(reason)
        val area = width * height

        val idempotent = hasLast && lastParticles == particleCount && lastStrength == strength &&
            lastWidth == width && lastHeight == height
        hasLast = true
        lastParticles = particleCount
        lastStrength = strength
        lastWidth = width
        lastHeight = height

        val fallback = reason != InkblankReason.NONE
        if (fallback) {
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        }
        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkblankMark.IDEMPOTENT
            }
            else -> lastMark = InkblankMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        hasAssessed = true
        stage = if (fallback) InkblankStage.Degraded else InkblankStage.Ready
        publish(reason, copyKey, hintKey, particleCount, strength, area)
        return state
    }

    private fun onReset(): InkblankState {
        hasAssessed = false
        hasLast = false
        stage = InkblankStage.Empty
        reason = ""
        lastMark = InkblankMark.PLAIN
        publish(InkblankReason.NONE, "ink.blank.none", "ink.blank.none.hint", 0, 0, 0)
        return state
    }

    /** 归因 → 文案键映射（判据①②③）。 */
    private fun copyKeyFor(reason: InkblankReason): String = when (reason) {
        InkblankReason.ZERO_PARTICLES -> "ink.blank.zero_particles"
        InkblankReason.ZERO_STRENGTH -> "ink.blank.zero_strength"
        InkblankReason.TINY_CANVAS -> "ink.blank.tiny_canvas"
        InkblankReason.NONE -> "ink.blank.none"
    }

    /** 归因 → 建议键映射（判据①②③）。 */
    private fun hintKeyFor(reason: InkblankReason): String = when (reason) {
        InkblankReason.ZERO_PARTICLES -> "ink.blank.zero_particles.hint"
        InkblankReason.ZERO_STRENGTH -> "ink.blank.zero_strength.hint"
        InkblankReason.TINY_CANVAS -> "ink.blank.tiny_canvas.hint"
        InkblankReason.NONE -> "ink.blank.none.hint"
    }

    private fun reject(): InkblankState {
        lastMark = InkblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(message: String): InkblankState {
        stage = InkblankStage.Failed
        reason = message
        lastMark = InkblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun publish(
        reason: InkblankReason,
        copyKey: String,
        hintKey: String,
        particleCount: Int,
        strength: Int,
        canvasArea: Int,
    ) {
        state = InkblankState(
            reason = reason,
            copyKey = copyKey,
            hintKey = hintKey,
            particleCount = particleCount,
            strength = strength,
            canvasArea = canvasArea,
        )
    }
}
