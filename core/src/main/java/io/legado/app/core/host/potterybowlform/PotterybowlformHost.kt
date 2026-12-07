package io.legado.app.core.host.potterybowlform

import kotlin.math.PI
import kotlin.math.pow

/**
 * 陶碗身形制宿主：接收规格，依次做空态、NaN、非正、收分、区间五道校验，
 * 通过后按圆台公式换算周长、容积与需泥量，并把结果累计进统计件。
 * 设计约束：任何非法入参都返回 Invalid 状态与错误码，不抛异常；所有除法除数均为常量或已校验为正的量，杜绝除零。
 */
class PotterybowlformHost {

    private var currentState: PotterybowlformState = PotterybowlformState.Empty
    private var stats: PotterybowlformStats = PotterybowlformStats.Empty

    /** 读取当前状态；宿主不暴露内部可变字段，外部只能经事件触发换算。 */
    fun state(): PotterybowlformState = currentState

    /** 读取累计统计快照。 */
    fun stats(): PotterybowlformStats = stats.snapshot()

    /** 事件入口：按事件类型分派到换算或复位。 */
    fun dispatch(event: PotterybowlformEvent): PotterybowlformState {
        return when (event) {
            is PotterybowlformEvent.Measure -> measure(event.spec)
            is PotterybowlformEvent.Reset -> reset()
        }
    }

    /** 换算主入口：先校验，通过后计算指标，并刷新状态与统计。 */
    fun measure(spec: PotterybowlformSpec): PotterybowlformState {
        val checked = validate(spec)
        currentState = checked
        stats = when (checked) {
            is PotterybowlformState.Ready -> stats.recordReady(checked.metrics)
            is PotterybowlformState.Invalid -> stats.recordInvalid()
            is PotterybowlformState.Empty -> stats
        }
        return checked
    }

    /** 复位：状态回空，统计清零。 */
    fun reset(): PotterybowlformState {
        currentState = PotterybowlformState.Empty
        stats = PotterybowlformStats.Empty
        return currentState
    }

    /**
     * 批量换算：逐条走同一校验链，返回与入参等长的状态列表。
     * 为什么保留批量入口：一摞待估泥料的碗型需要统一过一遍校验，单条循环在宿主外会重复累加统计；
     * 批量内每条都刷新统计，失败条目不中断整批。
     */
    fun measureAll(specs: List<PotterybowlformSpec>): List<PotterybowlformState> =
        specs.map { measure(it) }

    /**
     * 状态中文摘要：供界面列表直接展示，不暴露错误码枚举给视图层。
     * Empty 给占位说明，Invalid 取错误说明，Ready 回带容积与需泥量的短串。
     */
    fun summarize(state: PotterybowlformState): String = when (state) {
        is PotterybowlformState.Ready ->
            "容积 ${formatMl(state.metrics.cavityVolumeMl)} 毫升，需泥 ${formatGram(state.metrics.clayNeededGram)} 克"
        is PotterybowlformState.Invalid -> state.message
        is PotterybowlformState.Empty -> "尚未录入碗身尺寸"
    }

    /** 批量摘要：与 measureAll 对应，逐条转中文短串，供列表渲染。 */
    fun summarizeAll(states: List<PotterybowlformState>): List<String> =
        states.map { summarize(it) }

    /** 容积保留一位小数，避免界面出现长串浮点尾数。 */
    private fun formatMl(ml: Double): String = "%.1f".format(ml)

    /** 需泥量保留一位小数。 */
    private fun formatGram(gram: Double): String = "%.1f".format(gram)

    /**
     * 校验链：顺序不能调换。
     * 先判空再判 NaN，是因为全零占位与全 NaN 占位语义不同；先判非正再判区间，避免负值越界被区间错误码掩盖。
     */
    private fun validate(spec: PotterybowlformSpec): PotterybowlformState {
        if (spec.isBlank()) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.EMPTY_INPUT,
                "碗身三尺寸均未录入"
            )
        }
        if (spec.hasNan()) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.NAN_INPUT,
                "存在未填好的尺寸（NaN）"
            )
        }
        if (spec.rimDiameterMm <= 0.0) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.RIM_NON_POSITIVE,
                "口径必须大于零"
            )
        }
        if (spec.footDiameterMm <= 0.0) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.FOOT_NON_POSITIVE,
                "底径必须大于零"
            )
        }
        if (spec.heightMm <= 0.0) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.HEIGHT_NON_POSITIVE,
                "高度必须大于零"
            )
        }
        if (spec.rimDiameterMm <= spec.footDiameterMm) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.RIM_NOT_LARGER_THAN_FOOT,
                "口径必须严格大于底径，碗身才能收分"
            )
        }
        if (spec.rimDiameterMm < PotterybowlformBounds.RIM_MIN_MM ||
            spec.rimDiameterMm > PotterybowlformBounds.RIM_MAX_MM
        ) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.RIM_OUT_OF_RANGE,
                "口径超出 ${PotterybowlformBounds.RIM_MIN_MM}–${PotterybowlformBounds.RIM_MAX_MM} 毫米"
            )
        }
        if (spec.footDiameterMm < PotterybowlformBounds.FOOT_MIN_MM ||
            spec.footDiameterMm > PotterybowlformBounds.FOOT_MAX_MM
        ) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.FOOT_OUT_OF_RANGE,
                "底径超出 ${PotterybowlformBounds.FOOT_MIN_MM}–${PotterybowlformBounds.FOOT_MAX_MM} 毫米"
            )
        }
        if (spec.heightMm < PotterybowlformBounds.HEIGHT_MIN_MM ||
            spec.heightMm > PotterybowlformBounds.HEIGHT_MAX_MM
        ) {
            return PotterybowlformState.Invalid(
                PotterybowlformErrorCode.HEIGHT_OUT_OF_RANGE,
                "高度超出 ${PotterybowlformBounds.HEIGHT_MIN_MM}–${PotterybowlformBounds.HEIGHT_MAX_MM} 毫米"
            )
        }
        val metrics = computeMetrics(spec)
        return PotterybowlformState.Ready(spec, metrics)
    }

    /**
     * 指标计算。
     * 碗腔近似圆台（截顶圆锥）：容积 V = πh/3·(R² + Rr + r²)，R 为口沿半径，r 为圈足半径。
     * 为什么用圆台而不是圆柱：陶碗自口沿向圈足收分，圆柱会高估下部容积；圆台两端半径都取自实测，误差更小。
     * 需泥量 = 碗腔容积 × 湿泥密度 × 修坯冗余系数；冗余系数覆盖外壁刮削与口沿修整的损耗。
     * 所有入参在此处已校验为正，公式内无除零风险。
     */
    private fun computeMetrics(spec: PotterybowlformSpec): PotterybowlformMetrics {
        val rimRadius = spec.rimDiameterMm / 2.0
        val footRadius = spec.footDiameterMm / 2.0
        val rimCircumference = PI * spec.rimDiameterMm
        val rSquared = rimRadius.pow(2.0)
        val footSquared = footRadius.pow(2.0)
        val cross = rimRadius * footRadius
        val volumeMm3 = PI * spec.heightMm / 3.0 * (rSquared + cross + footSquared)
        val volumeMl = volumeMm3 / PotterybowlformBounds.MM3_PER_ML
        val clayGram = volumeMl * PotterybowlformBounds.CLAY_DENSITY_G_PER_ML *
            PotterybowlformBounds.CLAY_WASTE_FACTOR
        return PotterybowlformMetrics(
            rimCircumferenceMm = rimCircumference,
            cavityVolumeMl = volumeMl,
            clayNeededGram = clayGram,
            rimRadiusMm = rimRadius,
            footRadiusMm = footRadius,
            heightMm = spec.heightMm
        )
    }
}
