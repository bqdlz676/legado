package io.legado.app.help.security

import okhttp3.HttpUrl

/**
 * 网络层风险留痕告警。
 *
 * 边界（与任务口径一致）：
 * - **不强制禁 http**：存量书源大量走明文，这里只对明文降级留痕 WARN，不阻断；
 * - 可疑重定向目标（环回 / 私网 / 链路本地 / 非常见端口）逐条留痕 WARN；
 * - 证书宽松策略为既有兼容口径，本对象不收紧校验，只在接入点登记风险；
 * - 所有条目经 [SecurityAudit] 回源：来源（请求方 / 目标 URL）、字段（scheme/host/port）、规则编号。
 */
object NetworkRiskAudit {

    // region 规则编号

    const val RULE_CLEARTEXT = "NET-CLEARTEXT-01"
    const val RULE_PRIVATE_TARGET = "NET-PRIVATE-01"
    const val RULE_UNUSUAL_PORT = "NET-PORT-01"
    const val RULE_SSL_RELAXED = "NET-SSL-01"

    // endregion

    /** 常见阅读类站点端口；不在此集合的端口记 WARN 供复核，不拦截。 */
    private val COMMON_PORTS = setOf(80, 443, 8000, 8080, 8443, 8888, 9000, 3000, 5000, 7001)

    private val loopbackRegex = Regex(
        """^(?:127\.0\.0\.1|0\.0\.0\.0|localhost|::1)$""",
        RegexOption.IGNORE_CASE
    )

    private val privateRegex = Regex(
        """^(?:10\.|192\.168\.|169\.254\.|172\.(?:1[6-9]|2[0-9]|3[01])\.)"""
    )

    /**
     * 审计单次请求 / 重定向目标。重定向在 OkHttp 链路里会重新发请求，因此每个被跳到的目标都会经过这里。
     *
     * @param url 目标 URL
     * @param source 调用方定位（拦截器槽位 / 书源标识）
     */
    fun auditTarget(url: HttpUrl, source: String) {
        val host = url.host
        // 1. 明文降级：只留痕，不阻断。
        if (url.scheme == "http") {
            SecurityAudit.record(
                level = AuditLevel.WARN,
                area = "network",
                source = source,
                field = "scheme",
                ruleId = RULE_CLEARTEXT,
                excerpt = url.toString(),
                message = "明文 http 连接，内容与 Cookie 不具备传输保密性",
            )
        }

        // 2. 环回 / 私网 / 链路本地目标。
        if (loopbackRegex.matches(host) || privateRegex.containsMatchIn(host)) {
            SecurityAudit.record(
                level = AuditLevel.WARN,
                area = "network",
                source = source,
                field = "host",
                ruleId = RULE_PRIVATE_TARGET,
                excerpt = host,
                message = "目标指向环回 / 私网 / 链路本地地址，内网访问风险需复核",
            )
        }

        // 3. 非常见端口。
        if (url.port !in COMMON_PORTS) {
            SecurityAudit.record(
                level = AuditLevel.WARN,
                area = "network",
                source = source,
                field = "port",
                ruleId = RULE_UNUSUAL_PORT,
                excerpt = "$host:${url.port}",
                message = "目标使用非常见端口 ${url.port}，需确认是否为预期服务",
            )
        }
    }

    /**
     * 登记 OkHttp 全局宽松证书策略风险（既有兼容口径，未收紧校验）。
     * 在客户端装配时调用一次；后续若接入逐握手审计回调，可在此扩展。
     */
    fun recordRelaxedSslPolicy() {
        SecurityAudit.record(
            level = AuditLevel.WARN,
            area = "network",
            source = "okHttpClient",
            field = "tls",
            ruleId = RULE_SSL_RELAXED,
            excerpt = "unsafeTrustManager/unsafeHostnameVerifier",
            message = "OkHttp 沿用既有宽松证书与主机名校验，兼容存量书源；中间人风险需人工复核",
        )
    }
}
