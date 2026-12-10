package io.legado.app.core.host.millstonepairblank

/**
 * 兜底宿主：六类坏输入各出确定对象；纯函数，无平台依赖、无随机、无系统钟。
 * 二阶影响：兜底对象只供空态展示，不进入排序或推算链路，避免脏值污染榜单。
 */
class MillstonepairblankHost(private val nowMs: Long) {

    private var state: BlankState = BlankState.Idle
    private var lastStats: BlankStats = BlankStats.Empty

    /** 当前状态只读出口；外部拿不到可变引用。 */
    fun state(): BlankState = state

    /** 最近一次统计快照；空态返回 BlankStats.Empty，不造 null。 */
    fun stats(): BlankStats = lastStats.snapshot()

    /**
     * 动作入口。
     * 为什么兜底分发与复位收口在本入口：六档优先级、安全值置零与空态回退只随本入口推进，
     * 外部不就地改兜底对象与统计计数，保证同一坏输入重复处置类别一致，复位只清视图而统计基线由 Empty 重新起算。
     */
    fun apply(action: BlankAction): BlankState {
        when (action) {
            is BlankAction.Resolve -> resolve(action.diameterM, action.headM, action.flowM3s)
            BlankAction.Reset -> reset()
        }
        return state
    }

    /** 重置：状态回 Idle，统计回 Empty；幂等。 */
    fun reset() {
        state = BlankState.Idle
        lastStats = BlankStats.Empty
    }

    /**
     * 分发主入口：按固定优先级归到六档之一，正常入参归 Nominal。
     * 优先级写死：NaN 先于零值，负水头先于零轮径，空水轮先于越界——
     * 同一输入同时踩多条时，取最先命中的一档，避免类别歧义。
     */
    fun resolve(diameterM: Double, headM: Double, flowM3s: Double): BlankResult {
        val kind = classify(diameterM, headM, flowM3s)
        val outcome = makeOutcome(kind, diameterM, headM, flowM3s)
        lastStats = BlankStats.merge(lastStats, BlankStats.fromOutcome(outcome))
        state = BlankState.Ready(outcome)
        return BlankResult.Handled(outcome)
    }

    /** 空水轮：无来水，流量记 0；其余入参原样留存。 */
    fun fallbackEmptyWheel(diameterM: Double, headM: Double): BlankOutcome {
        val outcome = makeOutcome(BlankKind.EmptyWheel, diameterM, headM, 0.0)
        lastStats = BlankStats.fromOutcome(outcome)
        state = BlankState.Ready(outcome)
        return outcome
    }

    /** 零轮径：轮径记 0，半径为零无法折算转速，安全值全 0。 */
    fun fallbackZeroDiameter(headM: Double, flowM3s: Double): BlankOutcome {
        val outcome = makeOutcome(BlankKind.ZeroDiameter, 0.0, headM, flowM3s)
        lastStats = BlankStats.fromOutcome(outcome)
        state = BlankState.Ready(outcome)
        return outcome
    }

    /** 负水头：水头反向，水力无意义，安全值全 0。 */
    fun fallbackNegativeHead(diameterM: Double, flowM3s: Double): BlankOutcome {
        val outcome = makeOutcome(BlankKind.NegativeHead, diameterM, -1.0, flowM3s)
        lastStats = BlankStats.fromOutcome(outcome)
        state = BlankState.Ready(outcome)
        return outcome
    }

    /** 全 NaN：三项都非有限值；留存值记 NaN 仅作注记，不参与任何计算。 */
    fun fallbackAllNaN(): BlankOutcome {
        val outcome = makeOutcome(
            BlankKind.AllNaN,
            Double.NaN,
            Double.NaN,
            Double.NaN
        )
        lastStats = BlankStats.fromOutcome(outcome)
        state = BlankState.Ready(outcome)
        return outcome
    }

    /** 极巨：任一有限值超上限；安全值全 0，不做外推。 */
    fun fallbackOverflow(diameterM: Double, headM: Double, flowM3s: Double): BlankOutcome {
        val outcome = makeOutcome(BlankKind.Overflow, diameterM, headM, flowM3s)
        lastStats = BlankStats.fromOutcome(outcome)
        state = BlankState.Ready(outcome)
        return outcome
    }

    /** 极微：任一正值低于下限；安全值全 0，不贴边硬算。 */
    fun fallbackUnderflow(diameterM: Double, headM: Double, flowM3s: Double): BlankOutcome {
        val outcome = makeOutcome(BlankKind.Underflow, diameterM, headM, flowM3s)
        lastStats = BlankStats.fromOutcome(outcome)
        state = BlankState.Ready(outcome)
        return outcome
    }

    /** 批量兜底：逐条走同一分发；条目之间互不影响，脏值不串扰。 */
    fun resolveAll(requests: List<BlankRequest>): List<BlankResult> {
        val results = ArrayList<BlankResult>(requests.size)
        for (request in requests) {
            results.add(resolve(request.diameterM, request.headM, request.flowM3s))
        }
        return results
    }

    /** 是否兜底档：Nominal 不算兜底；其余六档都是被坏输入触发的回退。 */
    fun isFallback(kind: BlankKind): Boolean = kind != BlankKind.Nominal

    /** 类别到中文注记：只给展示用文字，不参与分发分支。 */
    fun describeKind(kind: BlankKind): String = kind.label

    /** 阈值注记拼一句：把三项常规模型范围交给空态页展示，不参与判定。 */
    fun thresholdSummary(): String {
        return "轮径 ${BlankThresholdNote.diameterRange()}；水头 ${BlankThresholdNote.headRange()}；流量 ${BlankThresholdNote.flowRange()}"
    }

    /** 兜底命中数只读出口：委托统计件，避免上层直接翻内部状态。 */
    fun fallbackHits(): Int = lastStats.fallbackCount()

    /** 总命中数只读出口：含正常条目，与兜底命中数对照看坏输入占比。 */
    fun totalHits(): Int = lastStats.outcomeCount

    /** 类别判定：顺序即优先级；每一档的理由写在分支注释里。 */
    private fun classify(d: Double, h: Double, f: Double): BlankKind {
        if (d.isNaN() || h.isNaN() || f.isNaN()) return BlankKind.AllNaN
        if (h < 0.0) return BlankKind.NegativeHead
        if (d == 0.0) return BlankKind.ZeroDiameter
        if (f == 0.0) return BlankKind.EmptyWheel
        if (isOverflow(d, h, f)) return BlankKind.Overflow
        if (isUnderflow(d, h, f)) return BlankKind.Underflow
        return BlankKind.Nominal
    }

    /** 极巨判定：有限值超过对应上限；无穷大也归此档，按超出常规模型处理。 */
    private fun isOverflow(d: Double, h: Double, f: Double): Boolean {
        return d.isInfinite() || h.isInfinite() || f.isInfinite() ||
            d > BlankBound.DIAMETER_MAX ||
            h > BlankBound.HEAD_MAX ||
            f > BlankBound.FLOW_MAX
    }

    /** 极微判定：正值低于对应下限；已排除零值与负值，避免与前几档重复。 */
    private fun isUnderflow(d: Double, h: Double, f: Double): Boolean {
        return d < BlankBound.DIAMETER_MIN ||
            h < BlankBound.HEAD_MIN ||
            f < BlankBound.FLOW_MIN
    }

    /** 兜底对象构造：安全转速 / 功率 / 日磨面一律 0；注记按类别给人话。 */
    private fun makeOutcome(
        kind: BlankKind,
        d: Double,
        h: Double,
        f: Double
    ): BlankOutcome {
        return BlankOutcome(
            kind = kind,
            diameterM = d,
            headM = h,
            flowM3s = f,
            safeRpm = 0.0,
            safePowerWatts = 0.0,
            safeDailyFlourKg = 0.0,
            note = noteFor(kind)
        )
    }

    /** 类别到注记：只用于展示，不参与分支判定。 */
    private fun noteFor(kind: BlankKind): String = when (kind) {
        BlankKind.EmptyWheel -> "无来水，按空水轮兜底"
        BlankKind.ZeroDiameter -> "轮径为零，无法折算转速"
        BlankKind.NegativeHead -> "水头为负，水力反向无意义"
        BlankKind.AllNaN -> "参数非有限数值，按全 NaN 兜底"
        BlankKind.Overflow -> "参数超出常规模型上限，按极巨兜底"
        BlankKind.Underflow -> "参数低于常规模型下限，按极微兜底"
        BlankKind.Nominal -> "参数正常，无兜底需要"
    }
}
