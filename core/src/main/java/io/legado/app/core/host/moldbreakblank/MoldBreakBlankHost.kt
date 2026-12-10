package io.legado.app.core.host.moldbreakblank

/**
 * 兜底 Host：六个工厂方法各对一类极端输入给出确定对象。
 * 铁律：全程不抛异常、不返回 null；所有换算经 BlankMath 兜底，除零与负值已在函数内拦截。
 */
class MoldBreakBlankHost {

    /** 一空：空篆模——几何量全零，粉量燃时压次记零，属于合法空态而非修回。 */
    fun emptyMold(): BlankResult = BlankResult(
        kind = BlankKind.EMPTY_MOLD,
        diameterMm = 0.0,
        lineLengthMm = 0.0,
        grooveWidthMm = 0.0,
        powderGrams = 0.0,
        burnMinutes = 0.0,
        pressTimes = 0,
        recovered = false,
        message = "空篆模：无槽线，粉量与燃时记零"
    )

    /** 二零：零槽宽——槽宽为零则粉柱无法成形，粉量记零；槽线长度仍可给出燃时参考。 */
    fun zeroGroove(length: Double = BlankConst.DEFAULT_LENGTH): BlankResult {
        val safeLength = if (length.isFinite() && length > 0.0) length else 0.0
        return BlankResult(
            kind = BlankKind.ZERO_GROOVE,
            diameterMm = BlankConst.DEFAULT_DIAMETER,
            lineLengthMm = safeLength,
            grooveWidthMm = 0.0,
            powderGrams = 0.0,
            burnMinutes = BlankMath.minutes(safeLength),
            pressTimes = BlankMath.presses(safeLength),
            recovered = false,
            message = "零槽宽：粉量记零，燃时按槽线长度参考"
        )
    }

    /** 三负：负纹路总长——负值钳到零槽线，不进入量程下限，避免凭空造出有效粉柱。 */
    fun negativeLineLength(length: Double = -12.0): BlankResult {
        val safeLength = if (length.isFinite() && length < 0.0) 0.0 else length
        return BlankResult(
            kind = BlankKind.NEGATIVE_LENGTH,
            diameterMm = BlankConst.DEFAULT_DIAMETER,
            lineLengthMm = safeLength,
            grooveWidthMm = BlankConst.DEFAULT_WIDTH,
            powderGrams = 0.0,
            burnMinutes = 0.0,
            pressTimes = 0,
            recovered = true,
            message = "负纹路总长：钳位为零槽线"
        )
    }

    /** 四 NaN：参数全 NaN——三个量替换为默认样例后正常换算，坏分量已修回。 */
    fun allNaN(): BlankResult {
        val d = BlankConst.DEFAULT_DIAMETER
        val l = BlankConst.DEFAULT_LENGTH
        val w = BlankConst.DEFAULT_WIDTH
        val depth = BlankMath.depth(w)
        return BlankResult(
            kind = BlankKind.ALL_NAN,
            diameterMm = d,
            lineLengthMm = l,
            grooveWidthMm = w,
            powderGrams = BlankMath.powder(l, w, depth),
            burnMinutes = BlankMath.minutes(l),
            pressTimes = BlankMath.presses(l),
            recovered = true,
            message = "全 NaN：替换为默认样例参数"
        )
    }

    /** 五巨：极巨超上限——三个量分别钳到量程上限，保留上限处的换算结果。 */
    fun oversized(
        diameter: Double = BlankConst.GIANT_DIAMETER,
        length: Double = BlankConst.GIANT_LENGTH,
        width: Double = BlankConst.GIANT_WIDTH
    ): BlankResult {
        val d = BlankMath.clamp(diameter, BlankConst.DIAMETER_MIN, BlankConst.DIAMETER_MAX, BlankConst.DIAMETER_MAX)
        val l = BlankMath.clamp(length, BlankConst.LENGTH_MIN, BlankConst.LENGTH_MAX, BlankConst.LENGTH_MAX)
        val w = BlankMath.clamp(width, BlankConst.WIDTH_MIN, BlankConst.WIDTH_MAX, BlankConst.WIDTH_MAX)
        val depth = BlankMath.depth(w)
        return BlankResult(
            kind = BlankKind.OVER_LIMIT,
            diameterMm = d,
            lineLengthMm = l,
            grooveWidthMm = w,
            powderGrams = BlankMath.powder(l, w, depth),
            burnMinutes = BlankMath.minutes(l),
            pressTimes = BlankMath.presses(l),
            recovered = true,
            message = "极巨超上限：钳位到量程上限"
        )
    }

    /** 六微：极微低于下限——负值钳到量程下限，给出下限处的最小可用样例。 */
    fun undersized(
        diameter: Double = BlankConst.TINY_DIAMETER,
        length: Double = BlankConst.TINY_LENGTH,
        width: Double = BlankConst.TINY_WIDTH
    ): BlankResult {
        val d = BlankMath.clamp(diameter, BlankConst.DIAMETER_MIN, BlankConst.DIAMETER_MAX, BlankConst.DIAMETER_MIN)
        val l = BlankMath.clamp(length, BlankConst.LENGTH_MIN, BlankConst.LENGTH_MAX, BlankConst.LENGTH_MIN)
        val w = BlankMath.clamp(width, BlankConst.WIDTH_MIN, BlankConst.WIDTH_MAX, BlankConst.WIDTH_MIN)
        val depth = BlankMath.depth(w)
        return BlankResult(
            kind = BlankKind.UNDER_LIMIT,
            diameterMm = d,
            lineLengthMm = l,
            grooveWidthMm = w,
            powderGrams = BlankMath.powder(l, w, depth),
            burnMinutes = BlankMath.minutes(l),
            pressTimes = BlankMath.presses(l),
            recovered = true,
            message = "极微低于下限：钳位到量程下限"
        )
    }

    /** 六类一次取齐：顺序固定为空/零/负/NaN/巨/微，供统计与回归对照。 */
    fun allSix(): List<BlankResult> = listOf(
        emptyMold(),
        zeroGroove(),
        negativeLineLength(),
        allNaN(),
        oversized(),
        undersized()
    )

    /** 健全性检查：对象非空、数值有限、换算量非负；任一不满足返回 false 交上层排查。 */
    fun sanityCheck(result: BlankResult): Boolean {
        if (!result.diameterMm.isFinite()) return false
        if (!result.lineLengthMm.isFinite()) return false
        if (!result.grooveWidthMm.isFinite()) return false
        if (result.powderGrams < 0.0) return false
        if (result.burnMinutes < 0.0) return false
        if (result.pressTimes < 0) return false
        return true
    }

    /** 严重度归类：空模与零槽宽属合法空态；负长/超巨/极微属钳位修回；全 NaN 属兜底替换。 */
    fun severityOf(kind: BlankKind): DefectSeverity = when (kind) {
        BlankKind.EMPTY_MOLD, BlankKind.ZERO_GROOVE -> DefectSeverity.EMPTY_STATE
        BlankKind.NEGATIVE_LENGTH, BlankKind.OVER_LIMIT, BlankKind.UNDER_LIMIT -> DefectSeverity.RECOVERABLE
        BlankKind.ALL_NAN -> DefectSeverity.SAFE_FALLBACK
    }

    /** 可读描述：把类别、几何量与换算量拼成一行注记，供日志与报表直出。 */
    fun describe(result: BlankResult): String =
        "${result.kind.label}：径 ${result.diameterMm} mm，槽线 ${result.lineLengthMm} mm，" +
            "槽宽 ${result.grooveWidthMm} mm，粉 ${result.powderGrams} g，燃 ${result.burnMinutes} min"
}
