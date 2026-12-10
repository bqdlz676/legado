package io.legado.app.core.host.bellowsstep

import kotlin.math.min

/**
 * 锻打力度五阶判定器（纯 JVM：不读时钟、不做 IO、不持线程）。
 *
 * 区间口径：下闭上开 `[下界, 上界)`，四条边界值归属高一阶——
 * 恰好 10.0 归整型、恰好 30.0 归定型、恰好 60.0 归锻合、恰好 100.0 归大锤；
 * 归属写死在 [tierOf] 的依次比较里，不做插值、不留中间态。
 * 适用条件：力度为非负有限 Double；NaN 与负值分码返回非法快照，不抛异常。
 */
class BellowsstepHost(
    private val boundaries: StepBoundaries = StepBoundaries.DEFAULT
) {

    /** 最近一次判定回执；初始为零值快照，字段永不为 null。 */
    private var lastResult: StepResult = initialResult()

    /** 当前快照只读出口。 */
    val state: StepResult
        get() = lastResult

    /**
     * 主入口：传入力度，返回落阶回执。
     * 同参重复判定结果一致：纯函数无随机无时序，幂等可重放。
     */
    fun classify(force: Double): StepResult {
        val code = validate(force)
        val result = if (code == StepErrorCode.OK) buildValid(force) else buildInvalid(code)
        lastResult = result
        return result
    }

    /**
     * 入参校验：先拦非有限（NaN / ±Inf）再拦负值。
     * 为什么非有限先判：NaN、±Inf 与任何数比较都为 false 或越界，先判 `< 0` 会漏网，Inf 落阶会顶到最高档，把边界比较全部带偏。
     */
    private fun validate(force: Double): StepErrorCode {
        if (!force.isFinite()) return StepErrorCode.FORCE_NAN
        if (force < 0.0) return StepErrorCode.FORCE_NEGATIVE
        return StepErrorCode.OK
    }

    /** 合法路径：定阶、取区间、算贴界与余量，一次拼齐回执。 */
    private fun buildValid(force: Double): StepResult {
        val tier = tierOf(force)
        val lower = lowerBoundOf(tier)
        val upper = upperBoundOf(tier)
        val hit = isOnBoundary(force)
        return StepResult(
            tier = tier,
            force = force,
            lowerBound = lower,
            upperBound = upper,
            boundaryHit = hit,
            distanceToLower = force - lower,
            distanceToUpper = if (upper.isInfinite()) Double.POSITIVE_INFINITY else upper - force,
            errorCode = StepErrorCode.OK,
            message = "落入${tier.label}阶"
        )
    }

    /** 非法路径：阶位回退 TAP 占位，余量回退 0.0，错误码与说明随回执返回。 */
    private fun buildInvalid(code: StepErrorCode): StepResult = StepResult(
        tier = StepTier.TAP,
        force = 0.0,
        lowerBound = 0.0,
        upperBound = boundaries.tapCeil,
        boundaryHit = false,
        distanceToLower = 0.0,
        distanceToUpper = 0.0,
        errorCode = code,
        message = messageFor(code)
    )

    /**
     * 落阶：依次与四条上界比较，先满足的段即落阶。
     * 为什么用 `<` 而不是 `<=`：下界含、上界不含，等于上界时落入下一段，边界归属由此写死。
     */
    private fun tierOf(force: Double): StepTier = when {
        force < boundaries.tapCeil -> StepTier.TAP
        force < boundaries.shapeCeil -> StepTier.SHAPE
        force < boundaries.setCeil -> StepTier.SET
        force < boundaries.weldCeil -> StepTier.WELD
        else -> StepTier.SLEDGE
    }

    /** 各阶下界：与区间口径一一对应，大锤下界即锻合上界。 */
    private fun lowerBoundOf(tier: StepTier): Double = when (tier) {
        StepTier.TAP -> 0.0
        StepTier.SHAPE -> boundaries.tapCeil
        StepTier.SET -> boundaries.shapeCeil
        StepTier.WELD -> boundaries.setCeil
        StepTier.SLEDGE -> boundaries.weldCeil
    }

    /** 各阶上界：轻敲到锻合上界为对应分界，大锤上界为正无穷。 */
    private fun upperBoundOf(tier: StepTier): Double = when (tier) {
        StepTier.TAP -> boundaries.tapCeil
        StepTier.SHAPE -> boundaries.shapeCeil
        StepTier.SET -> boundaries.setCeil
        StepTier.WELD -> boundaries.weldCeil
        StepTier.SLEDGE -> Double.POSITIVE_INFINITY
    }

    /** 是否恰好压在四条边界之一：浮点按相等比对，调用方传入的边界值应为整常数。 */
    private fun isOnBoundary(force: Double): Boolean = boundaries.thresholds().any { it == force }

    /** 高一阶：大锤已是顶阶，返回自身，避免越界取阶。 */
    fun nextTier(tier: StepTier): StepTier = when (tier) {
        StepTier.TAP -> StepTier.SHAPE
        StepTier.SHAPE -> StepTier.SET
        StepTier.SET -> StepTier.WELD
        StepTier.WELD -> StepTier.SLEDGE
        StepTier.SLEDGE -> StepTier.SLEDGE
    }

    /** 低一阶：轻敲已是底阶，返回自身，避免越界取阶。 */
    fun previousTier(tier: StepTier): StepTier = when (tier) {
        StepTier.TAP -> StepTier.TAP
        StepTier.SHAPE -> StepTier.TAP
        StepTier.SET -> StepTier.SHAPE
        StepTier.WELD -> StepTier.SET
        StepTier.SLEDGE -> StepTier.WELD
    }

    /** 取某一阶的区间描述：供上层绘制力度刻度带，口径与落阶判定同源。 */
    fun intervalOf(tier: StepTier): StepInterval = StepInterval(
        tier = tier,
        lower = lowerBoundOf(tier),
        upper = upperBoundOf(tier)
    )

    /**
     * 把力度收进指定阶区间：低于下界托到下界，高于上界压到上界内沿。
     * 为什么上界留 1e-9 内沿：区间上界不含，若直接给到上界值会落进高一阶，收束结果必须留在本阶内。
     */
    fun clampToTier(tier: StepTier, force: Double): Double {
        val lower = lowerBoundOf(tier)
        val upper = upperBoundOf(tier)
        if (force.isNaN()) return lower
        if (force <= lower) return lower
        if (upper.isInfinite()) return force
        val innerUpper = upper - 1e-9
        return min(force, innerUpper)
    }

    /** 两阶是否相邻：相邻阶才可在工序间顺滑过渡，跳阶需要换工装。 */
    fun adjacent(a: StepTier, b: StepTier): Boolean = nextTier(a) == b || previousTier(a) == b

    /** 阶位次序：轻敲为 0，大锤为 4，供排序与进度展示。 */
    fun tierRank(tier: StepTier): Int = tier.ordinal

    /** 错误码到中文提示的映射：文案只做展示，判定以枚举码为准。 */
    private fun messageFor(code: StepErrorCode): String = when (code) {
        StepErrorCode.OK -> "落入阶位"
        StepErrorCode.FORCE_NAN -> "力度不是数字，无法落阶"
        StepErrorCode.FORCE_NEGATIVE -> "力度为负，非法输入"
    }

    /** 初始零值快照：尚未判定时阶位为 TAP 占位，消息标明未判定状态。 */
    private fun initialResult(): StepResult = StepResult(
        tier = StepTier.TAP,
        force = 0.0,
        lowerBound = 0.0,
        upperBound = boundaries.tapCeil,
        boundaryHit = false,
        distanceToLower = 0.0,
        distanceToUpper = 0.0,
        errorCode = StepErrorCode.OK,
        message = "尚未判定"
    )
}
