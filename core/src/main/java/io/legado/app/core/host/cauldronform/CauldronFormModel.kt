package io.legado.app.core.host.cauldronform

/**
 * 釜身形制注记模型：承载一次釜腔几何推算的原始参数与推算结果。
 *
 * 为什么用不可变 data class：形制注记一旦落档便不应被中途改写，
 * 避免同一份料单在复算时口径漂移；所有派生量在构造时一次算定。
 * 适用条件：口径、腹径、腹深同取毫米为单位，只作范铸工艺估算，
 * 不承担冶金强度校核与壁厚反推。
 */
data class CauldronFormModel(
    val mouthDiameter: Double,   // 口径：釜口内沿直径
    val bellyDiameter: Double,   // 腹径：釜腹最宽处直径
    val bellyDepth: Double,      // 腹深：口沿内沿至釜底内深
    val cavityVolume: Double,    // 推算所得釜腔容积（立方毫米）
    val bottomArea: Double,      // 推算所得受热底面积（平方毫米）
    val ironWaterVolume: Double, // 推算所需铁水体积（立方毫米）
    val sideWallArea: Double,    // 推算所得侧壁展开面积（平方毫米）
    val errorCode: Int,          // 0 有效；其余错误码见 Host 常量
    val message: String          // 人读注记：有效为工艺说明，越界为原因
) {
    /** 是否为有效形制：错误码清零才算落档成功。 */
    val isValid: Boolean
        get() = errorCode == 0

    /** 口径与腹径之比：用于辨识敛口 / 侈口形制，非法入参返回 0。 */
    val mouthToBellyRatio: Double
        get() = if (isValid && bellyDiameter > 0.0) mouthDiameter / bellyDiameter else 0.0

    /** 腹深与腹径之比：深腹釜与浅腹釜的粗分依据，非法入参返回 0。 */
    val depthToBellyRatio: Double
        get() = if (isValid && bellyDiameter > 0.0) bellyDepth / bellyDiameter else 0.0

    /** 釜腔容积折算升：1 升 = 1e6 立方毫米，便于料单按容量对照。 */
    val cavityLiter: Double
        get() = if (isValid) cavityVolume / 1_000_000.0 else 0.0

    /** 铁水体积折算铁料重量：铁密度取 7.85e-6 千克每立方毫米，非法落零。 */
    val ironWeightKg: Double
        get() = if (isValid) ironWaterVolume * CauldronFormHost.IRON_DENSITY_KG_PER_MM3 else 0.0

    /** 侧壁与底面面积之和：坯件外表用料面积的粗估口径。 */
    val totalSurfaceArea: Double
        get() = if (isValid) bottomArea + sideWallArea else 0.0

    /** 是否深腹：腹深腹径比达到深腹阈值，供器型分组直接取用。 */
    val isDeepBelly: Boolean
        get() = isValid && depthToBellyRatio >= CauldronFormHost.DEEP_BELLY_RATIO

    /** 是否敛口：口径明显小于腹径，供口沿分组直接取用。 */
    val isNarrowMouth: Boolean
        get() = isValid && mouthToBellyRatio < CauldronFormHost.NARROW_MOUTH_RATIO
}
