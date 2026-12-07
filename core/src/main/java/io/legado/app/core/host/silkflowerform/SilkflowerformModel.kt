package io.legado.app.core.host.silkflowerform

/**
 * 绢花花头形制注记——数据模型与口径常量（纯 JVM，无平台依赖、不做 IO）。
 *
 * 工艺背景：绢花以绸片攒叠成头，本包只做形制测算：给定瓣径、瓣数、层数，
 * 反推需绸面积、单花耗绸量与花头直径；越界输入一律走错误码，不抛异常。
 * 口径与刺绣、织锦、缫丝诸包不交叉，仅记绢花自身工艺。
 */

/**
 * 形制测算结论码。
 * OK 为算出有效结果；其余各码对应一道校验关卡，供上层按码分流排产或退料。
 */
enum class FormCode {
    /** 测算成功，字段均为有效值。 */
    OK,

    /** 入参含 NaN 或无穷大：几何函数遇非有限值会静默带出 NaN，必须先拦下。 */
    ERR_NON_FINITE,

    /** 瓣径落在允许区间之外：过小裁不出整瓣，过大超出本注记口径。 */
    ERR_DIAMETER_RANGE,

    /** 瓣数落在允许区间之外：瓣数为零后续除法无意义，负值属录入错误。 */
    ERR_COUNT_RANGE,

    /** 层数落在允许区间之外：层数为零花头不成形，过厚攒心无法压实。 */
    ERR_LAYER_RANGE,

    /** 叠乘后面积超上限：防总瓣数乘单瓣面积爆出天文数字。 */
    ERR_OVERFLOW,
}

/**
 * 经典花头形制预设：车间打样时先选预设再微调，避免三张单口径不一。
 * @param defaultDiameterMm 预设瓣径
 * @param defaultCount 预设每层瓣数
 * @param defaultLayer 预设层数
 * @param sketch 形制简述，仅作注记展示
 */
enum class FormPreset(
    val defaultDiameterMm: Double,
    val defaultCount: Int,
    val defaultLayer: Int,
    val sketch: String,
) {
    /** 单头菊：瓣少层薄，瓣形舒展。 */
    SINGLE_CHRYSANTHEMUM(18.0, 10, 1, "单头平瓣"),

    /** 千层牡丹：瓣多层厚，花头饱满外探。 */
    PEONY_POMPON(22.0, 16, 4, "千层叠瓣"),

    /** 绒球：小瓣密排多层，近圆球。 */
    MUM_BALL(12.0, 18, 6, "密瓣绒球"),

    /** 独头玉兰：一瓣一层，瓣形修长。 */
    MAGNOLIA_SOLO(28.0, 1, 1, "单瓣独头")
}

/**
 * 形制测算输入。
 * @param petalDiameterMm 单瓣瓣径，单位 mm
 * @param petalCount 每一层的瓣数
 * @param layerCount 叠层数
 */
data class FormInput(
    val petalDiameterMm: Double,
    val petalCount: Int,
    val layerCount: Int,
)

/**
 * 形制测算输出。错误码下所有几何字段保留零值，字段类型非空，无 null 逃逸。
 * @param ok 是否算出有效结果
 * @param code 结论码，对应 [FormCode]
 * @param message 中文说明，便于车间排产直接读
 * @param totalPetals 总瓣数 = 每层瓣数 × 层数
 * @param petalAreaMm2 单瓣净面积，单位 mm²
 * @param silkAreaCm2 下料需绸面积，单位 cm²，已含排料损耗
 * @param silkWeightGram 单花耗绸量，单位 g，按绢布克重折算
 * @param headDiameterMm 攒成后的花头直径，单位 mm
 * @param edgeTrimMm 全花包边条估算长度，单位 mm
 */
data class FormResult(
    val ok: Boolean,
    val code: FormCode,
    val message: String,
    val totalPetals: Int,
    val petalAreaMm2: Double,
    val silkAreaCm2: Double,
    val silkWeightGram: Double,
    val headDiameterMm: Double,
    val edgeTrimMm: Double,
) {
    /** 便捷判据：是否为可入库的有效形制单。 */
    val isUsable: Boolean
        get() = ok && code == FormCode.OK

    /** 单瓣下料面积 cm²：总瓣数为零时分母已被 Host 拦住，这里再兜一层。 */
    val areaPerPetalCm2: Double
        get() = if (totalPetals > 0) silkAreaCm2 / totalPetals else 0.0

    /** 单瓣耗绸 g：与面积口径一致，供单件报价用。 */
    val weightPerPetalGram: Double
        get() = if (totalPetals > 0) silkWeightGram / totalPetals else 0.0

    /** 单瓣包边长度 mm：滚边领料按瓣拆，总瓣数为零时返 0。 */
    val trimPerPetalMm: Double
        get() = if (totalPetals > 0) edgeTrimMm / totalPetals else 0.0
}

/** 口径常量集中处：调工艺只改这里，不在运算行里散落魔数。 */
object FormSpec {

    // 瓣径允许区间（mm）：低于 1 mm 裁不出整瓣，高于 300 mm 已属巨型花艺。
    const val MIN_DIAMETER_MM = 1.0
    const val MAX_DIAMETER_MM = 300.0

    // 每层瓣数允许区间：1 瓣成独头，200 瓣已极繁复，再多工艺不可控。
    const val MIN_PETAL_COUNT = 1
    const val MAX_PETAL_COUNT = 200

    // 叠层数允许区间：单层为平瓣，12 层接近绒球极限，再厚攒心压不实。
    const val MIN_LAYER = 1
    const val MAX_LAYER = 12

    // 瓣形饱满系数：花瓣外接圆内实际净占比，取椭圆瓣常见值 0.7854（π/4）。
    const val PETAL_SHAPE_FACTOR = 0.7854

    // 排料损耗系数：裁片之间须留刀口与回丝，净面积上浮 15% 才是下料面积。
    const val OFFCUT_RATIO = 1.15

    // 绢布克重 g/cm²：常规熟绢约 80 g/m²，折算 0.008 g/cm²。
    const val SILK_GRAMMAGE_G_PER_CM2 = 0.008

    // 层叠延展系数：每多一层，花头径向外扩 0.30 个瓣径，外层探出内层。
    const val CROWN_SPREAD = 0.30

    // 单瓣包边周长系数：瓣形椭圆周长约为同径圆周长的 1.1 倍，供滚边条下料估算。
    const val EDGE_PERIMETER_FACTOR = 1.1

    // 面积爆掉保护线 cm²：单花下料超过此值判 OVERFLOW，避免叠乘出天文数字。
    const val MAX_AREA_CM2 = 1_000_000.0

    /** 瓣径是否在允许区间内；非有限值先交 Host 另一关处理。 */
    fun diameterInRange(d: Double): Boolean =
        d.isFinite() && d >= MIN_DIAMETER_MM && d <= MAX_DIAMETER_MM

    /** 瓣数是否在允许区间内。 */
    fun countInRange(count: Int): Boolean =
        count >= MIN_PETAL_COUNT && count <= MAX_PETAL_COUNT

    /** 层数是否在允许区间内。 */
    fun layerInRange(layer: Int): Boolean =
        layer >= MIN_LAYER && layer <= MAX_LAYER
}
