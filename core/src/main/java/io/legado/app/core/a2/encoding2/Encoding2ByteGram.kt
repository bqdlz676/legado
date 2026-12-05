package io.legado.app.core.a2.encoding2

/**
 * 编码判定三态（枚举收敛，不散字符串）。
 *
 * - [ASSUMED]：字节模式完整合法，推定编码成立。
 * - [CLAMPED]：样本尾部残留半截多字节字符，候选编码仍给出，但需提示截断风险。
 * - [INVALID]：字节既不构成合法 UTF-8 序列，也不像合法 GBK 双字节序列。
 */
enum class Encoding2State { ASSUMED, CLAMPED, INVALID }

/**
 * 字节扫描回执（不可变）。
 *
 * @param valid 无非法字节且无半截字符；合法完整才记 true
 * @param halfCharCount 尾部半截多字节字符个数（按字符计，不按缺字节数计）
 * @param invalidByteCount 无法落在合法序列上的字节个数
 */
data class ByteScan(
    val valid: Boolean,
    val halfCharCount: Int,
    val invalidByteCount: Int,
)

/**
 * UTF-8 / GBK 字节规则扫描辅助件（纯函数，只吃 ByteArray，不碰流）。
 *
 * 为什么规则手写而不引字符集库：本层约束纯 JVM 内核、零平台依赖；规则表显式
 * 列出 lead / trail 区间，边界可回归、可对账，也能单独标出半截字符。
 */
object Encoding2ByteGram {

    /** ASCII 单字节 0x00..0x7F。 */
    fun isAscii(b: Byte): Boolean = (b.toInt() and 0xFF) in 0..0x7F

    /** UTF-8 后续字节 0x80..0xBF。 */
    fun isTrail(b: Byte): Boolean = (b.toInt() and 0xFF) in 0x80..0xBF

    /**
     * UTF-8 严格扫描：覆盖 1/2/3/4 字节序列，拒绝 overlong（C0/C1）与
     * 超范围（F5..FF）引导字节，孤立后续字节记非法。
     */
    fun scanUtf8(bytes: ByteArray): ByteScan {
        var i = 0
        var half = 0
        var invalid = 0
        val n = bytes.size
        while (i < n) {
            val v = bytes[i].toInt() and 0xFF
            when {
                v <= 0x7F -> i++

                v in 0xC2..0xDF -> {
                    if (i + 1 >= n) { half++; i = n }
                    else if (isTrail(bytes[i + 1])) i += 2
                    else { invalid++; i++ }
                }

                v == 0xE0 -> {
                    if (i + 2 >= n) { half++; i = n }
                    else if ((bytes[i + 1].toInt() and 0xFF) in 0xA0..0xBF && isTrail(bytes[i + 2])) i += 3
                    else { invalid++; i++ }
                }

                v in 0xE1..0xEC || v == 0xEE || v == 0xEF -> {
                    if (i + 2 >= n) { half++; i = n }
                    else if (isTrail(bytes[i + 1]) && isTrail(bytes[i + 2])) i += 3
                    else { invalid++; i++ }
                }

                v == 0xED -> {
                    if (i + 2 >= n) { half++; i = n }
                    else if ((bytes[i + 1].toInt() and 0xFF) in 0x80..0x9F && isTrail(bytes[i + 2])) i += 3
                    else { invalid++; i++ }
                }

                v == 0xF0 -> {
                    if (i + 3 >= n) { half++; i = n }
                    else if ((bytes[i + 1].toInt() and 0xFF) in 0x90..0xBF &&
                        isTrail(bytes[i + 2]) && isTrail(bytes[i + 3])
                    ) i += 4
                    else { invalid++; i++ }
                }

                v in 0xF1..0xF3 -> {
                    if (i + 3 >= n) { half++; i = n }
                    else if (isTrail(bytes[i + 1]) && isTrail(bytes[i + 2]) && isTrail(bytes[i + 3])) i += 4
                    else { invalid++; i++ }
                }

                v == 0xF4 -> {
                    if (i + 3 >= n) { half++; i = n }
                    else if (isTrail(bytes[i + 1]) && isTrail(bytes[i + 2]) && isTrail(bytes[i + 3])) i += 4
                    else { invalid++; i++ }
                }

                else -> { invalid++; i++ }
            }
        }
        return ByteScan(valid = invalid == 0 && half == 0, halfCharCount = half, invalidByteCount = invalid)
    }

    /**
     * GBK 扫描：ASCII 单字节；双字节 lead 0x81..0xFE，trail 0x40..0x7E 或
     * 0x80..0xFE。lead 落尾无 trail 记半截；trail 越界记非法。
     */
    fun scanGbk(bytes: ByteArray): ByteScan {
        var i = 0
        var half = 0
        var invalid = 0
        val n = bytes.size
        while (i < n) {
            val v = bytes[i].toInt() and 0xFF
            when {
                v <= 0x7F -> i++
                v in 0x81..0xFE -> {
                    if (i + 1 >= n) { half++; i = n }
                    else {
                        val t = bytes[i + 1].toInt() and 0xFF
                        if (t in 0x40..0x7E || t in 0x80..0xFE) i += 2
                        else { invalid++; i++ }
                    }
                }
                else -> { invalid++; i++ }
            }
        }
        return ByteScan(valid = invalid == 0 && half == 0, halfCharCount = half, invalidByteCount = invalid)
    }
}
