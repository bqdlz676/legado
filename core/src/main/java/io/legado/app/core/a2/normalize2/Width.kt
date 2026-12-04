package io.legado.app.core.a2.normalize2

/**
 * 全角半角互转（仅 ASCII 可打印区段）。
 *
 * 为什么只映射 ASCII 区段：全半角对照表在 CJK 标点、假名上各有各的口径，本层不替
 * 上层定文案规范；区段外字符一律原样透传，避免把不该转的字符卷进转换结果。
 */

/** 转换方向；code 供字符串入口做容错解析。 */
enum class WidthDirection(val code: String) {
    /** 半角 → 全角。 */
    HALF_TO_FULL("halfToFull"),

    /** 全角 → 半角。 */
    FULL_TO_HALF("fullToHalf");

    companion object {
        /** 按 code 解析方向；未知串返回 null，交调用方判 invalid。 */
        fun fromCode(code: String): WidthDirection? = entries.firstOrNull { it.code == code }
    }
}

/**
 * 一次宽度转换回执。
 *
 * @param text 转换结果；方向非法时原样返回原串
 * @param invalid 方向参数无法识别，本轮未做任何字符映射
 */
data class WidthOutcome(
    val text: String,
    val invalid: Boolean,
)

/**
 * 全半角归一化器。
 *
 * 映射口径：半角可打印 ASCII 0x21–0x7E 加偏移 0xFEE0 得全角；空格 0x20 单独对到
 * 全角空格 0x3000；反向按同一偏移收回。区间外字符保持原样。
 */
object WidthNormalizer {

    /** 半角可打印字符下界（不含空格）。 */
    private const val HALF_LOW = 0x21

    /** 半角可打印字符上界。 */
    private const val HALF_HIGH = 0x7E

    /** 全角半角通用偏移量。 */
    private const val WIDTH_OFFSET = 0xFEE0

    /** 全角空格码位。 */
    private const val FULL_SPACE = 0x3000

    /** 类型安全入口：方向已在调用方钉死。 */
    fun convert(text: String, direction: WidthDirection): WidthOutcome =
        convertInternal(text, direction)

    /** 字符串容错入口：方向码未知时判 invalid，原串回落。 */
    fun convert(text: String, directionCode: String): WidthOutcome {
        val direction = WidthDirection.fromCode(directionCode)
            ?: return WidthOutcome(text, invalid = true)
        return convertInternal(text, direction)
    }

    private fun convertInternal(text: String, direction: WidthDirection): WidthOutcome {
        val mapped = text.map { char ->
            when (direction) {
                WidthDirection.HALF_TO_FULL -> halfToFull(char)
                WidthDirection.FULL_TO_HALF -> fullToHalf(char)
            }
        }.joinToString("")
        return WidthOutcome(mapped, invalid = false)
    }

    /** 半角转全角；区间外原样返回。 */
    private fun halfToFull(char: Char): Char = when (char.code) {
        0x20 -> FULL_SPACE.toChar()
        in HALF_LOW..HALF_HIGH -> (char.code + WIDTH_OFFSET).toChar()
        else -> char
    }

    /** 全角转半角；区间外原样返回。 */
    private fun fullToHalf(char: Char): Char = when (char.code) {
        FULL_SPACE -> 0x20.toChar()
        in 0xFF01..0xFF5E -> (char.code - WIDTH_OFFSET).toChar()
        else -> char
    }
}
