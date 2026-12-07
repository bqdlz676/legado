package io.legado.app.core.a11yspeak.announce

/**
 * 数字转汉字读法纯计算件：数量读法（二十四）与逐位读法（二〇二四）两套口径。
 *
 * 为什么手写映射表：不依赖任何本地化库与平台 API；表内每一条读法都可在单测里逐字回源。
 * 纯字符串与整数运算，不读钟、不联网、不抛异常（非法输入走兜底分支）。
 */
object DigitReader {

    /** 0-9 汉字数字映射表（手写，禁查表外字符）。 */
    /** 逐位编号读法里 0 的年序写法；与数量词「零」区分。 */
    private const val ZERO_ORDINAL: String = "〇"

    private val DIGIT: Array<String> = arrayOf(
        "零", "一", "二", "三", "四", "五", "六", "七", "八", "九",
    )

    /** 四位内小单位：千 / 百 / 十；个位不挂单位。 */
    private val SMALL_UNIT: Array<Char?> = arrayOf('千', '百', '十', null)

    /** 四位分组大单位：万（10^4）、亿（10^8）；个位组不挂大单位。 */
    private const val UNIT_WAN: Char = '万'
    private const val UNIT_YI: Char = '亿'

    /** 逐位读法输出：年份 / 编号按位念，不进位（2024 → 二〇二四）。 */
    data class DigitRead(
        /** 成文读法。 */
        val spoken: String,
        /** 被转写的数字字符个数。 */
        val converted: Int,
    )

    /**
     * 数量读法：把整数按汉语数量词读出（24 → 二十四；105 → 一百零五）。
     *
     * 例外与口径（适用条件逐条注释）：
     * - 负数：前缀读「负」；`Long.MIN_VALUE` 取负会溢出，调用层须先钳制到安全区间，本件不兜底。
     * - 零：组内中间的零读一个「零」，连续零只念一次；末尾零不单独念（150 → 一百五十）。
     * - 十位例外：十位是最高位且数字为一时，口语省「一」（12 → 十二，110 → 一百一十不省）。
     * - 跨组补零：亿 / 万 之后低位组不足千位时补一个「零」（10001 → 一万零一）。
     */
    fun readCount(number: Long): String {
        if (number < 0) return "负" + readCount(-number)
        if (number == 0L) return DIGIT[0]

        val yi = number / 100_000_000
        val wan = (number % 100_000_000) / 10_000
        val ge = number % 10_000
        val sb = StringBuilder()

        if (yi > 0) {
            sb.append(readGroup(yi.toInt())).append(UNIT_YI)
        }
        if (wan > 0) {
            // 亿已读、万组不足千位：高位与万组之间补零，避免连读丢位。
            if (yi > 0 && wan < 1000) sb.append(DIGIT[0])
            sb.append(readGroup(wan.toInt())).append(UNIT_WAN)
        } else if (yi > 0 && ge > 0) {
            sb.append(DIGIT[0])
        }
        if (ge > 0) {
            // 万 / 亿已读、个位组不足千位：同样补零收口。
            if ((yi > 0 || wan > 0) && ge < 1000) sb.append(DIGIT[0])
            sb.append(readGroup(ge.toInt()))
        }
        return sb.toString()
    }

    /**
     * 逐位读法：年份、章节编号、书号等按位念；非数字字符原样保留，不参与转写。
     * 适用条件：编号不做进位理解（「2024 年」念二〇二四，不念二千零二十四）。
     */
    fun readDigits(raw: String): DigitRead {
        val sb = StringBuilder(raw.length)
        var converted = 0
        raw.forEach { ch ->
            val d = ch.digitToIntOrNull()
            if (d != null) {
                // 逐位编号读法：0 按年序「〇」念，不按数量词「零」（2024 → 二〇二四）。
                sb.append(if (d == 0) ZERO_ORDINAL else DIGIT[d])
                converted += 1
            } else {
                sb.append(ch)
            }
        }
        return DigitRead(spoken = sb.toString(), converted = converted)
    }

    /**
     * 四位组（0..9999）内部读法；零只在高位已起读、中间断位时补一个。
     * 十位为最高位且为一的例外在本函数内判定。
     */
    private fun readGroup(g: Int): String {
        val digits = intArrayOf(g / 1000, (g / 100) % 10, (g / 10) % 10, g % 10)
        val sb = StringBuilder()
        var pendingZero = false
        var started = false
        for (i in 0..3) {
            val d = digits[i]
            if (d == 0) {
                // 已起读后遇零挂起，等待下一位非零再补，避免连续零叠念。
                if (started) pendingZero = true
            } else {
                if (pendingZero) {
                    sb.append(DIGIT[0])
                    pendingZero = false
                }
                // 例外：十位是最高位且为一，口语读「十」不读「一十」。
                val skipOnePrefix = i == 2 && d == 1 && !started
                if (!skipOnePrefix) sb.append(DIGIT[d])
                sb.append(SMALL_UNIT[i] ?: "")
                started = true
            }
        }
        return sb.toString()
    }
}
