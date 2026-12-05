package io.legado.app.core.a2.export2

/**
 * 文件名生成回执：最终文件名与三处修整标记。
 *
 * 为什么把修整痕迹落成标记而不是静默替换：上层清单与排障需要区分「原名直接落盘」
 * 与「名字被清洗/截断/避让过」；静默修整会让同名覆盖、格式异常等问题无从回溯。
 *
 * @param name 最终可用文件名（不含目录路径）
 * @param sanitized 原名含非法字符，已替换为下划线
 * @param truncated 原名超长，已截到长度上限
 * @param renamed 与既有文件名重名，已追加序号避让
 */
data class FileNameResult(
    val name: String,
    val sanitized: Boolean,
    val truncated: Boolean,
    val renamed: Boolean,
)

/**
 * 文件名生成：非法字符替换、超长截断标 truncated、重名追加序号标 renamed。
 *
 * 为什么清洗、截断、避让分三步收口在本对象：文件名合法性是同一不变量，散到上层
 * 各自处理会出现清洗口径不一、截断位置漂移、序号避让规则冲突等问题。
 */
object FileNameFactory {

    /** 文件名长度上限；跨端文件系统共性约束，超出从右端截断。 */
    const val MAX_LENGTH = 80

    /** 文件系统保留的非法字符集合；控制字符另行判定。 */
    private val ILLEGAL_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /**
     * 清洗文件名：非法字符与控制字符一律替换为下划线。
     *
     * 为什么替换而不是删除：直接删除会把相邻字符黏连（如 "a/b" → "ab"），替换保
     * 留字间距，重名避让时差异更可读。
     */
    fun sanitize(raw: String): String {
        val builder = StringBuilder(raw.length)
        for (char in raw) {
            builder.append(if (char in ILLEGAL_CHARS || char.code < 32) '_' else char)
        }
        return builder.toString()
    }

    /**
     * 生成一个不与既有清单冲突的文件名。
     *
     * @param raw 原始文件名（不含扩展名另行处理的场景由上层拼接）
     * @param existing 本批次已占用的文件名集合；避让只对该集合生效
     */
    fun generate(raw: String, existing: Set<String>): FileNameResult {
        val sanitizedRaw = sanitize(raw)
        // 清洗后为空、或整串仅由非法字符替换出的下划线占位，兜底为「未命名」。
        val cleaned = if (sanitizedRaw.isBlank() || sanitizedRaw.all { it == '_' }) "未命名" else sanitizedRaw
        val truncated = cleaned.length > MAX_LENGTH
        val base = cleaned.take(MAX_LENGTH)

        var name = base
        var renamed = false
        var suffix = 2
        // 重名时依次追加 (2)、(3)……直到避让成功；existing 只读，不回写。
        while (name in existing) {
            renamed = true
            name = "$base ($suffix)"
            suffix++
        }

        val sanitized = raw != cleaned
        return FileNameResult(
            name = name,
            sanitized = sanitized,
            truncated = truncated,
            renamed = renamed,
        )
    }
}
