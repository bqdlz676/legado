package io.legado.app.core.host.oiljarblank

/**
 * 六种兜底宿主：识别坏输入类别 → 恢复出安全参数 → 输出确定 BlankState。
 * 识别优先级写死在 resolve 内：全 NaN 最先判，避免 NaN 比较静默落进物理非法分支；
 * 其后按 空槽 → 零楔 → 负层 → 极巨 → 极微 逐级判定。
 */
class OiljarblankHost(private val spec: BlankSpec = BlankSpec.DEFAULT) {

    private var lastState: BlankState = BlankState.empty(0L)
    private var handledCount: Int = 0
    private var recoveredCount: Int = 0
    private var emptyTroughCount: Int = 0
    private var zeroWedgeCount: Int = 0
    private var negativeLayerCount: Int = 0
    private var allNanCount: Int = 0
    private var oversizedCount: Int = 0
    private var tinyCount: Int = 0
    private var lastCase: BlankCase? = null

    /** 处理单条入参，返回带安全值的确定状态。
     *  恢复口径：能夹紧的（极巨 / 极微）夹紧到边界；物理不成立或缺失的回到默认尺度。 */
    fun resolve(input: BlankInput, nowMs: Long): BlankState {
        handledCount += 1

        val allMissing = isMissing(input.lengthMm) && isMissing(input.widthMm) &&
            isMissing(input.wedgeMm) && isMissing(input.layerMm)

        val case: BlankCase? = when {
            allMissing -> BlankCase.ALL_NAN
            input.lengthMm <= 0.0 || input.widthMm <= 0.0 -> BlankCase.EMPTY_TROUGH
            input.wedgeMm <= 0.0 -> BlankCase.ZERO_WEDGE
            input.layerMm < 0.0 -> BlankCase.NEGATIVE_LAYER
            isOversized(input) -> BlankCase.OVERSIZED
            isTiny(input) -> BlankCase.TINY
            else -> null
        }

        val safe = recover(input, case)
        val recovered = case != null
        if (recovered) recoveredCount += 1
        when (case) {
            BlankCase.EMPTY_TROUGH -> emptyTroughCount += 1
            BlankCase.ZERO_WEDGE -> zeroWedgeCount += 1
            BlankCase.NEGATIVE_LAYER -> negativeLayerCount += 1
            BlankCase.ALL_NAN -> allNanCount += 1
            BlankCase.OVERSIZED -> oversizedCount += 1
            BlankCase.TINY -> tinyCount += 1
            null -> Unit
        }
        lastCase = case

        val state = BlankState(
            case = case,
            recovered = recovered,
            safeLengthMm = safe.first,
            safeWidthMm = safe.second,
            safeWedgeMm = safe.third,
            safeLayerMm = safe.fourth,
            note = noteFor(case),
            snapshotAtMs = nowMs
        )
        lastState = state
        return state
    }

    /** 批量处理：保持入参顺序逐条兜底，空列表返回空集合，不抛异常。 */
    fun resolveAll(inputs: List<BlankInput>, nowMs: Long): List<BlankState> {
        return inputs.map { resolve(it, nowMs) }
    }

    /** 复位：清空计数与最近状态。 */
    fun reset(nowMs: Long): BlankState {
        handledCount = 0
        recoveredCount = 0
        emptyTroughCount = 0
        zeroWedgeCount = 0
        negativeLayerCount = 0
        allNanCount = 0
        oversizedCount = 0
        tinyCount = 0
        lastCase = null
        lastState = BlankState.empty(nowMs)
        return lastState
    }

    /** 取最近一次兜底状态。 */
    fun current(): BlankState = lastState

    /** 汇总当前统计快照。 */
    fun stats(): OiljarblankStats = OiljarblankStats(
        handledCount = handledCount,
        recoveredCount = recoveredCount,
        emptyTroughCount = emptyTroughCount,
        zeroWedgeCount = zeroWedgeCount,
        negativeLayerCount = negativeLayerCount,
        allNanCount = allNanCount,
        oversizedCount = oversizedCount,
        tinyCount = tinyCount,
        lastCase = lastCase,
        snapshotAtMs = lastState.snapshotAtMs
    )

    /** 极巨判定：任一有限值超出对应上限；缺失值不参与极巨比较。 */
    private fun isOversized(input: BlankInput): Boolean {
        return (!isMissing(input.lengthMm) && input.lengthMm > spec.maxLengthMm) ||
            (!isMissing(input.widthMm) && input.widthMm > spec.maxWidthMm) ||
            (!isMissing(input.wedgeMm) && input.wedgeMm > spec.maxWedgeMm) ||
            (!isMissing(input.layerMm) && input.layerMm > spec.maxLayerMm)
    }

    /** 极微判定：任一有限正值低于对应下限；缺失值按不可用处理，归入极微恢复口径。 */
    private fun isTiny(input: BlankInput): Boolean {
        val lengthTiny = !isMissing(input.lengthMm) && input.lengthMm in 0.0..spec.minLengthMm
        val widthTiny = !isMissing(input.widthMm) && input.widthMm in 0.0..spec.minWidthMm
        val wedgeTiny = !isMissing(input.wedgeMm) && input.wedgeMm in 0.0..spec.minWedgeMm
        val layerTiny = !isMissing(input.layerMm) && input.layerMm in 0.0..spec.minLayerMm
        val partialMissing = isMissing(input.lengthMm) || isMissing(input.widthMm) ||
            isMissing(input.wedgeMm) || isMissing(input.layerMm)
        return lengthTiny || widthTiny || wedgeTiny || layerTiny || partialMissing
    }

    /** 按情形恢复安全参数。
     *  四元组依次为 长 / 宽 / 楔厚 / 料层厚；正常输入原样回传。 */
    private fun recover(input: BlankInput, case: BlankCase?): Quadruple {
        return when (case) {
            BlankCase.ALL_NAN -> Quadruple(
                spec.defaultLengthMm, spec.defaultWidthMm,
                spec.defaultWedgeMm, spec.defaultLayerMm
            )
            BlankCase.EMPTY_TROUGH -> Quadruple(
                if (input.lengthMm <= 0.0 || isMissing(input.lengthMm)) spec.defaultLengthMm else input.lengthMm,
                if (input.widthMm <= 0.0 || isMissing(input.widthMm)) spec.defaultWidthMm else input.widthMm,
                clampOrDefault(input.wedgeMm, spec.minWedgeMm, spec.maxWedgeMm, spec.defaultWedgeMm),
                clampOrDefault(input.layerMm, spec.minLayerMm, spec.maxLayerMm, spec.defaultLayerMm)
            )
            BlankCase.ZERO_WEDGE -> Quadruple(
                clampOrDefault(input.lengthMm, spec.minLengthMm, spec.maxLengthMm, spec.defaultLengthMm),
                clampOrDefault(input.widthMm, spec.minWidthMm, spec.maxWidthMm, spec.defaultWidthMm),
                spec.defaultWedgeMm,
                clampOrDefault(input.layerMm, spec.minLayerMm, spec.maxLayerMm, spec.defaultLayerMm)
            )
            BlankCase.NEGATIVE_LAYER -> Quadruple(
                clampOrDefault(input.lengthMm, spec.minLengthMm, spec.maxLengthMm, spec.defaultLengthMm),
                clampOrDefault(input.widthMm, spec.minWidthMm, spec.maxWidthMm, spec.defaultWidthMm),
                clampOrDefault(input.wedgeMm, spec.minWedgeMm, spec.maxWedgeMm, spec.defaultWedgeMm),
                spec.defaultLayerMm
            )
            BlankCase.OVERSIZED -> Quadruple(
                clampOrDefault(input.lengthMm, spec.minLengthMm, spec.maxLengthMm, spec.defaultLengthMm),
                clampOrDefault(input.widthMm, spec.minWidthMm, spec.maxWidthMm, spec.defaultWidthMm),
                clampOrDefault(input.wedgeMm, spec.minWedgeMm, spec.maxWedgeMm, spec.defaultWedgeMm),
                clampOrDefault(input.layerMm, spec.minLayerMm, spec.maxLayerMm, spec.defaultLayerMm)
            )
            BlankCase.TINY -> Quadruple(
                clampOrDefault(input.lengthMm, spec.minLengthMm, spec.maxLengthMm, spec.defaultLengthMm),
                clampOrDefault(input.widthMm, spec.minWidthMm, spec.maxWidthMm, spec.defaultWidthMm),
                clampOrDefault(input.wedgeMm, spec.minWedgeMm, spec.maxWedgeMm, spec.defaultWedgeMm),
                clampOrDefault(input.layerMm, spec.minLayerMm, spec.maxLayerMm, spec.defaultLayerMm)
            )
            null -> Quadruple(
                input.lengthMm, input.widthMm, input.wedgeMm, input.layerMm
            )
        }
    }

    /** 情形注记：随状态带出，便于界面标注兜底原因；正常输入标注参数可用。 */
    private fun noteFor(case: BlankCase?): String = when (case) {
        BlankCase.EMPTY_TROUGH -> "榨槽为空，槽长槽宽已回默认尺度"
        BlankCase.ZERO_WEDGE -> "楔厚为零，已回默认楔厚"
        BlankCase.NEGATIVE_LAYER -> "料层为负，已回默认料层厚"
        BlankCase.ALL_NAN -> "参数全缺，四项均回默认尺度"
        BlankCase.OVERSIZED -> "参数超上限，已夹紧到标定上限"
        BlankCase.TINY -> "参数低于下限，已夹紧到标定下限"
        null -> "参数在标定区间内"
    }

    /** 内部四元组：避免恢复过程在宿主内散落四个临时变量。 */
    private data class Quadruple(
        val first: Double,
        val second: Double,
        val third: Double,
        val fourth: Double
    )
}
