@file:Suppress("unused")

package io.legado.app.utils

import android.annotation.SuppressLint
import android.icu.text.Collator
import android.icu.util.ULocale
import cn.hutool.core.net.URLEncodeUtil
import io.legado.app.constant.AppPattern
import io.legado.app.constant.AppPattern.dataUriRegex
import java.lang.Character.codePointCount
import java.lang.Character.offsetByCodePoints
import java.net.InetAddress
import java.util.Locale

fun String?.safeTrim() = if (this.isNullOrBlank()) null else this.trim()

fun String?.isContentScheme(): Boolean = this?.startsWith("content://") == true

fun String?.isUri(): Boolean {
    this ?: return false
    return this.startsWith("file://", true) || isContentScheme()
}

fun String?.isAbsUrl() =
    this?.let {
        it.startsWith("http://", true) || it.startsWith("https://", true)
    } ?: false

fun String?.isDataUrl() =
    this?.let {
        dataUriRegex.matches(it)
    } ?: false

fun String?.isJson(): Boolean =
    this?.run {
        val str = this.trim()
        when {
            str.startsWith("{") && str.endsWith("}") -> true
            str.startsWith("[") && str.endsWith("]") -> true
            else -> false
        }
    } ?: false

fun String?.isJsonObject(): Boolean =
    this?.run {
        val str = this.trim()
        str.startsWith("{") && str.endsWith("}")
    } ?: false

fun String?.isJsonArray(): Boolean =
    this?.run {
        val str = this.trim()
        str.startsWith("[") && str.endsWith("]")
    } ?: false

fun String?.isXml(): Boolean =
    this?.run {
        val str = this.trim()
        str.startsWith("<") && str.endsWith(">")
    } ?: false

fun String?.isTrue(nullIsTrue: Boolean = false): Boolean {
    if (this.isNullOrBlank() || this == "null") {
        return nullIsTrue
    }
    return !this.trim().matches("(?i)^(?:false|no|not|0|0.0)$".toRegex())
}

fun String.isHex(): Boolean {
    return all {c ->
        c in '0'..'9' || c in 'A'..'F' || c in 'a'..'f'
    }
}

fun String.splitNotBlank(vararg delimiter: String, limit: Int = 0): Array<String> = run {
    this.split(*delimiter, limit = limit).map { it.trim() }.filterNot { it.isBlank() }
        .toTypedArray()
}

fun String.splitNotBlank(regex: Regex, limit: Int = 0): Array<String> = run {
    this.split(regex, limit).map { it.trim() }.filterNot { it.isBlank() }.toTypedArray()
}

/**
 * Returns the normalized group list after an exact rename, or null when [oldGroup]
 * is not a complete group member.
 */
fun String?.renameGroupExact(oldGroup: String, newGroup: String?): String? {
    val groups = this
        ?.splitNotBlank(AppPattern.splitGroupRegex)
        ?.toCollection(linkedSetOf())
        ?: return null
    if (!groups.remove(oldGroup)) return null
    if (!newGroup.isNullOrEmpty()) {
        groups.addAll(newGroup.splitNotBlank(AppPattern.splitGroupRegex))
    }
    return groups.joinToString(",")
}

@SuppressLint("ObsoleteSdkInt")
fun String.cnCompare(other: String): Int {
    return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
        Collator.getInstance(ULocale.SIMPLIFIED_CHINESE).compare(this, other)
    } else {
        java.text.Collator.getInstance(Locale.CHINA).compare(this, other)
    }
}

/**
 * 字符串所占内存大小
 */
fun String?.memorySize(): Int {
    this ?: return 0
    return 40 + 2 * length
}

/**
 * 将字符串拆分为单个字符,包含emoji
 */
fun CharSequence.toStringArray(): Array<String> {
    var codePointIndex = 0
    return try {
        Array(codePointCount(this, 0, length)) {
            val start = codePointIndex
            codePointIndex = offsetByCodePoints(this, start, 1)
            substring(start, codePointIndex)
        }
    } catch (e: Exception) {
        split("").toTypedArray()
    }
}

fun String.escapeRegex(): String {
    return replace(AppPattern.regexCharRegex, "\\\\$0")
}

fun String.encodeURI(): String = URLEncodeUtil.encodeQuery(this)

/**
 * 文件名/目录段中的 C0 控制字符（0x00-0x1F）与 DEL（0x7F）。
 * 书源规则可夹带不可见字符，落盘前统一替换为下划线；保留可见空白与标点。
 */
private val fileNameControlCharRegex = Regex("[\\u0000-\\u001F\\u007F]")

// 扩展名段白名单：1-5 位字母数字；非法字符/过长/含分隔符的后缀一律剥除，主名净化口径不变。
private val fileExtRegex = Regex("^[A-Za-z\\d]{1,5}$")

/** 单段文件名 UTF-8 字节上限，留出扩展名与 Provider 余量，低于文件系统 255 字节硬限。 */
private const val FILE_NAME_MAX_BYTES = 200

/** 目录段 UTF-8 字节上限，导出图片三级目录段更短。 */
private const val DIR_SEGMENT_MAX_BYTES = 40

/** 净化后为空时的回落占位名。 */
private const val FILE_NAME_FALLBACK = "untitled"

/**
 * 按 UTF-8 字节钳长的共享净化内核：替换保留字/控制字符，剥首尾点与空格，按码点累加字节，
 * 避免在多字节字符中间切断。返回空串表示净化后无有效字符。
 */
private fun String.cleanFileNameComponent(maxBytes: Int): String {
    val cleaned = fileNameControlCharRegex.replace(this, "_")
        .replace(AppPattern.fileNameRegex2, "_")
        .trim().trimStart('.', ' ').trimEnd('.', ' ')
    if (cleaned.isBlank()) return ""
    val kept = StringBuilder()
    var bytes = 0
    for (codePoint in cleaned.toStringArray()) {
        val cpBytes = codePoint.toByteArray(Charsets.UTF_8).size
        if (bytes + cpBytes > maxBytes) break
        kept.append(codePoint)
        bytes += cpBytes
    }
    return kept.trim().trimStart('.', ' ').trimEnd('.', ' ').toString()
}

fun String.normalizeFileName(): String {
    return cleanFileNameComponent(FILE_NAME_MAX_BYTES).ifBlank { FILE_NAME_FALLBACK }
}

/**
 * 净化单层目录段（导出图片子目录等）：去路径分隔符/保留字/控制字符，剥首尾点与空格，
 * 按 UTF-8 字节钳到 [DIR_SEGMENT_MAX_BYTES]；空值回落 [fallback]。
 * 与 [normalizeFileName] 同口径，目录段不保留扩展名。
 */
fun String.sanitizeDirSegment(fallback: String): String {
    return cleanFileNameComponent(DIR_SEGMENT_MAX_BYTES).ifBlank { fallback }
}

/**
 * 净化落盘书名文件（保留扩展名）：去控制字符/路径分隔符/保留字，剥首尾点与空格，
 * 按 UTF-8 字节钳长；扩展名单独过白名单（1-5 位字母数字），非法/过长后缀剥除。空值回落 [fallback]。
 */
fun String.sanitizeBookFileName(fallback: String): String {
    val base = substringBeforeLast('.', this)
    val ext = substringAfterLast('.', "")
    val safeBase = base.cleanFileNameComponent(FILE_NAME_MAX_BYTES).ifBlank { fallback }
    val safeExt = if (ext.matches(fileExtRegex)) ext else ""
    return if (safeExt.isBlank()) safeBase else "$safeBase.$safeExt"
}

/**
 * 将ip字符串转为InetAddress
 */
fun String.parseIpsFromString(): List<InetAddress>? =
    split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { it.runCatching { InetAddress.getByName(this) }.getOrNull() }
        .takeIf { it.isNotEmpty() }


fun String.quoteReplacementJs(): String {
    if (!this.contains('\\')) {
        return this
    }
    val sb = StringBuilder()
    for (c in this) {
        if (c == '\\') {
            sb.append("\\\\")
        } else {
            sb.append(c)
        }
    }
    return sb.toString()
}
