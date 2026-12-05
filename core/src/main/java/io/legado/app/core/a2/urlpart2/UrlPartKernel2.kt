package io.legado.app.core.a2.urlpart2

/**
 * URL 部件核心件：scheme / host / port / path / query / fragment 切分。
 *
 * 口径：先校 scheme 字符族；`//` 之后到 `/ ? #` 为 authority，剥 userinfo 后分主机与端口；
 * 端口非数字判非法、越出 65535 收口记 CLAMPED；路径做百分号还原与规范再编码；
 * 默认端口按协议表省略。全程纯字符扫描，不引 java.net、不查 DNS。回执不丢原串。
 */
object UrlPartKernel2 {

    /**
     * 解析一个 URL 原文。
     * @param text 待解析串
     */
    fun parse(text: String): UrlParts2 {
        if (text.isBlank()) {
            return invalid(text, "空串或去空白后为空")
        }
        val trimmed = text.trim()
        val assumedTrim = trimmed != text

        val schemeColon = trimmed.indexOf(':')
        if (schemeColon < 0) return invalid(text, "缺 scheme 分隔符")

        val schemeRaw = trimmed.substring(0, schemeColon)
        val schemeError = schemeError(schemeRaw)
        if (schemeError != null) {
            return invalid(text, schemeError)
        }
        val scheme = schemeRaw.lowercase()
        val rest = trimmed.substring(schemeColon + 1)

        var authority = ""
        var remainder: String
        if (rest.startsWith("//")) {
            var end = rest.length
            for (i in 2 until rest.length) {
                val c = rest[i]
                if (c == '/' || c == '?' || c == '#') {
                    end = i
                    break
                }
            }
            authority = rest.substring(2, end)
            remainder = rest.substring(end)
        } else {
            remainder = rest
        }

        var host: String? = null
        var port: Int? = null
        var portClamped = false

        if (authority.isNotEmpty()) {
            val at = authority.lastIndexOf('@')
            val hostPort = if (at >= 0) authority.substring(at + 1) else authority
            val colon = hostPort.lastIndexOf(':')
            val hostStr: String
            val portStr: String
            if (colon >= 0) {
                hostStr = hostPort.substring(0, colon)
                portStr = hostPort.substring(colon + 1)
            } else {
                hostStr = hostPort
                portStr = ""
            }
            if (hostStr.isEmpty()) return invalid(text, "主机为空")
            host = hostStr.lowercase()

            if (portStr.isNotEmpty()) {
                if (!portStr.all { it.isDigit() }) return invalid(text, "端口含非数字字符")
                val parsed = portStr.toIntOrNull() ?: return invalid(text, "端口不可解析")
                if (parsed > 65535) {
                    port = 65535
                    portClamped = true
                } else {
                    port = parsed
                }
            }
        }

        var fragment: String? = null
        var pathPart = remainder
        val hash = remainder.indexOf('#')
        if (hash >= 0) {
            fragment = remainder.substring(hash + 1)
            pathPart = remainder.substring(0, hash)
        }
        var path = pathPart
        var query: String? = null
        val q = pathPart.indexOf('?')
        if (q >= 0) {
            query = pathPart.substring(q + 1)
            path = pathPart.substring(0, q)
        }

        val decoded = UrlEncode2.decode(path)
        val reencoded = UrlEncode2.encode(decoded.decoded)
        val portOmitted = port == null || UrlEncode2.defaultPort(scheme) == port

        val mark = when {
            portClamped -> UrlPart2Mark2.CLAMPED
            assumedTrim || decoded.malformed -> UrlPart2Mark2.ASSUMED
            else -> UrlPart2Mark2.PLAIN
        }
        return UrlParts2(
            raw = text, scheme = scheme, host = host, port = port,
            portOmitted = portOmitted, path = path, query = query, fragment = fragment,
            decodedPath = decoded.decoded, reencoded = reencoded,
            illegalChars = emptyList(), mark = mark, issue = null,
        )
    }

    /** scheme 字符族校验；返回首个非法说明，null 记合格。 */
    private fun schemeError(s: String): String? {
        if (s.isEmpty()) return "scheme 为空"
        if (!(s[0] in 'a'..'z' || s[0] in 'A'..'Z')) return "scheme 首字符非法"
        for (i in 1 until s.length) {
            val c = s[i]
            if (!(c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' ||
                c == '+' || c == '-' || c == '.')
            ) {
                return "scheme 含非法字符"
            }
        }
        return null
    }

    private fun invalid(text: String, issue: String): UrlParts2 = UrlParts2(
        raw = text, scheme = null, host = null, port = null, portOmitted = true,
        path = "", query = null, fragment = null, decodedPath = null, reencoded = null,
        illegalChars = emptyList(), mark = UrlPart2Mark2.INVALID, issue = issue,
    )
}
