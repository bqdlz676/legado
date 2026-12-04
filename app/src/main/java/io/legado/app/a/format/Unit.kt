package io.legado.app.a.format

import java.util.Locale

/**
 * 数值单位格式化：字节（B/KB/MB/GB）与中文量级（万/亿）两套。
 *
 * 为什么对象名不用 `Unit`：`Unit` 与 kotlin.Unit 同名冲突风险大，
 * 开工前 grep 亦命中仓内既有私有嵌套 `data class Unit`，按规矩换名 `SizeUnit`。
 *
 * 非法口径：负值 / 不可解析数值判 invalid；字符串入口返回原串，
 * 数值入口返回 "invalid"，全程不抛异常。
 */
object SizeUnit {

    private const val KB = 1024L
    private const val MB = KB * 1024L
    private const val GB = MB * 1024L
    private const val WAN = 10_000L
    private const val YI = 100_000_000L

    /** 字节大小格式化：B/KB/MB/GB，两位小数；负值返 invalid。 */
    fun byteSize(bytes: Long): String = when {
        bytes < 0 -> "invalid"
        bytes < KB -> "$bytes B"
        bytes < MB -> String.format(Locale.ROOT, "%.2f KB", bytes.toDouble() / KB)
        bytes < GB -> String.format(Locale.ROOT, "%.2f MB", bytes.toDouble() / MB)
        else -> String.format(Locale.ROOT, "%.2f GB", bytes.toDouble() / GB)
    }

    /** 中文量级格式化：万 / 亿；不足万按原值；负值返 invalid。 */
    fun humanNumber(value: Long): String = when {
        value < 0 -> "invalid"
        value < WAN -> "$value"
        value < YI -> String.format(Locale.ROOT, "%.2f 万", value.toDouble() / WAN)
        else -> String.format(Locale.ROOT, "%.2f 亿", value.toDouble() / YI)
    }

    /** 字符串入口：解析失败 / 负值一律返回原串，不抛。 */
    fun byteSize(raw: String): String = parse(raw)?.let { byteSize(it) } ?: raw

    /** 字符串入口：解析失败 / 负值一律返回原串，不抛。 */
    fun humanNumber(raw: String): String = parse(raw)?.let { humanNumber(it) } ?: raw

    private fun parse(raw: String): Long? = raw.trim().toLongOrNull()?.takeIf { it >= 0 }
}
