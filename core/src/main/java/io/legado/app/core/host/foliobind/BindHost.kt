package io.legado.app.core.host.foliobind

/**
 * 对开折页 · 装订迁移器（纯 JVM，可单测；为什么这样做：事件进、整数装订快照出，
 * 锁线判定、帖厚与总页数收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 需锁线：生效折数 > 2，或装订方式显式为锁线；折数恰为 2 且胶装不锁线。
 * - ② 帖厚 = 生效折数 × 帖数（层口径）；总页数 = 帖数 × 生效折数 × 2。
 * - ③ 折数超出 MAX_FOLDS 夹紧到上限，记夹紧，转 Degraded。
 * - ④ 折数或帖数为 0 落 Empty；负折数 / 负帖数 / 方式编码越界进 Failed。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class BindHost {

    private companion object {
        /** 单帖折数上限：超出即夹紧，避免帖厚失真。 */
        const val MAX_FOLDS = 8

        /** 幂等比对哨兵：尚未携入规格时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前装订快照（不可变，外部只读）。 */
    var state: BindResult = BindResult(
        folds = 0,
        quires = 0,
        method = METHOD_GLUE,
        needsSewing = false,
        quireSheets = 0,
        totalPages = 0,
        methodLabel = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BindStage = BindStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BindMark = BindMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BindStats = BindStats.Empty
        private set

    /** 当前生效折数（夹紧后）。 */
    private var folds: Int = 0

    /** 当前帖数。 */
    private var quires: Int = 0

    /** 当前装订方式编码。 */
    private var method: Int = METHOD_GLUE

    /** 是否已携入规格（判据④ Empty 口径）。 */
    private var specKnown: Boolean = false

    /** 上一条原始折数；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawFolds: Int = RAW_NONE

    /** 上一条原始帖数；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawQuire: Int = RAW_NONE

    /** 上一条原始方式；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawMethod: Int = RAW_NONE

    /** 降级置位：发生过夹紧即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：评估事件计入事件总数；Reset 为幂等复位，不计入事件总数。 */
    fun dispatch(event: BindEvent): BindResult {
        return when (event) {
            is BindEvent.SetSpec -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onSetSpec(event.folds, event.quires, event.method, event.nowMs)
            }
            is BindEvent.Reset -> onReset()
        }
    }

    private fun onSetSpec(rawFolds: Int, rawQuire: Int, rawMethod: Int, nowMs: Long): BindResult {
        if (stage == BindStage.Failed) {
            return reject()
        }
        if (rawFolds < 0 || rawQuire < 0) {
            fail("装订规格非法：折数 $rawFolds，帖数 $rawQuire")
            return state
        }
        if (rawMethod < METHOD_GLUE || rawMethod > METHOD_STAPLE) {
            fail("装订方式编码非法：$rawMethod")
            return state
        }
        specKnown = true
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawFolds == 0 || rawQuire == 0) {
            folds = rawFolds
            quires = rawQuire
            method = rawMethod
            lastRawFolds = rawFolds
            lastRawQuire = rawQuire
            lastRawMethod = rawMethod
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = BindMark.EMPTY
            refreshStage()
            return publish()
        }

        if (rawFolds == lastRawFolds && rawQuire == lastRawQuire && rawMethod == lastRawMethod) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BindMark.IDEMPOTENT
            return publish()
        }
        lastRawFolds = rawFolds
        lastRawQuire = rawQuire
        lastRawMethod = rawMethod

        val clamped = rawFolds > MAX_FOLDS
        val effFolds = if (clamped) MAX_FOLDS else rawFolds
        folds = effFolds
        quires = rawQuire
        method = rawMethod

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) BindMark.CLAMPED else BindMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BindResult {
        folds = 0
        quires = 0
        method = METHOD_GLUE
        specKnown = false
        lastRawFolds = RAW_NONE
        lastRawQuire = RAW_NONE
        lastRawMethod = RAW_NONE
        degraded = false
        stage = BindStage.Empty
        reason = ""
        lastMark = BindMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == BindStage.Failed) {
            return
        }
        stage = when {
            !specKnown || folds == 0 || quires == 0 -> BindStage.Empty
            degraded -> BindStage.Degraded
            else -> BindStage.Ready
        }
    }

    private fun reject(): BindResult {
        lastMark = BindMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BindStage.Failed
        lastMark = BindMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun labelOf(code: Int): String = when (code) {
        METHOD_SEW -> "锁线"
        METHOD_STAPLE -> "钉装"
        else -> "胶装"
    }

    private fun publish(): BindResult {
        val needsSewing = folds > 2 || method == METHOD_SEW
        val quireSheets = folds * quires
        val totalPages = quires * folds * 2
        state = BindResult(
            folds = folds,
            quires = quires,
            method = method,
            needsSewing = needsSewing,
            quireSheets = quireSheets,
            totalPages = totalPages,
            methodLabel = labelOf(method),
        )
        return state
    }
}
