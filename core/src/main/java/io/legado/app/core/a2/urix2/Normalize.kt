package io.legado.app.core.a2.urix2

/**
 * 归一留痕分支：仅 http(s) 走归一；其余协议标 unsupported，原串原样返回。
 * 为什么保留 unsupported 而不是一律拒掉：本层是通用 URL 预处理，ftp / file / 自定义
 * 协议交上层各自的处理器；强行套 http 归一规则会改坏非网络地址。
 */
enum class NormalizeFlag { NORMAL, UNSUPPORTED_SCHEME }

/**
 * 归一后的不可变结果。
 * @param text 归一后的地址；[NormalizeFlag.UNSUPPORTED_SCHEME] 时为输入原串。
 * @param flag 留痕分支，供统计包按支路计数。
 */
data class NormalizedUrl(val text: String, val flag: NormalizeFlag)

/**
 * URL 归一器：host 小写、去默认端口、query 排序、点段折叠。
 * 为什么只做这四件：大小写、默认端口、参数顺序、`.`/`..` 段是同一资源的不同写法；
 * 编码转义、大小写敏感路径等歧义留给上层，本层不猜。
 */
object UrlNormalizer {

    private const val HTTP = "http"
    private const val HTTPS = "https"

    /** 各协议默认端口：归一后省略，避免 `http://a.com:80` 与 `http://a.com` 被当成两个键。 */
    private val DEFAULT_PORTS = mapOf(HTTP to 80, HTTPS to 443)

    /**
     * 归一一条输入；null 与空白返回空串并标 unsupported。
     */
    fun normalize(raw: String?): NormalizedUrl {
        if (raw == null) return NormalizedUrl("", NormalizeFlag.UNSUPPORTED_SCHEME)
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return NormalizedUrl("", NormalizeFlag.UNSUPPORTED_SCHEME)

        // 片段只服务浏览器内定位，不作为资源身份键；归一前剥离，避免同资源被片段切开。
        val noFragment = trimmed.substringBefore('#')
        val parts = UriParser.parse(noFragment)
        if (parts.flag == UriFlag.INVALID) return NormalizedUrl(trimmed, NormalizeFlag.UNSUPPORTED_SCHEME)

        val scheme = parts.scheme.lowercase()
        if (scheme != HTTP && scheme != HTTPS) {
            return NormalizedUrl(trimmed, NormalizeFlag.UNSUPPORTED_SCHEME)
        }

        val host = parts.host.lowercase()
        val port = dropDefaultPort(scheme, parts.port)
        val foldedPath = foldDotSegments(parts.path)
        val sortedQuery = sortQuery(parts.query)

        val authority = if (port > 0) "$host:$port" else host
        val queryPart = if (sortedQuery.isEmpty()) "" else "?$sortedQuery"
        return NormalizedUrl("$scheme://$authority$foldedPath$queryPart", NormalizeFlag.NORMAL)
    }

    private fun dropDefaultPort(scheme: String, port: Int): Int {
        val defaultPort = DEFAULT_PORTS[scheme]
        return if (port > 0 && port != defaultPort) port else -1
    }

    /** 点段折叠：`.` 丢弃，`..` 回退上一段；根上的 `..` 不越界，避免爬出 `/`。 */
    private fun foldDotSegments(path: String): String {
        if (path.isEmpty()) return ""
        val rawSegments = path.split('/').filter { it.isNotEmpty() }
        val folded = mutableListOf<String>()
        for (segment in rawSegments) {
            when (segment) {
                "." -> Unit
                ".." -> if (folded.isNotEmpty()) folded.removeAt(folded.size - 1)
                else -> folded.add(segment)
            }
        }
        val joined = folded.joinToString("/")
        val trailingSlash = path.endsWith("/") && folded.isNotEmpty()
        return if (joined.isEmpty()) "/" else "/$joined${if (trailingSlash) "/" else ""}"
    }

    /** 查询参数按键再按值排序：同资源不同参数顺序归一为同一串，便于去重与缓存键比对。 */
    private fun sortQuery(query: String): String {
        if (query.isEmpty()) return ""
        val pairs = query.split('&').filter { it.isNotEmpty() }
        return pairs.sortedWith(compareBy({ it.substringBefore('=') }, { it.substringAfter('=') }))
            .joinToString("&")
    }
}
