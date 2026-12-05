package io.legado.app.core.a2.hexvu2

/**
 * 十六进制转储三态标记（包内自声明，不跨包引用）：
 * - [PLAIN] 正常：字节数组转储 / 数码串解码直出，无推定、钳制、非法情形。
 * - [ASSUMED] 推定：数码个数为奇数，高位补 0 凑整字节，解码结果可被上层复核。
 * - [CLAMPED] 钳制：分组宽度小于 1，夹取到默认 1 字节一组。
 * - [INVALID] 非法：空串、剔除分隔符后数码为空、含非法十六进制字符或未放行分隔符。
 */
enum class HexMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一次字节数组转储回执。
 *
 * @param bytes 归一化到 0..255 的字节序列（只读）
 * @param grouped 分组形态串，组间空格分隔，组内连续数码，如 `00 1F A3`
 * @param compact 连续形态串，无任何分隔，如 `001FA3`
 * @param groupWidth 实际生效的分组宽度（每组字节数）
 * @param mark 三态标记
 * @param issue 口径简述；正常态为 null
 */
data class HexDump2(
    val bytes: List<Int>,
    val grouped: String,
    val compact: String,
    val groupWidth: Int,
    val mark: HexMark2,
    val issue: String?,
)

/**
 * 一次数码串解码回执。
 *
 * @param bytes 解码出的字节序列（0..255，只读）；非法时为空表
 * @param digitCount 实际参与解码的数码个数（不含分隔符）
 * @param invalidIndex 首个非法字符在原串中的下标；无非法为 -1
 * @param mark 三态标记
 * @param issue 口径简述；正常态为 null
 */
data class HexParse2(
    val bytes: List<Int>,
    val digitCount: Int,
    val invalidIndex: Int,
    val mark: HexMark2,
    val issue: String?,
)
