package io.legado.app.core.host.kilncrackblank

import kotlin.math.abs
import kotlin.math.isNaN
import kotlin.math.max
import kotlin.math.min

/**
 * 兜底宿主：对六类异常输入逐一识别，纠偏钳制后返回确定的 BlankOutcome。
 * 设计约束：任何入参都返回 Recovered 状态，不返回 null、不抛异常；判定顺序写死，同类输入只归一个类别。
 */
class KilncrackblankHost {

    private var currentState: KilncrackblankState = KilncrackblankState.Empty
    private var stats: KilncrackblankStats = KilncrackblankStats.Empty

    fun state(): KilncrackblankState = currentState

    fun stats(): KilncrackblankStats = stats.snapshot()

    /** 事件入口：分派兜底判定或复位。 */
    fun dispatch(event: KilncrackblankEvent): KilncrackblankState {
        return when (event) {
            is KilncrackblankEvent.Guard -> guard(event.spec)
            is KilncrackblankEvent.Reset -> reset()
        }
    }

    /** 兜底主入口：识别类别 → 纠偏尺寸 → 刷新状态与统计。 */
    fun guard(spec: KilncrackblankSpec): KilncrackblankState {
        val outcome = resolve(spec)
        currentState = KilncrackblankState.Recovered(outcome)
        stats = stats.record(outcome)
        return currentState
    }

    /** 复位：状态回空，统计清零。 */
    fun reset(): KilncrackblankState {
        currentState = KilncrackblankState.Empty
        stats = KilncrackblankStats.Empty
        return currentState
    }

    /**
     * 批量兜底：逐条走同一识别纠偏链，返回与入参等长的状态列表。
     * 批量内每条都刷新统计，任一异常输入不中断整批，也不会返回 null。
     */
    fun guardAll(specs: List<KilncrackblankSpec>): List<KilncrackblankState> =
        specs.map { guard(it) }

    /** 结果摘要：类别标签加纠偏后三尺寸，供界面列表直接展示。 */
    fun summarize(outcome: BlankOutcome): String =
        "${outcome.kind.label}：口径 ${"%.1f".format(outcome.recoveredRimMm)}，" +
            "底径 ${"%.1f".format(outcome.recoveredFootMm)}，" +
            "高 ${"%.1f".format(outcome.recoveredHeightMm)}"

    /** 状态摘要：Empty 给占位说明，Recovered 转结果摘要。 */
    fun summarize(state: KilncrackblankState): String = when (state) {
        is KilncrackblankState.Recovered -> summarize(state.outcome)
        is KilncrackblankState.Empty -> "尚未录入碗身尺寸"
    }

    /** 批量摘要：与 guardAll 对应，逐条转中文短串，供列表渲染。 */
    fun summarizeAll(states: List<KilncrackblankState>): List<String> =
        states.map { summarize(it) }

    /** 是否为空态：界面据此决定展示占位还是兜底结果。 */
    fun isEmpty(state: KilncrackblankState): Boolean = state is KilncrackblankState.Empty

    /**
     * 类别识别与纠偏。
     * 顺序为什么这样排：先认全零与全 NaN 两种占位态，再认零口径、负底径两类定向错误，
     * 最后按区间判极巨、极微；正常入参落到 VALID。先识别后纠偏，保证类别标签反映原始问题，不被钳制结果掩盖。
     */
    private fun resolve(spec: KilncrackblankSpec): BlankOutcome {
        val kind = classify(spec)
        val rim: Double
        val foot: Double
        val height: Double
        when (kind) {
            FallbackKind.EMPTY_BODY, FallbackKind.ALL_NAN -> {
                // 占位态没有可挽救的测量值，直接给默认碗型，不拿下限凑数。
                rim = KilncrackblankBounds.DEFAULT_RIM_MM
                foot = KilncrackblankBounds.DEFAULT_FOOT_MM
                height = KilncrackblankBounds.DEFAULT_HEIGHT_MM
            }
            else -> {
                rim = normalize(spec.rimDiameterMm)
                foot = normalize(spec.footDiameterMm)
                height = normalize(spec.heightMm)
            }
        }
        val note = when (kind) {
            FallbackKind.VALID -> "尺寸在合法区间内，原样采用"
            FallbackKind.EMPTY_BODY -> "空碗身，按默认碗型补全"
            FallbackKind.ZERO_RIM -> "口径为零，钳到尺寸下限"
            FallbackKind.NEGATIVE_FOOT -> "底径为负，取绝对值后钳制"
            FallbackKind.ALL_NAN -> "参数全 NaN，按默认碗型补全"
            FallbackKind.OVERSIZE -> "尺寸超上限，钳到上限"
            FallbackKind.UNDERSIZE -> "尺寸低于下限或含 NaN，钳到下限"
        }
        return BlankOutcome(
            original = spec,
            kind = kind,
            recoveredRimMm = rim,
            recoveredFootMm = foot,
            recoveredHeightMm = height,
            recovered = kind != FallbackKind.VALID,
            note = note
        )
    }

    /** 类别判定：与六类兜底一一对应，混合异常归入最先命中的类别。 */
    private fun classify(spec: KilncrackblankSpec): FallbackKind {
        if (spec.isAllZero()) return FallbackKind.EMPTY_BODY
        if (spec.isAllNan()) return FallbackKind.ALL_NAN
        if (spec.rimDiameterMm == 0.0) return FallbackKind.ZERO_RIM
        if (spec.footDiameterMm < 0.0) return FallbackKind.NEGATIVE_FOOT
        if (hasAnyNan(spec)) return FallbackKind.UNDERSIZE
        if (isAnyOverMax(spec)) return FallbackKind.OVERSIZE
        if (isAnyUnderMin(spec)) return FallbackKind.UNDERSIZE
        return FallbackKind.VALID
    }

    /** 逐字段纠偏：NaN 记为下限，负值取绝对值，零值抬到下限，其余按区间钳制。 */
    private fun normalize(value: Double): Double {
        if (value.isNaN()) return KilncrackblankBounds.MIN_MM
        val signed = if (value < 0.0) abs(value) else value
        if (signed == 0.0) return KilncrackblankBounds.MIN_MM
        return min(KilncrackblankBounds.MAX_MM, max(KilncrackblankBounds.MIN_MM, signed))
    }

    private fun hasAnyNan(spec: KilncrackblankSpec): Boolean =
        spec.rimDiameterMm.isNaN() || spec.footDiameterMm.isNaN() || spec.heightMm.isNaN()

    private fun isAnyOverMax(spec: KilncrackblankSpec): Boolean =
        spec.rimDiameterMm > KilncrackblankBounds.MAX_MM ||
            spec.footDiameterMm > KilncrackblankBounds.MAX_MM ||
            spec.heightMm > KilncrackblankBounds.MAX_MM

    private fun isAnyUnderMin(spec: KilncrackblankSpec): Boolean =
        spec.rimDiameterMm < KilncrackblankBounds.MIN_MM ||
            spec.footDiameterMm < KilncrackblankBounds.MIN_MM ||
            spec.heightMm < KilncrackblankBounds.MIN_MM
}
