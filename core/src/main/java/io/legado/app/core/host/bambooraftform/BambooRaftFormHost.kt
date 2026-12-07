package io.legado.app.core.host.bambooraftform

import kotlin.math.ceil
import kotlin.math.max

/**
 * 竹筏形制核定 Host（bambooraftform）。
 *
 * 职责：校验排长、排宽、竹径 → 算竹根数 → 算排水体积 → 算额定载重。
 * 越界一律返回错误码与归零兜底值，不抛异常；所有除法先判除数，禁除零。
 */
object BambooRaftFormHost {

    /** 判断一个双精度值是否为有限数（非 NaN、非正负无穷）。NaN 与无穷在后续比较里会静默失真，先拦在入口。 */
    private fun isFinite(value: Double): Boolean = value.isFinite()

    /**
     * 校验入口参数，返回错误码；合法返回 CODE_OK。
     *
     * 校验顺序固定为先排长、后排宽、再竹径：与竹筏下料顺序一致（先定料长，再排幅面，最后选竹径），
     * 错误码也就近对应第一道出问题的工序，便于工艺注记回溯。
     */
    fun validate(lengthM: Double, widthM: Double, diameterCm: Double): Int {
        if (!isFinite(lengthM) || lengthM < BambooRaftFormModel.LENGTH_MIN || lengthM > BambooRaftFormModel.LENGTH_MAX) {
            return BambooRaftFormModel.CODE_LENGTH
        }
        if (!isFinite(widthM) || widthM < BambooRaftFormModel.WIDTH_MIN || widthM > BambooRaftFormModel.WIDTH_MAX) {
            return BambooRaftFormModel.CODE_WIDTH
        }
        if (!isFinite(diameterCm) || diameterCm < BambooRaftFormModel.DIAMETER_MIN || diameterCm > BambooRaftFormModel.DIAMETER_MAX) {
            return BambooRaftFormModel.CODE_DIAMETER
        }
        return BambooRaftFormModel.CODE_OK
    }

    /**
     * 计算竹根数。
     *
     * 口径：竹杆纵向通长铺设，根数由横向排宽排满竹径截面决定，根数 = ceil(排宽 / 竹径米)。
     * 为什么向上取整：排宽是成品幅面要求，少一根就出现通长缝隙，宁多一根削边，不留空档。
     * 竹径已在上一步校验为正有限数，此处除法不存在除零；再用 max 兜一道零根以防边界误算。
     */
    fun poleCount(widthM: Double, diameterCm: Double): Int {
        val diameterM = diameterCm / 100.0
        if (diameterM <= 0.0 || !diameterM.isFinite()) return 0
        return max(1, ceil(widthM / diameterM).toInt())
    }

    /**
     * 计算排水体积（立方米）。
     *
     * 口径：每根竹杆按完整圆柱体积计（截面 × 料长），整排体积 = 单根截面 × 料长 × 根数。
     * 为什么按整根计：本模型核定的是筏身浮态上限，假定竹杆全部吃水到上沿，
     * 体积偏保守，额定载重再由安全系数折减，不会高估运力。
     */
    fun displacementM3(lengthM: Double, widthM: Double, diameterCm: Double, poles: Int): Double {
        val geometry = PoleGeometry.fromDiameterCm(diameterCm) ?: return 0.0
        if (poles <= 0 || lengthM <= 0.0) return 0.0
        return geometry.crossSectionM2 * lengthM * poles
    }

    /**
     * 计算额定载重（千克）。
     *
     * 口径：单根净浮力质量 =（水密度 − 竹密度）× 体积；整排净浮力再乘安全系数得额定载重。
     * 为什么减去竹自重：排水体积先托起竹杆自身，剩余浮力才承载人和货；不减自重会把筏材重量算成运力。
     * 体积非正或密度差非正时返回 0.0，不产生负载重。
     */
    fun ratedLoadKg(displacementM3: Double): Double {
        if (displacementM3 <= 0.0 || !displacementM3.isFinite()) return 0.0
        val netDensity = BambooRaftFormModel.WATER_DENSITY - BambooRaftFormModel.BAMBOO_DENSITY
        if (netDensity <= 0.0) return 0.0
        return BambooRaftFormModel.SAFETY_FACTOR * netDensity * displacementM3
    }

    /** 错误码对应的工艺说明文案；新增错误码时在此补一条，避免文案散落在各分支。 */
    private fun messageFor(code: Int): String = when (code) {
        BambooRaftFormModel.CODE_OK -> "形制核定通过"
        BambooRaftFormModel.CODE_LENGTH -> "排长不在合理区间（${BambooRaftFormModel.LENGTH_MIN}–${BambooRaftFormModel.LENGTH_MAX} 米）"
        BambooRaftFormModel.CODE_WIDTH -> "排宽不在合理区间（${BambooRaftFormModel.WIDTH_MIN}–${BambooRaftFormModel.WIDTH_MAX} 米）"
        BambooRaftFormModel.CODE_DIAMETER -> "竹径不在合理区间（${BambooRaftFormModel.DIAMETER_MIN}–${BambooRaftFormModel.DIAMETER_MAX} 厘米）"
        BambooRaftFormModel.CODE_DIVZERO -> "除数为零，已按非法输入兜底"
        else -> "未知输入错误"
    }

    /**
     * 主入口：由三项入参一次性核定形制。
     *
     * 流程：先校验 → 非法直接返回归零兜底；合法依次算根数、体积、载重。
     * 任一步中途出现非有限数，都回落到错误码分支，保证返回值始终是确定对象。
     */
    fun form(lengthM: Double, widthM: Double, diameterCm: Double): BambooRaftFormResult {
        val code = validate(lengthM, widthM, diameterCm)
        if (code != BambooRaftFormModel.CODE_OK) {
            return BambooRaftFormResult.invalid(code, messageFor(code))
        }
        val poles = poleCount(widthM, diameterCm)
        if (poles <= 0) {
            return BambooRaftFormResult.invalid(BambooRaftFormModel.CODE_DIVZERO, messageFor(BambooRaftFormModel.CODE_DIVZERO))
        }
        val volume = displacementM3(lengthM, widthM, diameterCm, poles)
        val load = ratedLoadKg(volume)
        if (!volume.isFinite() || !load.isFinite()) {
            return BambooRaftFormResult.invalid(BambooRaftFormModel.CODE_DIVZERO, messageFor(BambooRaftFormModel.CODE_DIVZERO))
        }
        return BambooRaftFormResult.valid(poles, volume, load)
    }

    /**
     * 逐字段检查：返回排长、排宽、竹径三项各自的合法状态。
     * 为什么逐字段出结果：主入口只给第一个错误码，备料预检需要一次看清哪几项越界，
     * 避免改完一项再跑一次才暴露下一项。
     */
    fun checkDimensions(lengthM: Double, widthM: Double, diameterCm: Double): List<DimensionCheck> {
        val lengthOk = isFinite(lengthM) && lengthM >= BambooRaftFormModel.LENGTH_MIN && lengthM <= BambooRaftFormModel.LENGTH_MAX
        val widthOk = isFinite(widthM) && widthM >= BambooRaftFormModel.WIDTH_MIN && widthM <= BambooRaftFormModel.WIDTH_MAX
        val diameterOk = isFinite(diameterCm) && diameterCm >= BambooRaftFormModel.DIAMETER_MIN && diameterCm <= BambooRaftFormModel.DIAMETER_MAX
        return listOf(
            DimensionCheck("排长", lengthOk, lengthM,
                "${BambooRaftFormModel.LENGTH_MIN}–${BambooRaftFormModel.LENGTH_MAX} 米",
                if (lengthOk) "排长在区间内" else "排长越界或非有限数"),
            DimensionCheck("排宽", widthOk, widthM,
                "${BambooRaftFormModel.WIDTH_MIN}–${BambooRaftFormModel.WIDTH_MAX} 米",
                if (widthOk) "排宽在区间内" else "排宽越界或非有限数"),
            DimensionCheck("竹径", diameterOk, diameterCm,
                "${BambooRaftFormModel.DIAMETER_MIN}–${BambooRaftFormModel.DIAMETER_MAX} 厘米",
                if (diameterOk) "竹径在区间内" else "竹径越界或非有限数"),
        )
    }

    /** 筏身平面面积（平方米）；长宽非正时返回 0.0，不产生负面积。 */
    fun hullAreaM2(lengthM: Double, widthM: Double): Double {
        if (lengthM <= 0.0 || widthM <= 0.0 || !lengthM.isFinite() || !widthM.isFinite()) return 0.0
        return lengthM * widthM
    }

    /**
     * 单位面积用竹密度（根 / 平方米）；面积非正时返回 0.0，禁除零。
     * 口径：根数除以筏身面积，密度高说明排面密、缝隙小，但耗竹也多。
     */
    fun poleDensityPerM2(poles: Int, areaM2: Double): Double {
        if (poles <= 0 || areaM2 <= 0.0) return 0.0
        return poles / areaM2
    }

    /**
     * 估算额定载重下的吃水深度（米）。
     * 口径：吃水 = 载重 /（水密度 × 排宽 × 排长），按矩形排面折算；
     * 为什么用载重而不是净浮力：吃水估算服务于靠岸与过浅滩判断，只看实际承载。
     * 面积或载重非正时返回 0.0。
     */
    fun draftEstimate(loadKg: Double, lengthM: Double, widthM: Double): Double {
        val area = hullAreaM2(lengthM, widthM)
        if (loadKg <= 0.0 || area <= 0.0) return 0.0
        val draft = loadKg / (BambooRaftFormModel.WATER_DENSITY * area)
        return if (draft.isFinite()) draft else 0.0
    }

    /** 按结果载重落档；非法结果（载重 0）归入轻载并由调用方结合错误码判断。 */
    fun loadClassOf(result: BambooRaftFormResult): LoadClass = LoadClass.of(result.ratedLoadKg)

    /** 边界口径说明，供工艺注记与测试对照；文案只描述区间，不做计算。 */
    fun boundsSummary(): String =
        "排长 ${BambooRaftFormModel.LENGTH_MIN}–${BambooRaftFormModel.LENGTH_MAX} 米；" +
            "排宽 ${BambooRaftFormModel.WIDTH_MIN}–${BambooRaftFormModel.WIDTH_MAX} 米；" +
            "竹径 ${BambooRaftFormModel.DIAMETER_MIN}–${BambooRaftFormModel.DIAMETER_MAX} 厘米"
}
