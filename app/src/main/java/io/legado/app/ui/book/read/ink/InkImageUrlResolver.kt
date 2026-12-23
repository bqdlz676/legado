package io.legado.app.ui.book.read.ink

/**
 * 图片引用地址归一纯 JVM 件（对账 I-1、E-8）。
 *
 * 口径回源旧面：网络 / 相对链接经 `AnalyzeUrl`，相对链接用章节 `baseUrl` 由
 * `NetworkUtils.getAbsoluteURL` 归一；epub / pdf / mobi 内嵌图由书源压缩包取流，
 * 本地缓存文件按 `MD5(src)` 落盘。本件只做地址分类与相对路径拼接，不发起下载、不解码。
 *
 * 不变式：空白 src 原样返回；不可判定域名时保留原 src（对齐旧 `AnalyzeUrl` 兜底口径）；
 * 不持有 Context / 下载器引用。
 */
object InkImageUrlResolver {

    private const val HTTP = "http://"
    private const val HTTPS = "https://"

    /**
     * 把章节 baseUrl 与图片 src 归一为可加载地址。
     *
     * @param baseUrl 章节地址（相对路径拼接基准），可为空。
     * @param src 正文图片引用（绝对 / 协议相对 / 根相对 / 相对路径 / data: / file:）。
     * @return 归一后的地址；src 空白时返回空白串。
     */
    fun resolve(baseUrl: String?, src: String?): String {
        val raw = src?.trim().orEmpty()
        if (raw.isEmpty()) return ""

        when {
            raw.startsWith(HTTP, ignoreCase = true) ||
                raw.startsWith(HTTPS, ignoreCase = true) ||
                raw.startsWith("ftp://", ignoreCase = true) ||
                raw.startsWith("data:", ignoreCase = true) ||
                raw.startsWith("file:", ignoreCase = true) ||
                raw.startsWith("content:", ignoreCase = true) -> return raw
        }

        val base = baseUrl?.trim().orEmpty()
        if (base.isEmpty()) return raw

        return when {
            raw.startsWith("//") -> {
                val scheme = if (base.startsWith(HTTPS, ignoreCase = true)) "https:" else "http:"
                scheme + raw
            }
            raw.startsWith("/") -> origin(base) + raw
            else -> joinRelative(base, raw)
        }
    }

    /** 取 baseUrl 的协议 + 域名（含端口）；无协议时返回空串。 */
    private fun origin(base: String): String {
        val schemeEnd = base.indexOf("://")
        if (schemeEnd < 0) return ""
        val rest = base.substring(schemeEnd + 3)
        val hostEnd = rest.indexOf('/').let { if (it < 0) rest.length else it }
        return base.substring(0, schemeEnd + 3) + rest.substring(0, hostEnd)
    }

    /** 相对路径拼接：合并 base 目录与 src，折叠 `..` 与 `.`。 */
    private fun joinRelative(base: String, raw: String): String {
        val baseOrigin = origin(base)
        val basePath = if (baseOrigin.isEmpty()) {
            base
        } else {
            base.substring(baseOrigin.length).trimStart('/')
        }
        var baseSegments = basePath.split('/').filter { it.isNotEmpty() && it != "." }
        // base 末段视为文档段；无尾斜杠时先落到其所在目录，再拼接相对路径。
        if (basePath.isNotEmpty() && !basePath.endsWith("/")) {
            baseSegments = if (baseSegments.isNotEmpty()) baseSegments.dropLast(1) else emptyList()
        }
        val rawSegments = raw.split('/').filter { it.isNotEmpty() }

        val merged = ArrayList<String>(baseSegments)
        for (segment in rawSegments) {
            when (segment) {
                ".." -> if (merged.isNotEmpty()) merged.removeAt(merged.lastIndex)
                "." -> Unit
                else -> merged.add(segment)
            }
        }
        val path = merged.joinToString("/")
        return if (baseOrigin.isEmpty()) path else "$baseOrigin/$path"
    }
}
