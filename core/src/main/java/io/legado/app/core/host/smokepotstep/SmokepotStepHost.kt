package io.legado.app.core.host.smokepotstep

/**
 * 烽号落阶 Host。
 * 适用条件：信号强度取值域 0~100；越界与 NaN 返回 invalid 结果对象，不抛异常。
 * 口径：一烽[0,20)、二烽[20,40)、三烽[40,60)、四烽[60,80)、五烽[80,100]。
 */
object SmokepotStepHost {

    /** 信号上界：超过 100 视为越界；下界 0 闭。 */
    private const val SIGNAL_MAX = 100.0

    /**
     * 五阶带定义。
     * 边界归属写死：20/40/60/80 恰在界值上归入右侧高阶（左闭右开）；
     * 100 归入五烽（上界闭）。这一归属是本模块对外契约，调整必须连同测试一起改。
     */
    fun bands(): List<StepBand> = listOf(
        StepBand(StepLevel.ONE, 0.0, 20.0, "左闭右开；20 归二烽"),
        StepBand(StepLevel.TWO, 20.0, 40.0, "左闭右开；40 归三烽"),
        StepBand(StepLevel.THREE, 40.0, 60.0, "左闭右开；60 归四烽"),
        StepBand(StepLevel.FOUR, 60.0, 80.0, "左闭右开；80 归五烽"),
        StepBand(StepLevel.FIVE, 80.0, 100.0, "上下皆闭；100 归五烽")
    )

    /**
     * 落阶主入口。
     * 先做闸门：NaN 无法比较，单列；负值与超 100 越界。
     * 落阶时逐带匹配，五烽单独带上界闭区间条件。
     */
    fun bandOf(raw: Double): StepResult {
        if (raw.isNaN()) {
            return StepResult(false, 0, "未定", 0.0, 0.0, raw, "信号值为 NaN，无法落阶")
        }
        if (raw < 0.0) {
            return StepResult(false, 0, "未定", 0.0, 0.0, raw, "信号值不能为负")
        }
        if (raw > SIGNAL_MAX) {
            return StepResult(false, 0, "未定", 0.0, 0.0, raw, "信号值超过 100")
        }
        val band = bands().first { matches(it, raw) }
        return StepResult(
            valid = true,
            order = band.level.order,
            label = band.level.label,
            lower = band.lower,
            upper = band.upper,
            raw = raw,
            reason = "落入${band.level.label}"
        )
    }

    /**
     * 区间匹配：一至四烽左闭右开；五烽左闭右闭。
     * 为什么五烽单独闭：100 是强度顶格，顶格信号必须归最高阶，不能悬在带外。
     */
    private fun matches(band: StepBand, raw: Double): Boolean {
        val belowUpper = if (band.level == StepLevel.FIVE) raw <= band.upper else raw < band.upper
        return raw >= band.lower && belowUpper
    }

    /** 阶带数量，供测试与统计核对口径。 */
    fun bandCount(): Int = bands().size

    /** 按阶号取带；越号返回 null，由调用方兜底。 */
    fun bandOfOrder(order: Int): StepBand? = bands().firstOrNull { it.level.order == order }

    /**
     * 边界点清单：0 归一烽，20/40/60/80 各归右侧高阶，100 归五烽。
     * 为什么显式列边界：归属契约不能只藏在区间判断里，须可逐条回源核对。
     */
    fun boundaries(): List<StepBoundary> = listOf(
        StepBoundary(0.0, 1, StepLevel.ONE.label),
        StepBoundary(20.0, 2, StepLevel.TWO.label),
        StepBoundary(40.0, 3, StepLevel.THREE.label),
        StepBoundary(60.0, 4, StepLevel.FOUR.label),
        StepBoundary(80.0, 5, StepLevel.FIVE.label),
        StepBoundary(100.0, 5, StepLevel.FIVE.label)
    )

    /** 阶带中点：供展示层在带内标注示例强度。 */
    fun midpoint(order: Int): Double? {
        val band = bandOfOrder(order) ?: return null
        return (band.lower + band.upper) / 2.0
    }

    /** 信号是否落在有效域 0~100；NaN 视为不在域内。 */
    fun inRange(raw: Double): Boolean = !raw.isNaN() && raw >= 0.0 && raw <= SIGNAL_MAX

    /**
     * 两次落阶跃迁：任一阶无效时 from/to 记 0，升降皆 false。
     * 适用条件：按时间顺序传入相邻两次信号。
     */
    fun transition(first: StepResult, second: StepResult): StepTransition {
        if (!first.valid || !second.valid) {
            return StepTransition(0, 0, escalated = false, dropped = false)
        }
        val escalated = second.order > first.order
        val dropped = second.order < first.order
        return StepTransition(first.order, second.order, escalated, dropped)
    }

    /**
     * 无效信号的最近阶号：按到有效域的距离归到最近端阶。
     * 为什么需要：越界信号也要给一个确定性落档建议，不悬在空处。
     */
    fun nearestOrder(raw: Double): Int {
        if (raw.isNaN()) return 0
        return if (raw < 0.0) 1 else 5
    }

    /** 指定阶带宽度；越号返回 0.0。 */
    fun bandWidth(order: Int): Double = bandOfOrder(order)?.width() ?: 0.0

    /** 阶号清单 1..5，按升序排列。 */
    fun orders(): List<Int> = StepLevel.values().map { it.order }

    /** 阶号转标签；越号返回空串，展示层不抛空指针。 */
    fun bandLabel(order: Int): String = bandOfOrder(order)?.level?.label ?: ""

    /** 信号上界暴露给展示层标注量程，与落阶闸门同一常量。 */
    fun signalMax(): Double = SIGNAL_MAX

    /** 阶号到标签的对照表，展示层渲染文案时取此表。 */
    fun labels(): Map<Int, String> = StepLevel.values().associate { it.order to it.label }

    /** 信号一句话描述：有效给"落入X烽"，无效给原因。 */
    fun describe(raw: Double): String = bandOf(raw).reason

    /**
     * 到有效域的距离：负值记到 0 的差，超 100 记到 100 的差；有效返回 0。
     * NaN 距离无定义，返回 NaN 由调用方另行兜底。
     */
    fun distanceToRange(raw: Double): Double {
        if (raw.isNaN()) return Double.NaN
        if (raw < 0.0) return -raw
        if (raw > SIGNAL_MAX) return raw - SIGNAL_MAX
        return 0.0
    }
}
