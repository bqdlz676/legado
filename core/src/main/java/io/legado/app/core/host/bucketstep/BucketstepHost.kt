package io.legado.app.core.host.bucketstep

import kotlin.math.abs
import kotlin.math.isFinite

/**
 * 水位五阶宿主：阶边界写死，落阶判定为纯函数。
 * 归属口径：左闭右开，等于分界归入上一阶；上界 1.0 闭归涌。
 * 这套口径写死在 when 的自上而下顺序里，测试按等值点逐条断言。
 */
object BucketstepHost {

    /** 分界 B0：区间下界 0.0 */
    private const val B0 = 0.0

    /** 分界 B1：涸/浅界 0.2 */
    private const val B1 = 0.2

    /** 分界 B2：浅/中界 0.4 */
    private const val B2 = 0.4

    /** 分界 B3：中/深界 0.6 */
    private const val B3 = 0.6

    /** 分界 B4：深/涌界 0.8 */
    private const val B4 = 0.8

    /** 分界 B5：区间上界 1.0，闭归涌 */
    private const val B5 = 1.0

    /**
     * 主入口：先有限性总检，再界域校验，最后按分界落阶。
     */
    fun classify(spec: BucketstepSpec): BucketstepState {
        if (!spec.waterRatio.isFinite()) {
            return BucketstepState.Failed(BucketstepCode.NaNInput, "水位比值为 NaN 或无穷")
        }

        // 界域校验：比值须落在 [0,1]；越界不做裁剪，直接归非法，避免静默改写观测值
        if (spec.waterRatio < B0 || spec.waterRatio > B5) {
            return BucketstepState.Failed(BucketstepCode.RatioInvalid, "水位比值须在 0.0 到 1.0 之间")
        }

        // 井深兜底：非有限或非正时按默认试算口径落零水深，不连累比值判定
        val safeDepth = if (spec.wellDepthM.isFinite() && spec.wellDepthM > 0.0) spec.wellDepthM else 0.0

        // 落阶：when 自上而下匹配。等于 B1 时不满足 `< B1`，顺次落入浅阶，
        // 这就是“等值归入上一阶”的实现方式；1.0 由 else 兜底闭归涌。
        val result = when {
            spec.waterRatio < B1 -> buildResult(spec.waterRatio, safeDepth, BucketstepTier.Dry, B0, B1, "[0.0, 0.2)")
            spec.waterRatio < B2 -> buildResult(spec.waterRatio, safeDepth, BucketstepTier.Shallow, B1, B2, "[0.2, 0.4)")
            spec.waterRatio < B3 -> buildResult(spec.waterRatio, safeDepth, BucketstepTier.Middle, B2, B3, "[0.4, 0.6)")
            spec.waterRatio < B4 -> buildResult(spec.waterRatio, safeDepth, BucketstepTier.Deep, B3, B4, "[0.6, 0.8)")
            else -> buildResult(spec.waterRatio, safeDepth, BucketstepTier.Surge, B4, B5, "[0.8, 1.0]")
        }
        return BucketstepState.Ready(result, BucketstepCode.Ok)
    }

    /**
     * 组装落阶结果：阶序、水深、丰足度、邻阶文案、等值标记与区间中点一并落账。
     */
    private fun buildResult(
        ratio: Double,
        depthM: Double,
        tier: BucketstepTier,
        lowerBound: Double,
        upperBound: Double,
        boundsText: String
    ): BucketstepResult {
        val tierIndex = indexOf(tier)
        val waterDepthM = ratio * depthM
        val availability = availabilityOf(tier)
        val adjacentText = adjacentOf(tier)
        val isBoundary = isOnBoundary(ratio)
        val midpoint = (lowerBound + upperBound) / 2.0
        return BucketstepResult(
            tier = tier,
            ratio = ratio,
            lowerBound = lowerBound,
            upperBound = upperBound,
            boundsText = boundsText,
            tierIndex = tierIndex,
            waterDepthM = waterDepthM,
            availability = availability,
            adjacentText = adjacentText,
            isBoundary = isBoundary,
            midpoint = midpoint
        )
    }

    /**
     * 等值判定：比值落在任一内部分界或上下界上即记为边界点。
     * 用小阈值比较，避开浮点表示误差把 0.2 判成非边界。
     */
    private fun isOnBoundary(ratio: Double): Boolean {
        val candidates = listOf(B0, B1, B2, B3, B4, B5)
        return candidates.any { abs(it - ratio) <= 1e-9 }
    }

    /**
     * 边界表：五阶上下界按序落账，供展示与测试对照，不改判定口径。
     */
    fun boundaries(): List<BucketstepBound> {
        return listOf(
            BucketstepBound(BucketstepTier.Dry, B0, B1, BucketstepTier.Dry.label),
            BucketstepBound(BucketstepTier.Shallow, B1, B2, BucketstepTier.Shallow.label),
            BucketstepBound(BucketstepTier.Middle, B2, B3, BucketstepTier.Middle.label),
            BucketstepBound(BucketstepTier.Deep, B3, B4, BucketstepTier.Deep.label),
            BucketstepBound(BucketstepTier.Surge, B4, B5, BucketstepTier.Surge.label)
        )
    }

    /**
     * 向上一阶：涌阶已在顶端，返回自身，不造越界阶位。
     */
    fun shiftUp(tier: BucketstepTier): BucketstepTier {
        val order = BucketstepTier.values()
        val index = indexOf(tier)
        return if (index >= order.size - 1) tier else order[index + 1]
    }

    /**
     * 向下一阶：涸阶已在底端，返回自身。
     */
    fun shiftDown(tier: BucketstepTier): BucketstepTier {
        val order = BucketstepTier.values()
        val index = indexOf(tier)
        return if (index <= 0) tier else order[index - 1]
    }

    /**
     * 是否顶阶：仅涌阶为顶阶，供上层直接判断水量是否最丰，不必比较阶序。
     */
    fun isTopTier(tier: BucketstepTier): Boolean = tier == BucketstepTier.Surge

    /**
     * 阶序编号：涸 0 至涌 4；编号顺序与水量从低到高一致，可直接做连续加权。
     */
    private fun indexOf(tier: BucketstepTier): Int {
        return when (tier) {
            BucketstepTier.Dry -> 0
            BucketstepTier.Shallow -> 1
            BucketstepTier.Middle -> 2
            BucketstepTier.Deep -> 3
            BucketstepTier.Surge -> 4
        }
    }

    /**
     * 丰足度归类：与五阶同序映射；涸对应枯竭，涌对应满溢。
     */
    private fun availabilityOf(tier: BucketstepTier): BucketstepAvailability {
        return when (tier) {
            BucketstepTier.Dry -> BucketstepAvailability.Depleted
            BucketstepTier.Shallow -> BucketstepAvailability.Low
            BucketstepTier.Middle -> BucketstepAvailability.Moderate
            BucketstepTier.Deep -> BucketstepAvailability.Abundant
            BucketstepTier.Surge -> BucketstepAvailability.Full
        }
    }

    /**
     * 邻阶文案：首阶无上邻、末阶无下邻；文案只标阶名，不重复界值。
     */
    private fun adjacentOf(tier: BucketstepTier): String {
        val order = BucketstepTier.values()
        val index = indexOf(tier)
        val lower = if (index == 0) "无" else order[index - 1].label
        val upper = if (index == order.size - 1) "无" else order[index + 1].label
        return "下邻：$lower / 上邻：$upper"
    }

    /**
     * 批量汇总：逐条落阶，按五阶分栏计数；失败条目单列，不并入任何阶位。
     * 适用条件：上层需要一批井的水位分布；空列表返回零档汇总。
     */
    fun tally(ratios: List<Double>): BucketstepTally {
        var dry = 0
        var shallow = 0
        var middle = 0
        var deep = 0
        var surge = 0
        var failed = 0
        for (ratio in ratios) {
            val state = classify(ratio)
            if (state is BucketstepState.Ready) {
                when (state.result.tier) {
                    BucketstepTier.Dry -> dry += 1
                    BucketstepTier.Shallow -> shallow += 1
                    BucketstepTier.Middle -> middle += 1
                    BucketstepTier.Deep -> deep += 1
                    BucketstepTier.Surge -> surge += 1
                }
            } else {
                failed += 1
            }
        }
        return BucketstepTally(
            judged = ratios.size,
            dry = dry,
            shallow = shallow,
            middle = middle,
            deep = deep,
            surge = surge,
            failed = failed
        )
    }

    /**
     * 便捷重载：double 直接入参，内部包成 spec，走同一判定链路。
     */
    fun classify(waterRatio: Double): BucketstepState = classify(BucketstepSpec(waterRatio = waterRatio))

    /**
     * 阶界查表：按阶位回显下界与上界，供展示与测试对照，不改判定口径。
     */
    fun boundsOf(tier: BucketstepTier): Pair<Double, Double> {
        return when (tier) {
            BucketstepTier.Dry -> B0 to B1
            BucketstepTier.Shallow -> B1 to B2
            BucketstepTier.Middle -> B2 to B3
            BucketstepTier.Deep -> B3 to B4
            BucketstepTier.Surge -> B4 to B5
        }
    }
}
