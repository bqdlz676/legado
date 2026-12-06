package io.legado.app.core.imports.path

/**
 * 路径归一纯规则集（纯字符串运算，不触碰文件系统）。
 *
 * 为什么集中在此：归一各步骤共用同一套常量与非法字符表，散落到归一器里会口径漂移；
 * 本件只做无副作用的字符串变换，便于逐条单测钉死规则。
 */
internal object PathRules {

    /** 单路径兜底长度上限：取常见文件系统路径长度的保守值，超长截断留痕；不猜真实挂载点限制。 */
    const val MAX_PATH_LENGTH: Int = 255

    /** 文件名非法字符表：跨端导入时 Windows 保留字符一律兜底替换，避免到目标端再炸；控制字符同列。 */
    private val ILLEGAL_CHARS = setOf('<', '>', ':', '"', '|', '?', '*')

    /** 反斜杠统一为正斜杠：为什么——来源可能是 Windows 路径串，归一后全链路只用 `/` 一种分隔。 */
    fun toSlash(raw: String): String = raw.replace('\\', '/')

    /** 折叠连续分隔符：为什么——多来源拼接常产生 `//`，语义等同单斜杠，不折叠会产生空段名。 */
    fun collapseSeparators(path: String): String {
        val out = StringBuilder(path.length)
        var lastSlash = false
        for (ch in path) {
            if (ch == '/') {
                if (!lastSlash) out.append('/')
                lastSlash = true
            } else {
                out.append(ch)
                lastSlash = false
            }
        }
        return out.toString()
    }

    /** 段名清洗：非法字符与控制字符替换为 `_`；返回清洗后段名与是否发生替换。 */
    fun sanitizeSegment(segment: String): Pair<String, Boolean> {
        var replaced = false
        val out = StringBuilder(segment.length)
        for (ch in segment) {
            if (ch in ILLEGAL_CHARS || ch.code < 32) {
                out.append('_') // 占位兜底不丢段名；替换后仍可读，便于人工找回
                replaced = true
            } else {
                out.append(ch)
            }
        }
        return out.toString() to replaced
    }

    /** 拆扩展名：返回（主名, 无点扩展名，已小写）；无点扩展名给空串。
     *  为什么扩展名必须小写：大小写差异不能被判成两种格式，嗅探与去重都依赖归一后的扩展名。 */
    fun splitExtension(name: String): Pair<String, String> {
        val dot = name.lastIndexOf('.')
        // 隐藏文件（段名以点开头且无第二个点）不算扩展名，避免 `.git` 被当成扩展名 git。
        if (dot <= 0) return name to ""
        val base = name.substring(0, dot)
        val ext = name.substring(dot + 1).lowercase()
        return base to ext
    }
}
