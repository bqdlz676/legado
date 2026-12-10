package io.legado.app.core.host.cuppastep

/**
 * 铸座分阶判定的模型。
 *
 * 为什么按座盘径分阶：铸座工序的备料、范腔与浇口随底盘尺寸升级；
 * 直径档位决定一件烛台落到哪一道工序注记，判定结果要可回源到边界值。
 *
 * 适用条件：台式铜锡烛台铸座；直径单位毫米；只做工序档位注记，不排生产排程。
 */

/** 错误码口径：0 为落阶成功；其余为非法，Host 回写码值不抛异常。 */
object StepCode {
    /** 落阶成功。 */
    const val OK = 0

    /** 座盘径非正、贴零或非有限以外的非法值。 */
    const val ERR_DIAM = 1

    /** 直径超出工艺上限，属极巨件。 */
    const val ERR_OVERSIZE = 4

    /** 直径含 NaN 或无穷大。 */
    const val ERR_NAN = 5
}

/** 一道工序档位的静态描述。 */
data class Stage(
    /** 阶号，1 起。 */
    val code: Int,
    /** 工序名：制范 / 熔锡 / 浇座 / 接杆 / 装插。 */
    val name: String,
    /** 档位区间文字，供台账展示与回源核对。 */
    val band: String
)

/**
 * 一条边界的静态说明。
 * 为什么单独成类：边界归属规则是本单最容易被改错的口径，
 * 把边界值、两侧阶号与归属理由固定下来，台账可逐条回源。
 */
data class StepBoundary(
    /** 边界直径（毫米）。 */
    val value: Double,
    /** 边界归入的高阶阶号。 */
    val upperStage: Int,
    /** 边界另一侧的低阶阶号。 */
    val lowerStage: Int,
    /** 归属理由文字。 */
    val note: String
)

/**
 * 一次落阶判定的确定结果。
 * 非法入参也返回本对象；阶号给 0、工序名给空串，字段留痕原始直径。
 */
data class StepRecord(
    /** 原始座盘径（毫米）。 */
    val diameter: Double,
    /** 落阶阶号；非法时为 0。 */
    val stageCode: Int,
    /** 落阶工序名；非法时为空串。 */
    val stageName: String,
    /** 落阶区间文字；非法时为空串。 */
    val bandLabel: String,
    /** 本阶下界（毫米，含）；非法时为 0.0。 */
    val lowerBound: Double,
    /** 本阶上界（毫米，不含）；非法时为 0.0。 */
    val upperBound: Double,
    /** 错误码，取值见 StepCode。 */
    val code: Int,
    /** 判定理由说明。 */
    val message: String
) {
    /** 有效判定：只有落阶成功才进入分布汇总。 */
    val valid: Boolean
        get() = code == StepCode.OK
}
