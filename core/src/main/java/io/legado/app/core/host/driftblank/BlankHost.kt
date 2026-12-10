package io.legado.app.core.host.driftblank

/**
 * 陀螺仪视差漂移 · 空态迁移器（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：角度缺失 / 最大位移为 0 / 阻尼非法三种空态 → 文案键 + 建议）：
 * - 三种已知空态落 [BlankStage.Empty]，各配稳定文案键与处置建议；
 * - 已知空态附带非空明细时降为 [BlankStage.Degraded]；未识别分类落 [BlankStage.Failed]；
 * - 文案键只做标识，展示文案由资源层解析；明细原样携带，不做 null 兜底；
 * - 全整数 / 字符串处理，不取系统时钟，时间戳由事件入参带入。
 */
class BlankHost {

    private companion object {
        const val KEY_ANGLE_MISSING = "drift.blank.angle_missing"
        const val KEY_MAX_ZERO = "drift.blank.max_zero"
        const val KEY_DAMPING_ILLEGAL = "drift.blank.damping_illegal"
        const val KEY_UNKNOWN = "drift.blank.unknown"
        const val SUGGEST_ANGLE_MISSING = "请回正陀螺仪读数后再进入视差漂移"
        const val SUGGEST_MAX_ZERO = "请把最大位移调到正值，否则画面不会产生漂移"
        const val SUGGEST_DAMPING_ILLEGAL = "阻尼需在 0 到 1000 千分比之间，非法值已被拦截"
        const val SUGGEST_UNKNOWN = "空态原因未识别，请检查漂移配置后重试"
    }

    /** 当前空态快照（不可变，外部只读）；初始为零哨兵，不做 null 兜底。 */
    var state: BlankState = BlankState(BlankKind.UNKNOWN, textKey = "", suggestion = "", detail = "")
        private set

    /** 宿主显式状态。 */
    var stage: BlankStage = BlankStage.Ready
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankVerdict = BlankVerdict.PLAIN
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: BlankStats = BlankStats.Empty
        private set

    /** 事件入口：常规事件先计入总量；Reset 只清面孔，不计入事件总数。 */
    fun dispatch(event: BlankEvent): BlankState {
        if (event !is BlankEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        when (event) {
            is BlankEvent.AngleMissing -> onAngleMissing(event.nowMs)
            is BlankEvent.MaxZero -> onMaxZero(event.nowMs)
            is BlankEvent.DampingIllegal -> onDampingIllegal(event.damping, event.nowMs)
            is BlankEvent.Resolve -> onResolve(event.kind, event.detail, event.nowMs)
            BlankEvent.Reset -> onReset()
        }
        return state
    }

    /** 倾角缺失：出对应文案键与回正建议。 */
    private fun onAngleMissing(nowMs: Long) {
        lastEventMs = nowMs
        stage = BlankStage.Empty
        lastMark = BlankVerdict.PLAIN
        publish(BlankKind.ANGLE_MISSING, KEY_ANGLE_MISSING, SUGGEST_ANGLE_MISSING, detail = "")
        stats = stats.copy(
            angleMissingCount = stats.angleMissingCount + 1,
            lastTextKey = KEY_ANGLE_MISSING,
        )
    }

    /** 最大位移为零：出对应文案键与调大位移建议。 */
    private fun onMaxZero(nowMs: Long) {
        lastEventMs = nowMs
        stage = BlankStage.Empty
        lastMark = BlankVerdict.PLAIN
        publish(BlankKind.MAX_ZERO, KEY_MAX_ZERO, SUGGEST_MAX_ZERO, detail = "")
        stats = stats.copy(
            maxZeroCount = stats.maxZeroCount + 1,
            lastTextKey = KEY_MAX_ZERO,
        )
    }

    /** 阻尼非法：把非法取值转成明细字符串携带，出拦截建议。 */
    private fun onDampingIllegal(damping: Int, nowMs: Long) {
        lastEventMs = nowMs
        stage = BlankStage.Empty
        lastMark = BlankVerdict.INVALID
        publish(
            BlankKind.DAMPING_ILLEGAL,
            KEY_DAMPING_ILLEGAL,
            SUGGEST_DAMPING_ILLEGAL,
            detail = damping.toString(),
        )
        stats = stats.copy(
            dampingIllegalCount = stats.dampingIllegalCount + 1,
            lastTextKey = KEY_DAMPING_ILLEGAL,
        )
    }

    /** 通用解析：未识别分类落 Failed；已知分类按明细是否为空区分 Empty / Degraded。 */
    private fun onResolve(kind: BlankKind, detail: String, nowMs: Long) {
        lastEventMs = nowMs
        if (kind == BlankKind.UNKNOWN) {
            stage = BlankStage.Failed
            lastMark = BlankVerdict.INVALID
            publish(kind, KEY_UNKNOWN, SUGGEST_UNKNOWN, detail)
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return
        }
        val degraded = detail.isNotEmpty()
        stage = if (degraded) BlankStage.Degraded else BlankStage.Empty
        lastMark = if (degraded) BlankVerdict.DEGRADED else BlankVerdict.PLAIN
        publish(kind, keyFor(kind), suggestionFor(kind), detail)
        stats = stats.copy(
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
            lastTextKey = keyFor(kind),
        )
    }

    private fun onReset() {
        stage = BlankStage.Ready
        lastMark = BlankVerdict.PLAIN
        publish(BlankKind.UNKNOWN, textKey = "", suggestion = "", detail = "")
    }

    private fun keyFor(kind: BlankKind): String = when (kind) {
        BlankKind.ANGLE_MISSING -> KEY_ANGLE_MISSING
        BlankKind.MAX_ZERO -> KEY_MAX_ZERO
        BlankKind.DAMPING_ILLEGAL -> KEY_DAMPING_ILLEGAL
        BlankKind.UNKNOWN -> KEY_UNKNOWN
    }

    private fun suggestionFor(kind: BlankKind): String = when (kind) {
        BlankKind.ANGLE_MISSING -> SUGGEST_ANGLE_MISSING
        BlankKind.MAX_ZERO -> SUGGEST_MAX_ZERO
        BlankKind.DAMPING_ILLEGAL -> SUGGEST_DAMPING_ILLEGAL
        BlankKind.UNKNOWN -> SUGGEST_UNKNOWN
    }

    private fun publish(kind: BlankKind, textKey: String, suggestion: String, detail: String) {
        state = BlankState(kind = kind, textKey = textKey, suggestion = suggestion, detail = detail)
    }
}
