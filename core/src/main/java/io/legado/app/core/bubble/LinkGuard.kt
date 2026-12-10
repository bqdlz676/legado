package io.legado.app.core.bubble

/**
 * 跳转前链接协议白名单与形态校验纯 JVM 内核（A 段纯新增，只落判定内核；不接 UI、不触网、
 * 不读时钟、不引平台类型）。
 *
 * 〔职责边界〕本件只回答「这条链接跳转前能不能放行、属哪一类、因何被拒」：吃原始链接串，
 * 出密封校验结论。不做可达性探测、不打开目标、不把相对路径解析成绝对地址、不内置链接表；
 * 路由跳转、上下文拼址、气泡展示归后置接线层。
 *
 * 〔裁决次序，固定〕① 空 / 纯空白 → ② 含 NUL 空字节 → ③ 超长 → ④ 无协议先归类
 * （# 锚点 / 开头 / 其余相对）→ ⑤ 协议提取并小写归一，不在封闭集落拒绝 → ⑥ http/https
 * 主机提取与缺主机闸 → ⑦ 归一主机小写后放行。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；同输入两次调用结论逐字段一致（幂等），判定次序固定，
 * 禁随机、禁 hash 序依赖、禁 `null` 兜底、禁静默降级。
 */
object LinkGuard {

    /**
     * 校验入口：对一条待跳转链接做协议白名单与形态校验。
     *
     * 校验次序：空白闸 → 空字节闸 → 超长闸 → 无协议归类 → 协议白名单闸 → 主机闸 → 归一放行。
     * 任一非法维度落封闭 sealed 分支，不抛异常、不补默认目标。
     *
     * @param raw 原始链接串；空白 / 畸形串在裁决入口落拒绝态。
     * @return 密封结论三分支：[LinkGuardState.Accepted] / [LinkGuardState.Classified] /
     *   [LinkGuardState.Rejected]。
     */
    fun check(raw: String): LinkGuardState {
        // 边界一：空 / 纯空白——无可校验对象，落空输入拒绝，不造默认目标。
        if (raw.isBlank()) {
            return LinkGuardState.Rejected(
                reason = LinkRejectReason.EMPTY_INPUT,
                message = "链接为空串或纯空白，无可跳转对象，须上层补目标链接",
                original = raw,
            )
        }

        // 边界二：含 NUL（U+0000）空字节——判畸形，拦截带控制字符的串。
        if (raw.contains(LinkGuardBudget.NUL_CHAR)) {
            return LinkGuardState.Rejected(
                reason = LinkRejectReason.CONTAINS_NULL_BYTE,
                message = "链接含 NUL（U+0000）空字节，判畸形，不予放行",
                original = raw,
            )
        }

        // 边界三：超长——字符数超上限即拒，不在内核二次截断。
        if (raw.length > LinkGuardBudget.MAX_URL_LENGTH) {
            return LinkGuardState.Rejected(
                reason = LinkRejectReason.TOO_LONG,
                message = "链接长度 ${raw.length} 超过上限 ${LinkGuardBudget.MAX_URL_LENGTH}，判超长畸形",
                original = raw,
            )
        }

        // 无显式协议：按首字符归类为站内锚点 / 站点绝对路径 / 相对路径，不发起外部跳转。
        val colonIndex = raw.indexOf(':')
        val scheme = extractScheme(raw, colonIndex)
        if (scheme == null) {
            val category = when {
                raw.startsWith("#") -> LinkCategory.ANCHOR
                raw.startsWith("/") -> LinkCategory.ABSOLUTE_PATH
                else -> LinkCategory.RELATIVE_PATH
            }
            return LinkGuardState.Classified(
                category = category,
                model = LinkModel(original = raw, scheme = null, host = null),
            )
        }

        // 协议归一：小写后比对封闭白名单；不在集内（含 javascript / data / file 等）落拒绝，禁通配。
        val normalizedScheme = scheme.lowercase()
        if (normalizedScheme !in LinkGuardBudget.ALLOWED_SCHEMES) {
            return LinkGuardState.Rejected(
                reason = LinkRejectReason.SCHEME_NOT_ALLOWED,
                message = "协议「$normalizedScheme」不在封闭白名单 " +
                    LinkGuardBudget.ALLOWED_SCHEMES.joinToString("/") + "，不予放行",
                original = raw,
            )
        }

        // 主机提取：仅 http / https 需要主机；mailto / tel 无主机概念，主机记 null 放行。
        val host = if (normalizedScheme == "http" || normalizedScheme == "https") {
            extractHost(raw, colonIndex)
        } else {
            null
        }
        // 缺主机闸只约束 http/https；mailto / tel 无主机概念，null 属正常放行形态。
        if (host == null && (normalizedScheme == "http" || normalizedScheme == "https")) {
            return LinkGuardState.Rejected(
                reason = LinkRejectReason.HOST_MISSING,
                message = "$normalizedScheme 链接缺主机段（如 https:///path 或 https://），不予放行",
                original = raw,
            )
        }

        return LinkGuardState.Accepted(
            scheme = normalizedScheme,
            host = host,
            model = LinkModel(original = raw, scheme = normalizedScheme, host = host),
        )
    }

    // ---- 内部实现 ----

    /**
     * 提取显式协议：冒号前的字符段；冒号出现在首个 `/`、`?`、`#` 之前才算协议分隔，
     * 否则视为无协议。提取后不在此归一化，归一由入口统一小写。
     */
    private fun extractScheme(raw: String, colonIndex: Int): String? {
        if (colonIndex <= 0) return null
        val slash = raw.indexOf('/')
        val query = raw.indexOf('?')
        val anchor = raw.indexOf('#')
        val beforeSlash = slash == -1 || colonIndex < slash
        val beforeQuery = query == -1 || colonIndex < query
        val beforeAnchor = anchor == -1 || colonIndex < anchor
        if (!beforeSlash || !beforeQuery || !beforeAnchor) return null
        val candidate = raw.substring(0, colonIndex)
        // 协议段须为协议字符（字母 / 数字 / 加号 / 点 / 连字符）；含空格或中文等即不判为协议。
        if (candidate.isEmpty() || candidate.any { !it.isSchemeChar() }) return null
        return candidate
    }

    /** 主机提取：`scheme://` 之后到下一个 `/`、`?`、`#` 或端口冒号为止；归一化小写。 */
    private fun extractHost(raw: String, colonIndex: Int): String? {
        val afterScheme = raw.substring(colonIndex + 1)
        if (!afterScheme.startsWith("//")) return null
        val authority = afterScheme.removePrefix("//")
        val endIndex = authority.indexOfAny(charArrayOf('/', '?', '#'))
        val hostPort = if (endIndex == -1) authority else authority.substring(0, endIndex)
        // 去掉用户信息段（user@host）与端口（host:port）；本件只留主机。
        val atIndex = hostPort.lastIndexOf('@')
        val hostPart = if (atIndex != -1) hostPort.substring(atIndex + 1) else hostPort
        val colon = hostPart.indexOf(':')
        val host = if (colon != -1) hostPart.substring(0, colon) else hostPart
        return host.lowercase().ifBlank { null }
    }

    /** 协议字符判定：整体限字母 / 数字 / `+` / `.` / `-`（RFC 3986 scheme 字符集宽松口径）。 */
    private fun Char.isSchemeChar(): Boolean =
        isLetterOrDigit() || this == '+' || this == '.' || this == '-'
}
