package io.legado.app.core.host.spindleform

/**
 * 锭杆形制注记模型（spindleform）。
 *
 * 口径说明：本包只做纺纱工艺注记，不接织机、不接缫丝；输入为锭长、锭径、转速，
 * 输出单锭产量、几何捻度、需动力。所有越界输入不抛异常，改用 errorCode 标记，
 * 调用方按错误码分流，避免注解计算把整条批处理链路打断。
 */

/** 工艺常量与边界。单独抽成对象，便于后续换基准线密度时只改一处。 */
object SpindleFormConst {

    /** 锭长下限（米）：短于 5 厘米的锭杆在工艺上不成立，按越界处理。 */
    const val LENGTH_MIN_M = 0.05

    /** 锭长上限（米）：超过 2 米视为录入错误，防极巨值撑爆估算。 */
    const val LENGTH_MAX_M = 2.0

    /** 锭径下限（毫米）：细于 1 毫米达不到绕纱刚度，按越界处理。 */
    const val DIAMETER_MIN_MM = 1.0

    /** 锭径上限（毫米）：粗于 60 毫米已属重型机构，超出本注记口径。 */
    const val DIAMETER_MAX_MM = 60.0

    /** 转速下限（转/分）：低于 100 转/分形不成有效捻合。 */
    const val SPEED_MIN_RPM = 100.0

    /** 转速上限（转/分）：12000 转/分为本注记接受的机械转速天花板。 */
    const val SPEED_MAX_RPM = 12000.0

    /**
     * 基准纱线线密度（tex，克/千米）。
     * 为什么取 20：缺实测线密度时用中支纱基准把产量折成公斤量级；
     * 适用条件：仅做锭间相对比较，不替代出厂标定。
     */
    const val BASE_TEX = 20.0

    /** 动力估算的摩擦风阻系数（经验值），随转速、直径平方、锭长增长。 */
    const val K_DRAG = 0.00012

    /** 轴承空载阻力系数，与转速成正比的基础消耗。 */
    const val K_BEARING = 0.0004

    /** 低产档产量阈值（公斤/时）：低于此值归入低产档。 */
    const val LOW_OUTPUT_KG = 0.05

    /** 高产档产量阈值（公斤/时）：达到此值归入高产档，介于两者之间为中产。 */
    const val HIGH_OUTPUT_KG = 0.2
}

/**
 * 锭杆形制计算结果。
 *
 * @param spindleLengthM 录入锭长（米），原样回传便于溯源。
 * @param spindleDiameterMm 录入锭径（毫米），原样回传便于溯源。
 * @param rotationRpm 录入转速（转/分），原样回传便于溯源。
 * @param outputPerHourKg 单锭小时产量估算（公斤）；非法入参记 0.0。
 * @param twistPerMeter 几何捻度（捻/米）；非法入参记 0.0。
 * @param powerNeededWatt 需动力估算（瓦）；非法入参记 0.0。
 * @param errorCode 校验与计算状态码，OK 表示三项指标均有效。
 */
data class SpindleFormModel(
    val spindleLengthM: Double,
    val spindleDiameterMm: Double,
    val rotationRpm: Double,
    val outputPerHourKg: Double,
    val twistPerMeter: Double,
    val powerNeededWatt: Double,
    val errorCode: String
) {

    /** 是否为有效锭杆：错误码 OK 才参与排序与汇总。 */
    val isValid: Boolean
        get() = errorCode == CODE_OK

    companion object {

        /** 校验通过，三项指标可用。 */
        const val CODE_OK = "OK"

        /** 任一输入为 NaN 或无穷大：数值本身不可比较，先于边界拦截。 */
        const val CODE_NAN = "E_NAN"

        /** 锭长越界（低于下限或高于上限）。 */
        const val CODE_LEN = "E_LEN"

        /** 锭径越界：含零、负值与超出上下限；零径单独归入此类以杜绝除零。 */
        const val CODE_DIAM = "E_DIAM"

        /** 转速越界：含负值与超出上下限。 */
        const val CODE_SPEED = "E_SPEED"

        /** 构造一个全零兜底模型：非法入口统一返回它，保证调用方拿到确定对象。 */
        fun fallback(lengthM: Double, diameterMm: Double, rpm: Double, code: String): SpindleFormModel =
            SpindleFormModel(
                spindleLengthM = lengthM,
                spindleDiameterMm = diameterMm,
                rotationRpm = rpm,
                outputPerHourKg = 0.0,
                twistPerMeter = 0.0,
                powerNeededWatt = 0.0,
                errorCode = code
            )
    }
}
