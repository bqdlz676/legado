package io.legado.app.core.host.tallowblank

import kotlin.math.max
import kotlin.math.min

/**
 * 空态兜底宿主：六种异常输入各走确定分支，返回确定对象，不返 null、不崩。
 * 为什么兜底值写常量：空态必须可复现，测试可逐字段对账，不能每次随机或读系统时钟。
 * 适用条件：入参可空；修复后三项恒为有限正实数。
 */
class TallowBlankHost {

    /** 主入口：可空三尺寸 → 兜底快照。 */
    fun guard(
        heightMm: Double?,
        diameterMm: Double?,
        apertureMm: Double?
    ): TallowBlankModel {
        // 分支一：任一入参为空，按空尺寸整体兜底，三项都给默认值。
        if (heightMm == null || diameterMm == null || apertureMm == null) {
            return fallback(
                BlankCase.EMPTY, heightMm, diameterMm, apertureMm,
                TallowBlankModel.ERR_EMPTY, "存在空尺寸，已按默认灯罩兜底"
            )
        }
        // 分支二：含 NaN 即归全 NaN 路径；部分 NaN 同路兜底，避免 NaN 流入后续比较与钳制。
        if (heightMm.isNaN() || diameterMm.isNaN() || apertureMm.isNaN()) {
            return fallback(
                BlankCase.ALL_NAN, heightMm, diameterMm, apertureMm,
                TallowBlankModel.ERR_ALL_NAN, "含 NaN，已按默认灯罩兜底"
            )
        }
        // 分支三：极巨值超量程，逐项封顶到 MAX，case 记极巨。
        if (heightMm > TallowBlankModel.MAX_DIM_MM ||
            diameterMm > TallowBlankModel.MAX_DIM_MM ||
            apertureMm > TallowBlankModel.MAX_DIM_MM
        ) {
            return TallowBlankModel(
                rawHeight = heightMm,
                rawDiameter = diameterMm,
                rawAperture = apertureMm,
                heightMm = cap(heightMm),
                diameterMm = cap(diameterMm),
                apertureMm = cap(apertureMm),
                caseTag = BlankCase.HUGE,
                recovered = true,
                errorCode = TallowBlankModel.ERR_HUGE,
                errorMessage = "极巨尺寸已封顶"
            )
        }
        // 分支四：零径，口径补默认下限，避免半径分母为零；开孔顺带钳非负。
        if (diameterMm == 0.0) {
            return TallowBlankModel(
                rawHeight = heightMm,
                rawDiameter = diameterMm,
                rawAperture = apertureMm,
                heightMm = heightMm,
                diameterMm = TallowBlankModel.FALLBACK_DIAMETER,
                apertureMm = apertureMm.coerceAtLeast(0.0),
                caseTag = BlankCase.ZERO_DIAMETER,
                recovered = true,
                errorCode = TallowBlankModel.ERR_ZERO_DIAMETER,
                errorMessage = "零径已补默认口径"
            )
        }
        // 分支五：负孔，开孔钳到 0，其余尺寸原样保留。
        if (apertureMm < 0.0) {
            return TallowBlankModel(
                rawHeight = heightMm,
                rawDiameter = diameterMm,
                rawAperture = apertureMm,
                heightMm = heightMm,
                diameterMm = diameterMm,
                apertureMm = 0.0,
                caseTag = BlankCase.NEGATIVE_APERTURE,
                recovered = true,
                errorCode = TallowBlankModel.ERR_NEGATIVE_APERTURE,
                errorMessage = "负孔已钳为零"
            )
        }
        // 分支六：极微正值（含负高/负径，负值同样低于下限），三项封底到 MIN。
        if (heightMm < TallowBlankModel.MIN_DIM_MM ||
            diameterMm < TallowBlankModel.MIN_DIM_MM ||
            apertureMm < TallowBlankModel.MIN_DIM_MM
        ) {
            return TallowBlankModel(
                rawHeight = heightMm,
                rawDiameter = diameterMm,
                rawAperture = apertureMm,
                heightMm = floor(heightMm),
                diameterMm = floor(diameterMm),
                apertureMm = floor(apertureMm),
                caseTag = BlankCase.TINY,
                recovered = true,
                errorCode = TallowBlankModel.ERR_TINY,
                errorMessage = "极微尺寸已封底"
            )
        }
        // 正常态：原样收口，recovered 为 false。
        return TallowBlankModel(
            rawHeight = heightMm,
            rawDiameter = diameterMm,
            rawAperture = apertureMm,
            heightMm = heightMm,
            diameterMm = diameterMm,
            apertureMm = apertureMm,
            caseTag = BlankCase.OK,
            recovered = false,
            errorCode = 0,
            errorMessage = ""
        )
    }

    /** 批量兜底：逐条独立，空态清单长度与入参守恒。 */
    fun guardAll(inputs: List<Triple<Double?, Double?, Double?>>): List<TallowBlankModel> =
        inputs.map { guard(it.first, it.second, it.third) }

    /** 默认兜底三元组导出：供测试与上层空态占位核对常量口径。 */
    fun defaultDimensions(): Triple<Double, Double, Double> = Triple(
        TallowBlankModel.FALLBACK_HEIGHT,
        TallowBlankModel.FALLBACK_DIAMETER,
        TallowBlankModel.FALLBACK_APERTURE
    )

    /** 按标签复述 case：供上层把错误码映射回空态文案，不改标签枚举。 */
    fun describe(caseTag: BlankCase): String = caseTag.tag

    /** 整体兜底工厂：空尺寸与全 NaN 共用同一套默认值。 */
    private fun fallback(
        case: BlankCase,
        rawH: Double?,
        rawD: Double?,
        rawA: Double?,
        code: Int,
        message: String
    ): TallowBlankModel = TallowBlankModel(
        rawHeight = rawH,
        rawDiameter = rawD,
        rawAperture = rawA,
        heightMm = TallowBlankModel.FALLBACK_HEIGHT,
        diameterMm = TallowBlankModel.FALLBACK_DIAMETER,
        apertureMm = TallowBlankModel.FALLBACK_APERTURE,
        caseTag = case,
        recovered = true,
        errorCode = code,
        errorMessage = message
    )

    /** 极巨封顶：超过 MAX 的值压到 MAX，有限值原样保留。 */
    private fun cap(value: Double): Double = min(value, TallowBlankModel.MAX_DIM_MM)

    /** 极微封底：低于 MIN 的值托到 MIN，负值一并托底，保证输出非负有限。 */
    private fun floor(value: Double): Double = max(value, TallowBlankModel.MIN_DIM_MM)

    /** 只判 case 标签：与 guard 分支同口径，不造快照，供上层预览空态类型。 */
    fun classifyTag(
        heightMm: Double?,
        diameterMm: Double?,
        apertureMm: Double?
    ): BlankCase {
        if (heightMm == null || diameterMm == null || apertureMm == null) return BlankCase.EMPTY
        if (heightMm.isNaN() || diameterMm.isNaN() || apertureMm.isNaN()) return BlankCase.ALL_NAN
        if (heightMm > TallowBlankModel.MAX_DIM_MM ||
            diameterMm > TallowBlankModel.MAX_DIM_MM ||
            apertureMm > TallowBlankModel.MAX_DIM_MM
        ) return BlankCase.HUGE
        if (diameterMm == 0.0) return BlankCase.ZERO_DIAMETER
        if (apertureMm < 0.0) return BlankCase.NEGATIVE_APERTURE
        if (heightMm < TallowBlankModel.MIN_DIM_MM ||
            diameterMm < TallowBlankModel.MIN_DIM_MM ||
            apertureMm < TallowBlankModel.MIN_DIM_MM
        ) return BlankCase.TINY
        return BlankCase.OK
    }

    /** 默认值是否全部有限正实数：兜底契约自检，测试可直接断言常量口径安全。 */
    fun defaultsFinite(): Boolean =
        TallowBlankModel.FALLBACK_HEIGHT.isFinite() &&
            TallowBlankModel.FALLBACK_DIAMETER.isFinite() &&
            TallowBlankModel.FALLBACK_APERTURE.isFinite() &&
            TallowBlankModel.FALLBACK_HEIGHT > 0.0 &&
            TallowBlankModel.FALLBACK_DIAMETER > 0.0 &&
            TallowBlankModel.FALLBACK_APERTURE > 0.0

    /** 六种异常态加正常态标签清单：与模型 ALL_CASES 同源，供遍历兜底分支。 */
    fun knownCases(): List<BlankCase> = TallowBlankModel.ALL_CASES

    /** 标签转错误码：与枚举分支对齐，供文案层反查错误口径；正常态返回 0。 */
    fun errorCodeOf(caseTag: BlankCase): Int = when (caseTag) {
        BlankCase.EMPTY -> TallowBlankModel.ERR_EMPTY
        BlankCase.ZERO_DIAMETER -> TallowBlankModel.ERR_ZERO_DIAMETER
        BlankCase.NEGATIVE_APERTURE -> TallowBlankModel.ERR_NEGATIVE_APERTURE
        BlankCase.ALL_NAN -> TallowBlankModel.ERR_ALL_NAN
        BlankCase.HUGE -> TallowBlankModel.ERR_HUGE
        BlankCase.TINY -> TallowBlankModel.ERR_TINY
        BlankCase.OK -> 0
    }
}
