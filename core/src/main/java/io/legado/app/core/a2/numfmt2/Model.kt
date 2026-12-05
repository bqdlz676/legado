package io.legado.app.core.a2.numfmt2

/**
 * 数字格式三态标记（包内自声明，不跨包引用）：
 * - PLAIN：入参与参数合法，格式化结果直出。
 * - ASSUMED：分组宽度参数非法（<1），推定回默认宽 3 后格式化。
 * - CLAMPED：预留档（当前口径未触发），保留枚举行供后续补钳制规则。
 * - INVALID：非有限数（NaN / 无穷）、小数位为负等不可格式化输入。
 */
enum class FmtMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 小数舍入档；与 java.math.RoundingMode 一一对应，不在回执层暴露平台枚举。 */
enum class RoundMode2 {
    /** 四舍五入：远离零方向进一。 */
    HALF_UP,

    /** 银行家舍入：中位向最近偶数靠。 */
    HALF_EVEN,

    /** 向零截断。 */
    DOWN,

    /** 远离零进一。 */
    UP,
}

/**
 * 格式化回执。
 * @property raw 输入数字的原始十进制串
 * @property text 格式化结果；非法态为 null
 * @property mark 三态标记
 * @property issue 失败 / 推定说明，仅留痕不参与计算
 */
data class FmtOut2(
    val raw: String,
    val text: String?,
    val mark: FmtMark2,
    val issue: String?,
)
