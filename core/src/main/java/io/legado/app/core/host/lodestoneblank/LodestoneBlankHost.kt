package io.legado.app.core.host.lodestoneblank

/**
 * 兜底 Host：识别六类异常输入并折算为确定的安全对象。
 *
 * 规则：
 * - 判定先于折算：按 NaN → 空盘面 → 零盘径 → 负计数 → 极巨 → 极微 → 正常的
 *   优先级收口，每类输入只归一个情形，避免重复记档；
 * - 所有分支都返回 [LodestoneBlankFallback]，字段齐全，不返回 null、不抛异常；
 * - 安全缺省值取自常量，折算口径可复现。
 */
class LodestoneBlankHost {

    /** 主入口：对一条入参做兜底识别与折算。
     *  适用条件：入参可为任意 Double 组合，含 NaN、零、负、越界值。 */
    fun resolve(input: LodestoneBlankInput): LodestoneBlankFallback {
        // 第一步：NaN 收口。任一分量为 NaN 都无法进入几何运算，
        // 并入“参数全 NaN”同一兜底；部分 NaN 与全 NaN 在处置上一致。
        if (input.diameterMm.isNaN() || input.ringCount.isNaN() ||
            input.tickCount.isNaN()
        ) {
            return buildAllNan(input)
        }

        // 第二步：空盘面识别。三个量同为零占位，等同于尚未录入盘面。
        if (input.diameterMm == 0.0 && input.ringCount == 0.0 && input.tickCount == 0.0) {
            return buildEmptyDial(input)
        }

        // 第三步：零盘径识别。直径为零构不成圆面，计数是否为正不再重要。
        if (input.diameterMm == 0.0) {
            return buildZeroDiameter(input)
        }

        // 第四步：负计数识别。圈数或刻度数为负，均分方向无意义。
        if (input.ringCount < 0.0 || input.tickCount < 0.0) {
            return buildNegativeRings(input)
        }

        // 第五步：极巨识别。直径超过上限（含无穷大）按超上限兜底。
        if (!input.diameterMm.isFinite() ||
            input.diameterMm > LodestoneBlankConstants.MAX_DIAMETER_MM
        ) {
            return buildOversize(input)
        }

        // 第六步：极微识别。直径低于可加工下限，按下限兜底。
        if (input.diameterMm < LodestoneBlankConstants.MIN_DIAMETER_MM) {
            return buildUndersize(input)
        }

        // 第七步：正常件。安全值即原值，标记为未触发兜底。
        return buildNormal(input)
    }

    /** 参数全 NaN 兜底：三项计数与盘径全部回落安全缺省。 */
    private fun buildAllNan(input: LodestoneBlankInput): LodestoneBlankFallback {
        return LodestoneBlankFallback(
            case = LodestoneBlankCase.ALL_NAN,
            code = LodestoneBlankCode.ERR_ALL_NAN.code,
            message = LodestoneBlankCode.ERR_ALL_NAN.reason,
            handled = true,
            safeDiameterMm = LodestoneBlankConstants.SAFE_DIAMETER_MM,
            safeRingCount = LodestoneBlankConstants.SAFE_RING_COUNT,
            safeTickCount = LodestoneBlankConstants.SAFE_TICK_COUNT,
            rawDiameter = input.diameterMm,
            rawRingCount = input.ringCount,
            rawTickCount = input.tickCount
        )
    }

    /** 空盘面兜底：按常规手持罗盘缺省值补全。 */
    private fun buildEmptyDial(input: LodestoneBlankInput): LodestoneBlankFallback {
        return LodestoneBlankFallback(
            case = LodestoneBlankCase.EMPTY_DIAL,
            code = LodestoneBlankCode.ERR_EMPTY_DIAL.code,
            message = LodestoneBlankCode.ERR_EMPTY_DIAL.reason,
            handled = true,
            safeDiameterMm = LodestoneBlankConstants.SAFE_DIAMETER_MM,
            safeRingCount = LodestoneBlankConstants.SAFE_RING_COUNT,
            safeTickCount = LodestoneBlankConstants.SAFE_TICK_COUNT,
            rawDiameter = input.diameterMm,
            rawRingCount = input.ringCount,
            rawTickCount = input.tickCount
        )
    }

    /** 零盘径兜底：盘径回落安全缺省，计数沿用原值中的正值。 */
    private fun buildZeroDiameter(input: LodestoneBlankInput): LodestoneBlankFallback {
        return LodestoneBlankFallback(
            case = LodestoneBlankCase.ZERO_DIAMETER,
            code = LodestoneBlankCode.ERR_ZERO_DIAMETER.code,
            message = LodestoneBlankCode.ERR_ZERO_DIAMETER.reason,
            handled = true,
            safeDiameterMm = LodestoneBlankConstants.SAFE_DIAMETER_MM,
            safeRingCount = positiveOrSafe(input.ringCount, LodestoneBlankConstants.SAFE_RING_COUNT),
            safeTickCount = positiveOrSafe(input.tickCount, LodestoneBlankConstants.SAFE_TICK_COUNT),
            rawDiameter = input.diameterMm,
            rawRingCount = input.ringCount,
            rawTickCount = input.tickCount
        )
    }

    /** 负计数兜底：盘径若为正则沿用，两项计数回落安全缺省。 */
    private fun buildNegativeRings(input: LodestoneBlankInput): LodestoneBlankFallback {
        return LodestoneBlankFallback(
            case = LodestoneBlankCase.NEGATIVE_RINGS,
            code = LodestoneBlankCode.ERR_NEGATIVE_RINGS.code,
            message = LodestoneBlankCode.ERR_NEGATIVE_RINGS.reason,
            handled = true,
            safeDiameterMm = if (input.diameterMm > 0.0) input.diameterMm
            else LodestoneBlankConstants.SAFE_DIAMETER_MM,
            safeRingCount = LodestoneBlankConstants.SAFE_RING_COUNT,
            safeTickCount = LodestoneBlankConstants.SAFE_TICK_COUNT,
            rawDiameter = input.diameterMm,
            rawRingCount = input.ringCount,
            rawTickCount = input.tickCount
        )
    }

    /** 极巨兜底：盘径压到加工上限，计数取正值或安全缺省。 */
    private fun buildOversize(input: LodestoneBlankInput): LodestoneBlankFallback {
        return LodestoneBlankFallback(
            case = LodestoneBlankCase.OVERSIZE,
            code = LodestoneBlankCode.ERR_OVERSIZE.code,
            message = LodestoneBlankCode.ERR_OVERSIZE.reason,
            handled = true,
            safeDiameterMm = LodestoneBlankConstants.MAX_DIAMETER_MM,
            safeRingCount = positiveOrSafe(input.ringCount, LodestoneBlankConstants.SAFE_RING_COUNT),
            safeTickCount = positiveOrSafe(input.tickCount, LodestoneBlankConstants.SAFE_TICK_COUNT),
            rawDiameter = input.diameterMm,
            rawRingCount = input.ringCount,
            rawTickCount = input.tickCount
        )
    }

    /** 极微兜底：盘径抬到加工下限，计数取正值或安全缺省。 */
    private fun buildUndersize(input: LodestoneBlankInput): LodestoneBlankFallback {
        return LodestoneBlankFallback(
            case = LodestoneBlankCase.UNDERSIZE,
            code = LodestoneBlankCode.ERR_UNDERSIZE.code,
            message = LodestoneBlankCode.ERR_UNDERSIZE.reason,
            handled = true,
            safeDiameterMm = LodestoneBlankConstants.MIN_DIAMETER_MM,
            safeRingCount = positiveOrSafe(input.ringCount, LodestoneBlankConstants.SAFE_RING_COUNT),
            safeTickCount = positiveOrSafe(input.tickCount, LodestoneBlankConstants.SAFE_TICK_COUNT),
            rawDiameter = input.diameterMm,
            rawRingCount = input.ringCount,
            rawTickCount = input.tickCount
        )
    }

    /** 正常件：安全值原样回填，handled 标记为 false。 */
    private fun buildNormal(input: LodestoneBlankInput): LodestoneBlankFallback {
        return LodestoneBlankFallback(
            case = LodestoneBlankCase.NORMAL,
            code = LodestoneBlankCode.OK.code,
            message = LodestoneBlankCode.OK.reason,
            handled = false,
            safeDiameterMm = input.diameterMm,
            safeRingCount = input.ringCount,
            safeTickCount = input.tickCount,
            rawDiameter = input.diameterMm,
            rawRingCount = input.ringCount,
            rawTickCount = input.tickCount
        )
    }

    /** 正数沿用，非正回落安全缺省；用于计数折算，避免带出零或负值。 */
    private fun positiveOrSafe(raw: Double, safe: Double): Double {
        return if (raw > 0.0) raw else safe
    }

    /** 幂等自检：同一入参识别两次，情形与安全值必须一致。 */
    fun sameInputTwice(input: LodestoneBlankInput): Boolean {
        val first = resolve(input)
        val second = resolve(input)
        return first.case == second.case &&
            first.safeDiameterMm == second.safeDiameterMm &&
            first.safeRingCount == second.safeRingCount &&
            first.safeTickCount == second.safeTickCount
    }

    /** 六类兜底情形目录：供注记层与测试层核对覆盖口径。 */
    fun fallbackCatalog(): List<LodestoneBlankCase> {
        return LodestoneBlankCase.values().filter { it.isFallback }
    }
}
