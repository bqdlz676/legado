package io.legado.app.core.host.ingotblank

/**
 * 统计快照：累计判定/六类分项/三态分项/最近类别；纯 data class，不手写 equals。
 * 快照不可变，上层只读；分项与合计同源，避免两处口径漂移。
 */
data class IngotBlankStats(
    val totalCalls: Int,
    val okCalls: Int,
    val degradedCalls: Int,
    val rejectedCalls: Int,
    val emptyDiameterCount: Int,
    val zeroThicknessCount: Int,
    val negativeHoleCount: Int,
    val allNanCount: Int,
    val extremeHugeCount: Int,
    val extremeMicroCount: Int,
    val normalCount: Int,
    val recoverableCount: Int,
    val lastKindTag: String,
) {
    /** 收成不可变快照：展示层读快照，不读累加器内部可变字段。 */
    fun snapshot(): IngotBlankStats = this

    companion object {
        val Empty = IngotBlankStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, "正常")
    }
}

/** 统计累加器：Host 每次判定后喂一条结果；本层不承诺线程安全，调用方串行喂入。 */
class IngotBlankStatsAccumulator {
    private var total = 0
    private var ok = 0
    private var degraded = 0
    private var rejected = 0
    private var emptyDiameter = 0
    private var zeroThickness = 0
    private var negativeHole = 0
    private var allNan = 0
    private var extremeHuge = 0
    private var extremeMicro = 0
    private var normal = 0
    private var recoverable = 0
    private var lastTag = "正常"

    /** 结果入账：先按状态累三态分项，再按类别贴六类标签；最近类别随行留痕。 */
    fun record(result: IngotBlankResult) {
        total += 1
        when (result.status) {
            IngotBlankStatus.OK -> ok += 1
            IngotBlankStatus.DEGRADED -> degraded += 1
            IngotBlankStatus.REJECTED -> rejected += 1
        }
        when (result.kind) {
            IngotBlankKind.EMPTY_DIAMETER -> emptyDiameter += 1
            IngotBlankKind.ZERO_THICKNESS -> zeroThickness += 1
            IngotBlankKind.NEGATIVE_HOLE -> negativeHole += 1
            IngotBlankKind.ALL_NAN -> allNan += 1
            IngotBlankKind.EXTREME_HUGE -> extremeHuge += 1
            IngotBlankKind.EXTREME_MICRO -> extremeMicro += 1
            IngotBlankKind.NORMAL -> normal += 1
        }
        if (result.kind == IngotBlankKind.EXTREME_HUGE || result.kind == IngotBlankKind.EXTREME_MICRO) {
            recoverable += 1
        }
        lastTag = result.kind.tag
    }

    /** 汇总当前计数为不可变快照；六类之和应等于 totalCalls。 */
    fun snapshot(): IngotBlankStats = IngotBlankStats(
        totalCalls = total,
        okCalls = ok,
        degradedCalls = degraded,
        rejectedCalls = rejected,
        emptyDiameterCount = emptyDiameter,
        zeroThicknessCount = zeroThickness,
        negativeHoleCount = negativeHole,
        allNanCount = allNan,
        extremeHugeCount = extremeHuge,
        extremeMicroCount = extremeMicro,
        normalCount = normal,
        recoverableCount = recoverable,
        lastKindTag = lastTag,
    )

    /** 清空全部计数，回落到与 Empty 等价的零态。 */
    fun reset() {
        total = 0
        ok = 0
        degraded = 0
        rejected = 0
        emptyDiameter = 0
        zeroThickness = 0
        negativeHole = 0
        allNan = 0
        extremeHuge = 0
        extremeMicro = 0
        normal = 0
        recoverable = 0
        lastTag = "正常"
    }
}
