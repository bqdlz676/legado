package io.legado.app.core.a2.baseconv2

/**
 * 进制互转三态标记（包内自声明，不跨包引用）：
 * - [PLAIN] 正常：源串按源进制解析、按目标进制直出，无推定、钳制、非法情形。
 * - [ASSUMED] 推定：源串含前导零，默认口径已剥离；保留口径下按源位宽补零对齐。
 * - [CLAMPED] 钳制：进制越出 2..36，夹取到最近边界进制后继续换算。
 * - [INVALID] 非法：空串、仅符号位、非法数码、数码值不小于源进制。
 */
enum class ConvMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一次进制互转回执。
 *
 * @param source 原始源串（只读）
 * @param fromRadix 实际生效的源进制
 * @param toRadix 实际生效的目标进制
 * @param result 目标进制结果串；非法时为 null
 * @param invalidIndex 首个非法数码 / 字符在源串中的下标；无非法为 -1
 * @param mark 三态标记
 * @param issue 口径简述；正常态为 null
 */
data class ConvOut2(
    val source: String,
    val fromRadix: Int,
    val toRadix: Int,
    val result: String?,
    val invalidIndex: Int,
    val mark: ConvMark2,
    val issue: String?,
)
