package io.legado.app.core.a2.lang2

/** 标签解析状态：VALID 合法；INVALID 格式非法。 */
enum class TagStatus { VALID, INVALID }

/**
 * 规范化后的语言标签。
 * primary 主语言小写；script 四字母脚本首字母大写其余小写；region 两字母区域大写。
 */
data class LangTag(
    val primary: String,
    val script: String?,
    val region: String?,
    val normalized: String,
)

/** 解析回执：tag 仅 VALID 时非空。 */
data class TagResult(val raw: String, val status: TagStatus, val tag: LangTag?)

/**
 * BCP-47 基础标签解析与规范化。
 *
 * 为什么规范化要在解析层收口：上层比对、落缓存、做匹配都依赖同一写法；若各调用方
 * 各自大小写处理，同一语言会拆成多个条目，匹配命中率被写法差异拖垮。
 */
object Tag {

    /**
     * 解析标签。接受 `-` 与 `_` 两种分隔符并归一为 `-`；主语言 2-3 字母，
     * 其后可跟四字母脚本与两字母区域；其余格式判 INVALID。
     */
    fun parse(raw: String): TagResult {
        if (raw.isBlank()) return TagResult(raw, TagStatus.INVALID, null)
        val parts = raw.trim().replace('_', '-').split('-')
        if (parts.size > MAX_PARTS) return TagResult(raw, TagStatus.INVALID, null)

        val primary = parts[0].lowercase()
        if (!isLetters(primary) || primary.length !in PRIMARY_MIN..PRIMARY_MAX) {
            return TagResult(raw, TagStatus.INVALID, null)
        }

        var script: String? = null
        var region: String? = null
        var index = 1
        if (parts.size >= 2 && parts[1].length == SCRIPT_LEN) {
            val candidate = parts[1]
            if (!isLetters(candidate)) return TagResult(raw, TagStatus.INVALID, null)
            script = candidate.lowercase().replaceFirstChar { it.uppercase() }
            index = 2
        }
        if (index < parts.size) {
            val candidate = parts[index]
            if (!isLetters(candidate) || candidate.length != REGION_LEN) {
                return TagResult(raw, TagStatus.INVALID, null)
            }
            region = candidate.uppercase()
            index++
        }
        if (index < parts.size) return TagResult(raw, TagStatus.INVALID, null)

        val normalized = listOfNotNull(primary, script, region).joinToString("-")
        return TagResult(raw, TagStatus.VALID, LangTag(primary, script, region, normalized))
    }

    private fun isLetters(s: String): Boolean = s.isNotEmpty() && s.all { it.isLetter() }

    private const val MAX_PARTS = 3
    private const val PRIMARY_MIN = 2
    private const val PRIMARY_MAX = 3
    private const val SCRIPT_LEN = 4
    private const val REGION_LEN = 2
}
