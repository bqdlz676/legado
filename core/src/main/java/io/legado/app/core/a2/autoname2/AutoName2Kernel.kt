package io.legado.app.core.a2.autoname2

/**
 * 自动命名内核：书名 + 作者 → 文件名候选；非法字符替换、长度截断、重名加序号、空名兜底。
 *
 * 纯算口径：可变状态全部封闭在单次调用栈内，不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一入参两次调用结果逐字段一致。全程字符迭代实现，不用正则，不引用
 * java.io.File，不碰 app/ui 与 core/text、core/render。
 *
 * 边界口径：
 * - 非法字符集：`\ / : * ? " < > |` 及码位 <32 的控制字符，逐字替换为下划线。
 * - 截断在序号避让之前：先把主名压到上限，再避让既有名；序号本身不再二次截断。
 * - 本包避让为大小写敏感的单趟基础避让；跨源、大小写不敏感的稳定消歧归 dupx2。
 */
object AutoName2 {

    /** 非法文件名字符（Windows 保留与 shell 通配），替换为下划线。 */
    private val ILLEGAL_CHARS = setOf('\\', '/', ':', '*', '?', '"', '<', '>', '|')

    /** 字符上限兜底：入参 ≤0 时按此值钳制，避免零长名。 */
    private const val DEFAULT_MAX_LENGTH = 64

    /** 截断中间件：压到上限后的主名与是否发生过截断。 */
    private data class Clamped(val base: String, val truncated: Boolean)

    /**
     * 清洗单段串：非法字符与控制字符替换为下划线，再去首尾空白。
     *
     * @return 清洗后串与被替换字符个数
     */
    fun sanitize(raw: String): Pair<String, Int> {
        if (raw.isEmpty()) return "" to 0
        var replaced = 0
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch in ILLEGAL_CHARS || ch.code < 32) {
                sb.append('_')
                replaced++
            } else {
                sb.append(ch)
            }
        }
        return sb.toString().trim() to replaced
    }

    /**
     * 由书名作者生成文件名候选。
     *
     * @param title 书名原始串
     * @param author 作者原始串
     * @param used 本趟既有名参照（不可变集合；本包内大小写敏感比对）
     * @param maxNameLength 文件名字符上限；≤0 按 64 兜底
     * @param fallback 书名作者皆空时的兜底名
     * @param separator 书名与作者之间的连接符
     */
    fun build(
        title: String,
        author: String,
        used: Set<String> = emptySet(),
        maxNameLength: Int = DEFAULT_MAX_LENGTH,
        fallback: String = "未命名",
        separator: String = " - ",
    ): AutoNameOutcome {
        val (cleanTitle, replacedTitle) = sanitize(title)
        val (cleanAuthor, replacedAuthor) = sanitize(author)
        val replacedIllegal = replacedTitle + replacedAuthor
        val limit = if (maxNameLength > 0) maxNameLength else DEFAULT_MAX_LENGTH

        val composed = when {
            cleanTitle.isNotEmpty() && cleanAuthor.isNotEmpty() -> cleanTitle + separator + cleanAuthor
            cleanTitle.isNotEmpty() -> cleanTitle
            cleanAuthor.isNotEmpty() -> cleanAuthor
            else -> ""
        }

        // 空名兜底：书名作者归一后皆空；兜底名也空才判 INVALID。
        if (composed.isEmpty()) {
            val (cleanFallback, replacedFallback) = sanitize(fallback)
            if (cleanFallback.isEmpty()) {
                return AutoNameOutcome(
                    finalName = "",
                    baseName = "",
                    mark = AutoNameMark2.INVALID,
                    replacedIllegal = replacedIllegal + replacedFallback,
                    truncated = false,
                    suffixed = false,
                )
            }
            val base = clampLength(cleanFallback, limit)
            val (finalName, suffixed) = avoid(base.base, used)
            return AutoNameOutcome(
                finalName = finalName,
                baseName = base.base,
                mark = AutoNameMark2.ASSUMED,
                replacedIllegal = replacedIllegal + replacedFallback,
                truncated = base.truncated,
                suffixed = suffixed,
            )
        }

        val clamped = clampLength(composed, limit)
        val (finalName, suffixed) = avoid(clamped.base, used)
        val mark = if (clamped.truncated) AutoNameMark2.CLAMPED else AutoNameMark2.PLAIN
        return AutoNameOutcome(
            finalName = finalName,
            baseName = clamped.base,
            mark = mark,
            replacedIllegal = replacedIllegal,
            truncated = clamped.truncated,
            suffixed = suffixed,
        )
    }

    /** 把主名压到字符上限；截断后剥掉尾部残留的空格与下划线。 */
    private fun clampLength(raw: String, limit: Int): Clamped {
        if (raw.length <= limit) return Clamped(raw, false)
        var cut = raw.substring(0, limit).trimEnd(' ', '_')
        // 截断段全是尾部填充字符时保留截断串，不把主名清成空串。
        if (cut.isEmpty()) cut = raw.substring(0, limit)
        return Clamped(cut, true)
    }

    /** 避让既有名：撞名则追加 ` (1)`、` (2)` …直到空闲；返回最终名与是否追加过序号。 */
    private fun avoid(base: String, used: Set<String>): Pair<String, Boolean> {
        if (base !in used) return base to false
        var n = 1
        while (true) {
            val candidate = "$base ($n)"
            if (candidate !in used) return candidate to true
            n++
        }
    }
}
