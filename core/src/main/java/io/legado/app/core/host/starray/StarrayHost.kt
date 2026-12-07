package io.legado.app.core.host.starray

/**
 * 射线宿主（纯 JVM 整数描边参数，不做渲染；为什么这样做：事件进、快照出，射线数 /
 * 半径 / 笔宽的钳位与步长、糊角判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不取随机、不碰平台类型，时间一律由调用方入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 射线数 rays 钳到 [RAY_MIN, RAY_MAX]，越界计 clamped。
 * - ② 半径 radius 钳到 [RADIUS_MIN, RADIUS_MAX]，越界计 clamped。
 * - ③ 笔宽 penWidth 钳到 [PEN_MIN, PEN_MAX]，越界计 clamped；负值落 Failed。
 * - ④ 每射步长 stepLen = radius / rays（整除，rays 钳位后至少 1，不除零）。
 * - ⑤ 糊角：笔宽 > radius / 4；建议笔宽 = min(笔宽, radius / 4)，至少 1。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed。
 */
class StarrayHost {

    private companion object {
        /** 射线数下限（判据①）。 */
        const val RAY_MIN = 1

        /** 射线数上限（判据①）。 */
        const val RAY_MAX = 64

        /** 半径下限（判据②）。 */
        const val RADIUS_MIN = 8

        /** 半径上限（判据②）。 */
        const val RADIUS_MAX = 2000

        /** 笔宽下限（判据③）。 */
        const val PEN_MIN = 1

        /** 笔宽上限（判据③）。 */
        const val PEN_MAX = 200

        /** 糊角判定的半径分母（判据⑤）。 */
        const val BLUR_DIVISOR = 4
    }

    /** 当前射线快照（不可变，外部只读）。 */
    var state: RayState = RayState(
        spec = RaySpec(rays = 0, radius = 0, penWidth = 0),
        strokes = emptyList(),
        stepLen = 0,
        blurred = false,
        suggestedPen = 0,
        clamped = false,
        idempotent = false,
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: StarrayStage = StarrayStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StarrayMark = StarrayMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: StarrayStats = StarrayStats.Empty
        private set

    /** 是否已提交过射线；未提交落 Empty。 */
    private var hasRay: Boolean = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastRays: Int = 0
    private var lastRadius: Int = 0
    private var lastPen: Int = 0

    /** 当前钳位后规格与描边表。 */
    private var safeSpec: RaySpec = RaySpec(rays = 0, radius = 0, penWidth = 0)
    private var strokes: List<RayStroke> = emptyList()
    private var safeStep: Int = 0
    private var safeBlurred: Boolean = false
    private var safeSuggested: Int = 0

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StarrayEvent): RayState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StarrayEvent.SetRay -> onSetRay(event.rays, event.radius, event.penWidth, event.nowMs)
            StarrayEvent.Reset -> onReset()
        }
    }

    private fun onSetRay(rays: Int, radius: Int, penWidth: Int, nowMs: Long): RayState {
        if (stage == StarrayStage.Failed) {
            return reject()
        }
        if (rays < 0 || radius < 0 || penWidth < 0) {
            return fail("射线数 / 半径 / 笔宽为负：rays=$rays radius=$radius pen=$penWidth")
        }

        val raysClamped = rays < RAY_MIN || rays > RAY_MAX
        val radiusClamped = radius < RADIUS_MIN || radius > RADIUS_MAX
        val penClamped = penWidth < PEN_MIN || penWidth > PEN_MAX
        val clamped = raysClamped || radiusClamped || penClamped

        val safeRays = rays.coerceIn(RAY_MIN, RAY_MAX)
        val safeRadius = radius.coerceIn(RADIUS_MIN, RADIUS_MAX)
        val safePen = penWidth.coerceIn(PEN_MIN, PEN_MAX)

        val idempotent = hasLast && lastRays == rays && lastRadius == radius && lastPen == penWidth
        hasLast = true
        lastRays = rays
        lastRadius = radius
        lastPen = penWidth

        val quarter = safeRadius / BLUR_DIVISOR
        safeStep = safeRadius / safeRays
        safeBlurred = safePen > quarter
        safeSuggested = if (safePen > quarter) quarter else safePen
        safeSuggested = safeSuggested.coerceAtLeast(PEN_MIN)

        safeSpec = RaySpec(rays = safeRays, radius = safeRadius, penWidth = safePen)
        strokes = buildStrokes(safeRays, safeStep, safePen, safeBlurred)
        hasRay = true
        degraded = degraded || clamped

        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = StarrayMark.IDEMPOTENT
            }
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = StarrayMark.CLAMPED
            }
            else -> lastMark = StarrayMark.PLAIN
        }
        val blurredAdd = if (safeBlurred) safeRays else 0
        stats = stats.copy(
            successCount = stats.successCount + 1,
            rayTotal = stats.rayTotal + strokes.size,
            blurredCount = stats.blurredCount + blurredAdd,
        )
        refreshStage()
        return publish(clamped = clamped, idempotent = idempotent, nowMs = nowMs)
    }

    private fun onReset(): RayState {
        hasRay = false
        degraded = false
        hasLast = false
        strokes = emptyList()
        safeSpec = RaySpec(rays = 0, radius = 0, penWidth = 0)
        safeStep = 0
        safeBlurred = false
        safeSuggested = 0
        stage = StarrayStage.Empty
        reason = ""
        lastMark = StarrayMark.PLAIN
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    /** 按均分角表生成每射描边记录（判据④⑤）。 */
    private fun buildStrokes(
        rays: Int,
        step: Int,
        pen: Int,
        blurred: Boolean,
    ): List<RayStroke> {
        val out = ArrayList<RayStroke>(rays)
        for (i in 0 until rays) {
            val angle = ((i * 360) / rays) % 360
            out.add(
                RayStroke(
                    index = i,
                    angleDeg = angle,
                    stepLen = step,
                    penWidth = pen,
                    blurred = blurred,
                ),
            )
        }
        return out
    }

    private fun refreshStage() {
        if (stage == StarrayStage.Failed) {
            return
        }
        stage = when {
            !hasRay -> StarrayStage.Empty
            degraded -> StarrayStage.Degraded
            else -> StarrayStage.Ready
        }
    }

    private fun reject(): RayState {
        lastMark = StarrayMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun fail(message: String): RayState {
        stage = StarrayStage.Failed
        reason = message
        lastMark = StarrayMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun publish(clamped: Boolean, idempotent: Boolean, nowMs: Long): RayState {
        state = RayState(
            spec = safeSpec,
            strokes = strokes,
            stepLen = safeStep,
            blurred = safeBlurred,
            suggestedPen = safeSuggested,
            clamped = clamped,
            idempotent = idempotent,
            lastMs = nowMs,
        )
        return state
    }
}
