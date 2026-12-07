package io.legado.app.core.fontsubset.charset

/**
 * 字符子集 · 输入面模型（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么按码位（Int）而不是 Char：BMP 之外的 astral 字（emoji、扩展区生僻字等）在 UTF-16 里
 * 占两个代理单元；若按 Char 下标取，会把一个完整字拆成两个半符，子集去重与区间切分都会错位。
 * 因此本层一切集合、区间、统计都以 Unicode 码位为最小单元。
 */

/** Unicode 合法码位下界（含本值）；低于此值的码位不进子集。 */
const val MIN_CODEPOINT: Int = 0

/** Unicode 合法码位上界（含本值，U+10FFFF）；越界码位在切分前剔除。 */
const val MAX_CODEPOINT: Int = 0x10FFFF

/**
 * 单个解析单元：一个完整码位，或一个被标记的畸形代理半符。
 *
 * @property codepoint 完整码位；畸形半符取 [CharToken.BROKEN] 占位，不参与区间判定。
 * @property astral 是否为 astral 平面码位（≥ U+10000），即由一对代理合成。
 * @property isolatedHalf 是否为孤立代理半符（畸形 UTF-16）；为真时不进码位表，只留痕。
 */
data class CharToken(
    val codepoint: Int,
    val astral: Boolean,
    val isolatedHalf: Boolean,
) {
    companion object {
        /** 畸形半符占位码位：负值，恒不与任何合法区间命中，仅用于留痕。 */
        const val BROKEN: Int = -1
    }
}

/**
 * 字符子集输入面回执：去重升序码位表 + 代理对 / 畸形半符统计（不可变）。
 *
 * @property codepoints 去重升序码位表；空表表示正文无有效码位。
 * @property distinct 去重后码位个数，恒等于 [codepoints] 长度。
 * @property surrogatePairs astral 码位（代理对合成）个数。
 * @property malformedHalves 孤立代理半符个数；> 0 时 [malformed] 为真。
 * @property malformed 是否存在畸形半符；为真时上层应先做编码修复再构建子集。
 */
data class CharsetSet(
    val codepoints: List<Int>,
    val distinct: Int,
    val surrogatePairs: Int,
    val malformedHalves: Int,
    val malformed: Boolean,
) {
    companion object {
        /** 空集回执：正文无有效码位时的兜底；不伪造默认字符占位。 */
        val EMPTY: CharsetSet = CharsetSet(emptyList(), 0, 0, 0, false)
    }
}
