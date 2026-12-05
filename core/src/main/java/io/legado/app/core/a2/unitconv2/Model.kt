package io.legado.app.core.a2.unitconv2

/**
 * 度量换算三态标记（包内自声明，不跨包引用）。
 *
 * - PLAIN：同量纲换算，系数与精度档位均无兜底。
 * - ASSUMED：精度参数非法（小数位为负），推定回默认档位后换算。
 * - CLAMPED：换算结果非有限或超出取值边界，钳到边界收口。
 * - INVALID：输入非有限、源 / 目标单位未收录、两类量纲互算。
 */
enum class ConvMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 量纲族：长度 / 质量 / 温度。 */
enum class Dim2 { LENGTH, MASS, TEMPERATURE }

/**
 * 单位登记项。
 * @property canonical 规范符号（温度族为 c / f / k）
 * @property dim 所属量纲族
 * @property factorToBase 折到基准单位的系数；温度族为仿射换算，系数不参与乘法通路
 */
data class UnitDef2(
    val canonical: String,
    val dim: Dim2,
    val factorToBase: Double,
)

/**
 * 换算回执。
 *
 * @property value 原始输入数值
 * @property from 源单位入参串
 * @property to 目标单位入参串
 * @property result 换算结果；非法态为 null
 * @property dim 命中量纲族；量纲互算 / 单位未收录时为 null
 * @property mark 三态标记
 * @property issue 失败 / 推定 / 夹取说明，仅留痕不参与计算
 */
data class ConvOut2(
    val value: Double,
    val from: String,
    val to: String,
    val result: Double?,
    val dim: Dim2?,
    val mark: ConvMark2,
    val issue: String?,
)
