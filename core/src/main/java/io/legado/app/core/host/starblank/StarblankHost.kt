package io.legado.app.core.host.starblank

/**
 * 空态宿主（纯 JVM 整数入参判定，不做渲染；为什么这样做：事件进、快照出，三类空态的
 * 分类优先级与文案键、建议收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不取随机、不碰平台类型，时间一律由调用方入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 角数 spikes == 0 落 ZERO_SPIKES，文案键 star.blank.zero_spikes。
 * - ② 半径 radius <= 0 落 ILLEGAL_RADIUS，文案键 star.blank.illegal_radius。
 * - ③ 笔宽 penWidth == 0 落 ZERO_PEN，文案键 star.blank.zero_pen。
 * - ④ 判定优先级：角数为 0 先于半径非法，半径非法先于笔宽为 0。
 * - ⑤ 齐备输入走软区间钳位；角数 / 笔宽为负落 Failed。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed。
 */
class StarblankHost {

    private companion object {
        /** 角数软区间下限（判据⑤）。 */
        const val SPIKE_MIN = 3

        /** 角数软区间上限（判据⑤）。 */
        const val SPIKE_MAX = 32

        /** 半径软区间下限（判据⑤）。 */
        const val RADIUS_MIN = 8

        /** 半径软区间上限（判据⑤）。 */
        const val RADIUS_MAX = 2000

        /** 笔宽软区间下限（判据⑤）。 */
        const val PEN_MIN = 1

        /** 笔宽软区间上限（判据⑤）。 */
        const val PEN_MAX = 200

        /** 角数为 0 文案键（判据①）。 */
        const val KEY_ZERO_SPIKES = "star.blank.zero_spikes"

        /** 半径非法文案键（判据②）。 */
        const val KEY_ILLEGAL_RADIUS = "star.blank.illegal_radius"

        /** 笔宽为 0 文案键（判据③）。 */
        const val KEY_ZERO_PEN = "star.blank.zero_pen"
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(
        record = BlankRecord(
            kind = BlankKind.NONE,
            messageKey = "",
            suggestion = "",
            spikes = 0,
            radius = 0,
            penWidth = 0,
        ),
        clamped = false,
        idempotent = false,
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: StarblankStage = StarblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StarblankMark = StarblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: StarblankStats = StarblankStats.Empty
        private set

    /** 是否检视过输入；未检视落 Empty。 */
    private var hasInspected: Boolean = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastSpikes: Int = 0
    private var lastRadius: Int = 0
    private var lastPen: Int = 0

    /** 当前记录。 */
    private var safeRecord: BlankRecord = BlankRecord(
        kind = BlankKind.NONE,
        messageKey = "",
        suggestion = "",
        spikes = 0,
        radius = 0,
        penWidth = 0,
    )

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StarblankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StarblankEvent.Inspect -> onInspect(event.spikes, event.radius, event.penWidth, event.nowMs)
            StarblankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(spikes: Int, radius: Int, penWidth: Int, nowMs: Long): BlankState {
        if (stage == StarblankStage.Failed) {
            return reject()
        }
        if (spikes < 0 || penWidth < 0) {
            return fail("角数或笔宽为负：spikes=$spikes pen=$penWidth")
        }

        val kind = classify(spikes, radius, penWidth)
        val idempotent = hasLast && lastSpikes == spikes && lastRadius == radius && lastPen == penWidth
        hasLast = true
        lastSpikes = spikes
        lastRadius = radius
        lastPen = penWidth

        val clamped = spikes < SPIKE_MIN || spikes > SPIKE_MAX ||
            radius < RADIUS_MIN || radius > RADIUS_MAX ||
            penWidth < PEN_MIN || penWidth > PEN_MAX

        safeRecord = BlankRecord(
            kind = kind,
            messageKey = messageKeyOf(kind),
            suggestion = suggestionOf(kind),
            spikes = spikes,
            radius = radius,
            penWidth = penWidth,
        )
        hasInspected = true
        degraded = degraded || clamped

        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = StarblankMark.IDEMPOTENT
            }
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = StarblankMark.CLAMPED
            }
            else -> lastMark = StarblankMark.PLAIN
        }

        if (kind == BlankKind.NONE) {
            stats = stats.copy(readyTotal = stats.readyTotal + 1)
        } else {
            stats = stats.copy(emptyTotal = stats.emptyTotal + 1)
        }
        refreshStage(kind)
        return publish(clamped = clamped, idempotent = idempotent, nowMs = nowMs)
    }

    /** 三类空态分类，优先级见判据④。 */
    private fun classify(spikes: Int, radius: Int, penWidth: Int): BlankKind {
        if (spikes == 0) return BlankKind.ZERO_SPIKES
        if (radius <= 0) return BlankKind.ILLEGAL_RADIUS
        if (penWidth == 0) return BlankKind.ZERO_PEN
        return BlankKind.NONE
    }

    private fun messageKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.ZERO_SPIKES -> KEY_ZERO_SPIKES
        BlankKind.ILLEGAL_RADIUS -> KEY_ILLEGAL_RADIUS
        BlankKind.ZERO_PEN -> KEY_ZERO_PEN
        BlankKind.NONE -> ""
    }

    private fun suggestionOf(kind: BlankKind): String = when (kind) {
        BlankKind.ZERO_SPIKES -> "请补入角数（不小于 3）"
        BlankKind.ILLEGAL_RADIUS -> "半径须为正整数"
        BlankKind.ZERO_PEN -> "请设定非零笔宽"
        BlankKind.NONE -> ""
    }

    private fun onReset(): BlankState {
        hasInspected = false
        degraded = false
        hasLast = false
        safeRecord = BlankRecord(
            kind = BlankKind.NONE,
            messageKey = "",
            suggestion = "",
            spikes = 0,
            radius = 0,
            penWidth = 0,
        )
        stage = StarblankStage.Empty
        reason = ""
        lastMark = StarblankMark.PLAIN
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun refreshStage(kind: BlankKind) {
        if (stage == StarblankStage.Failed) {
            return
        }
        stage = when {
            !hasInspected -> StarblankStage.Empty
            kind != BlankKind.NONE -> StarblankStage.Empty
            degraded -> StarblankStage.Degraded
            else -> StarblankStage.Ready
        }
    }

    private fun reject(): BlankState {
        lastMark = StarblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun fail(message: String): BlankState {
        stage = StarblankStage.Failed
        reason = message
        lastMark = StarblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun publish(clamped: Boolean, idempotent: Boolean, nowMs: Long): BlankState {
        state = BlankRecord(
            kind = safeRecord.kind,
            messageKey = safeRecord.messageKey,
            suggestion = safeRecord.suggestion,
            spikes = safeRecord.spikes,
            radius = safeRecord.radius,
            penWidth = safeRecord.penWidth,
        ).let {
            BlankState(record = it, clamped = clamped, idempotent = idempotent, lastMs = nowMs)
        }
        return state
    }
}
