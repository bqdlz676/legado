package io.legado.app.core.host.sealstamp

/**
 * 落章状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO、不碰平台类型）。
 *
 * 判定口径：
 * - 进度 0–1000 合法，越界落 Failed；面积比例 = 进度平方 / 1000（除法前先判零）。
 * - 印面边长夹紧到 [16, 96]，墨量夹紧到 [0, 1000]，夹紧记 Degraded；负值落 Failed。
 * - 墨色浓度 = 墨量 × (2000 + 进度) / 2000，封顶 1000，封顶记 saturated。
 * - 进度达到 1000 记 completed；时间锚 nowMs 由事件携带，Host 不取系统时钟。
 */
class SealStampHost {

    /** 当前压印结果（不可变，外部只读）。 */
    var state: StampResult = StampResult(areaRatio = 0, inkDensity = 0, pressedArea = 0, completed = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StampStage = StampStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StampMark = StampMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件携带的时间锚；Host 不读系统钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SealStampStats = SealStampStats.Empty
        private set

    private var side: Int = DEFAULT_SIDE
    private var inkWet: Int = DEFAULT_INK
    private var progress: Int = 0
    private var configured: Boolean = false
    private var degraded: Boolean = false

    /** 降级锁存标记：clamped / saturated 一旦置位，后续合规事件不回清标记。 */
    private var latchedMark: StampMark? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StampEvent): StampResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StampEvent.Stamp -> onStamp(event)
            is StampEvent.Spec -> onSpec(event)
            is StampEvent.Reset -> onReset()
        }
    }

    private fun onStamp(e: StampEvent.Stamp): StampResult {
        if (stage == StampStage.Failed) {
            return reject()
        }
        if (e.progress < PROGRESS_MIN || e.progress > PROGRESS_MAX) {
            fail("invalid-progress")
            return state
        }
        progress = e.progress
        lastEventMs = e.nowMs
        applyResult(countCompleted = true)
        configured = true
        reasonCode = 0
        refreshStage()
        return state
    }

    private fun onSpec(e: StampEvent.Spec): StampResult {
        if (stage == StampStage.Failed) {
            return reject()
        }
        if (e.side < 0 || e.inkWet < 0) {
            fail("invalid-spec")
            return state
        }
        var clamped = false
        val sideAdj = e.side.coerceIn(SIDE_MIN, SIDE_MAX)
        if (sideAdj != e.side) {
            clamped = true
        }
        val inkAdj = e.inkWet.coerceIn(INK_MIN, INK_MAX)
        if (inkAdj != e.inkWet) {
            clamped = true
        }
        if (clamped) {
            degraded = true
            latchedMark = StampMark.CLAMPED
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "spec-clamped"
        } else {
            lastHint = ""
        }
        side = sideAdj
        inkWet = inkAdj
        lastEventMs = e.nowMs
        applyResult(countCompleted = false)
        configured = true
        reasonCode = 0
        lastMark = if (clamped) StampMark.CLAMPED else StampMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    /** 按当前进度 / 边长 / 墨量重算结果；除法前先判零，全部整数运算。
     *  completed 由 progress 单字段决定，计数仅在 progress 事件（countCompleted=true）收口；
     *  Spec 事件只回读完成标记，不重复累计 completedCount。 */
    private fun applyResult(countCompleted: Boolean) {
        val ratio = if (progress == 0) 0 else progress * progress / PROGRESS_MAX
        val area = if (side == 0) 0 else side * side * ratio / PROGRESS_MAX
        val rawDensity = inkWet * (DENSITY_BASE + progress) / DENSITY_DIVISOR
        val density = rawDensity.coerceIn(INK_MIN, INK_MAX)
        val saturated = rawDensity > INK_MAX
        if (saturated) {
            degraded = true
            latchedMark = StampMark.SATURATED
            stats = stats.copy(saturatedCount = stats.saturatedCount + 1)
        }
        val completed = progress >= PROGRESS_MAX
        state = StampResult(areaRatio = ratio, inkDensity = density, pressedArea = area, completed = completed)
        lastMark = when {
            saturated -> StampMark.SATURATED
            completed -> latchedMark ?: StampMark.COMPLETED
            else -> latchedMark ?: StampMark.PLAIN
        }
        if (completed && countCompleted) {
            stats = stats.copy(completedCount = stats.completedCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
    }

    private fun onReset(): StampResult {
        state = StampResult(areaRatio = 0, inkDensity = 0, pressedArea = 0, completed = false)
        side = DEFAULT_SIDE
        inkWet = DEFAULT_INK
        progress = 0
        configured = false
        degraded = false
        latchedMark = null
        stage = StampStage.Empty
        reasonCode = 0
        lastMark = StampMark.PLAIN
        lastHint = ""
        lastEventMs = 0
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == StampStage.Failed) {
            return
        }
        stage = when {
            !configured -> StampStage.Empty
            degraded -> StampStage.Degraded
            else -> StampStage.Ready
        }
    }

    private fun reject(): StampResult {
        lastMark = StampMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(hint: String) {
        reasonCode = CODE_INVALID_INPUT
        stage = StampStage.Failed
        lastMark = StampMark.INVALID
        lastHint = hint
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    companion object {
        const val PROGRESS_MIN = 0
        const val PROGRESS_MAX = 1000
        const val SIDE_MIN = 16
        const val SIDE_MAX = 96
        const val INK_MIN = 0
        const val INK_MAX = 1000
        const val DEFAULT_SIDE = 48
        const val DEFAULT_INK = 600
        const val DENSITY_BASE = 2000
        const val DENSITY_DIVISOR = 2000
        const val CODE_INVALID_INPUT = 1
    }
}
