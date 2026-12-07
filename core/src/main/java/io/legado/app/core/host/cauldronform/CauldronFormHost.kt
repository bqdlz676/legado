package io.legado.app.core.host.cauldronform

import kotlin.math.PI
import kotlin.math.hypot

/**
 * 釜身形制推算宿主：负责参数校验、几何推算与错误码落档。
 *
 * 为什么错误走返回码而不是抛异常：工艺注记可能来自残破料单或手录数据，
 * 越界、缺值都是常态；抛出异常会迫使上层逐段兜底，不如统一返回确定对象，
 * 由调用方按 errorCode 分流。
 * 适用条件：三个尺寸均为有限实数；校验顺序为「有限性 → 正号 → 上下限」。
 */
object CauldronFormHost {

    /** 有效形制的错误码：参数可推算、可落档。 */
    const val CODE_OK = 0

    /** 错误码：参数出现 NaN 或无穷大，几何公式不可用。 */
    const val CODE_NON_FINITE = 1

    /** 错误码：尺寸非正（零或负），釜腔不成形。 */
    const val CODE_NON_POSITIVE = 2

    /** 错误码：尺寸超出工艺上下限，超出范铸经验区间。 */
    const val CODE_OUT_OF_RANGE = 3

    /** 尺寸下限（毫米）：低于此值视为微形残件，不按整釜估算。 */
    const val MIN_DIM = 1.0

    /** 尺寸上限（毫米）：高于此值超出本注记覆盖的器型范围。 */
    const val MAX_DIM = 100000.0

    /** 铁水浇注余量系数：腔容积之外预留浇冒口与收缩量，取 1.08 为范铸常值。 */
    private const val POUR_ALLOWANCE = 1.08

    /** 铸铁密度（千克每立方毫米）：7.85 克每立方厘米换算而来，用于铁料重量折算。 */
    const val IRON_DENSITY_KG_PER_MM3 = 7.85e-6

    /** 敛口判定系数：口径小于腹径乘此系数视为敛口。 */
    const val NARROW_MOUTH_RATIO = 0.95

    /** 侈口判定系数：口径大于腹径乘此系数视为侈口。 */
    private const val WIDE_MOUTH_RATIO = 1.05

    /** 深腹判定系数：腹深腹径比达到此值视为深腹。 */
    const val DEEP_BELLY_RATIO = 0.6

    /**
     * 由口径、腹径、腹深推算釜腔容积、受热底面积与需铁水体积。
     * 任何越界入参都返回错误码模型，不抛异常、不产生除零。
     */
    fun form(mouth: Double, belly: Double, depth: Double): CauldronFormModel {
        val check = validate(mouth, belly, depth)
        if (check != CODE_OK) {
            // 非法入参下派生量一律落 0，避免把 NaN 带进后续排序或统计。
            return CauldronFormModel(
                mouthDiameter = mouth,
                bellyDiameter = belly,
                bellyDepth = depth,
                cavityVolume = 0.0,
                bottomArea = 0.0,
                ironWaterVolume = 0.0,
                sideWallArea = 0.0,
                errorCode = check,
                message = messageOf(check)
            )
        }
        // 釜腔按圆台近似：上口直径 mouth、下口直径 belly、高 depth，
        // 圆台容积 V = π·h/12·(D口² + D口·D腹 + D腹²)，
        // 选圆台而非圆柱：釜腹通常宽于口沿，圆柱会高估深腹段容积。
        val cavity = cavityVolume(mouth, belly, depth)
        // 受热底面积按釜腹最宽处对应的底圆估算：A = π·(D腹/2)²，
        // 选腹径而非口径：火焰接触面在釜底，随腹径铺开。
        val area = bottomArea(belly)
        // 侧壁展开按圆台侧面积：π·(R口+R腹)·母线长，
        // 母线长取腹深与半径差的斜边长，用于外表面用料粗估。
        val side = sideWallArea(mouth, belly, depth)
        // 需铁水体积 = 腔容积 × 浇注余量；余量覆盖浇冒口与铁水收缩，
        // 若以后接壁厚核算，可在此叠加壁材体积，本注记只算腔用铁。
        val iron = cavity * POUR_ALLOWANCE
        return CauldronFormModel(
            mouthDiameter = mouth,
            bellyDiameter = belly,
            bellyDepth = depth,
            cavityVolume = cavity,
            bottomArea = area,
            ironWaterVolume = iron,
            sideWallArea = side,
            errorCode = CODE_OK,
            message = "形制落档：口径 ${fmt(mouth)}，腹径 ${fmt(belly)}，腹深 ${fmt(depth)}"
        )
    }

    /** 批量推算：逐条调用 [form]，非法条目原样保留错误码模型，不中断整批。 */
    fun formBatch(raw: List<Triple<Double, Double, Double>>): List<CauldronFormModel> =
        raw.map { (mouth, belly, depth) -> form(mouth, belly, depth) }

    /** 校验三参数：先有限性，再正号，最后上下限；返回首个不通过的错误码。 */
    private fun validate(mouth: Double, belly: Double, depth: Double): Int {
        if (!isFinite(mouth) || !isFinite(belly) || !isFinite(depth)) return CODE_NON_FINITE
        if (mouth <= 0.0 || belly <= 0.0 || depth <= 0.0) return CODE_NON_POSITIVE
        if (mouth > MAX_DIM || belly > MAX_DIM || depth > MAX_DIM) return CODE_OUT_OF_RANGE
        // 下限判断放在正号之后：负值已归非正，不再重复记微形。
        if (mouth < MIN_DIM || belly < MIN_DIM || depth < MIN_DIM) return CODE_OUT_OF_RANGE
        return CODE_OK
    }

    /** 有限性判断：NaN 与无穷大都排除，几何公式只接有限实数。 */
    private fun isFinite(v: Double): Boolean = !v.isNaN() && !v.isInfinite()

    /** 圆台腔容积计算，调用前已保证三径为正有限值。 */
    private fun cavityVolume(mouth: Double, belly: Double, depth: Double): Double {
        val m2 = mouth * mouth
        val b2 = belly * belly
        val cross = mouth * belly
        return PI * depth / 12.0 * (m2 + cross + b2)
    }

    /** 受热底面积计算，腹径为正，无除零风险。 */
    private fun bottomArea(belly: Double): Double {
        val radius = belly / 2.0
        return PI * radius * radius
    }

    /** 圆台侧面积：母线长 = sqrt(腹深² + (R腹−R口)²)，半径差为负取绝对值。 */
    private fun sideWallArea(mouth: Double, belly: Double, depth: Double): Double {
        val rMouth = mouth / 2.0
        val rBelly = belly / 2.0
        val slant = hypot(depth, kotlin.math.abs(rBelly - rMouth))
        return PI * (rMouth + rBelly) * slant
    }

    /** 口沿形制标签：敛口 / 侈口 / 直口；非有效形制返回空串。 */
    fun mouthTag(model: CauldronFormModel): String {
        if (!model.isValid) return ""
        val ratio = model.mouthToBellyRatio
        return when {
            ratio < NARROW_MOUTH_RATIO -> "敛口"
            ratio > WIDE_MOUTH_RATIO -> "侈口"
            else -> "直口"
        }
    }

    /** 腹身深浅标签：深腹 / 浅腹；分界为腹深腹径比 0.6。 */
    fun bellyTag(model: CauldronFormModel): String {
        if (!model.isValid) return ""
        return if (model.depthToBellyRatio >= DEEP_BELLY_RATIO) "深腹" else "浅腹"
    }

    /** 形制一句话注记：口沿标签加腹身标签，供料单直读。 */
    fun describe(model: CauldronFormModel): String =
        "${mouthTag(model)}${bellyTag(model)}｜${model.message}"

    /** 由腔容积折算铁料重量：供存量料单补算重量时复用同一密度口径。 */
    fun ironWeightFor(cavityVolume: Double): Double =
        if (cavityVolume > 0.0) cavityVolume * POUR_ALLOWANCE * IRON_DENSITY_KG_PER_MM3 else 0.0

    /** 批量过滤有效形制：统计与排序前置只保留可落档条目。 */
    fun filterValid(items: List<CauldronFormModel>): List<CauldronFormModel> =
        items.filter { it.isValid }

    /** 批量腔容积合计：供料单汇总直接调用，避免重复累加派生量。 */
    fun totalCavity(items: List<CauldronFormModel>): Double =
        items.filter { it.isValid }.sumOf { it.cavityVolume }

    /** 批量需铁水合计：备铁料单口径，只计有效形制。 */
    fun totalIronWater(items: List<CauldronFormModel>): Double =
        items.filter { it.isValid }.sumOf { it.ironWaterVolume }

    /** 腔容积折算升的静态口径：与模型 cavityLiter 同系数，供外部补算。 */
    fun literOf(cavityVolume: Double): Double =
        if (cavityVolume > 0.0) cavityVolume / 1_000_000.0 else 0.0

    /** 错误码到人读注记的映射，保证每条越界都有可追溯原因。 */
    private fun messageOf(code: Int): String = when (code) {
        CODE_NON_FINITE -> "参数含 NaN 或无穷大，不能参与几何推算"
        CODE_NON_POSITIVE -> "尺寸必须为正：口径、腹径、腹深均不可为零或负"
        CODE_OUT_OF_RANGE -> "尺寸超出 ${fmt(MIN_DIM)}–${fmt(MAX_DIM)} 毫米的工艺区间"
        else -> "未知形制错误"
    }

    /** 数值注记格式化：保留两位小数，避免落档文本过长。 */
    private fun fmt(v: Double): String {
        if (v.isNaN()) return "NaN"
        if (v.isInfinite()) return "Inf"
        return kotlin.math.max(v, 0.0).let { "%.2f".format(it) }
    }
}
