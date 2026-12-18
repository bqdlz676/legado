package io.legado.app.core.importing

/**
 * 深链/分享落地页状态机（纯 JVM 纯函数）。
 *
 * 口径：
 * 1. 有效 → 落地目标；
 * 2. 失效（注册表未命中）→ 说明页模型，正文带收录声明，可操作不白屏；
 * 3. 未知 scheme / 空链接 → 说明页模型，不崩；
 * 4. 任何分支都不抛异常，异常输入一律落到可操作说明页。
 */
object DeepLinkResolver {

    /** 落地结果：落地目标 或 失效说明页。 */
    sealed interface Landing {

        /** 命中注册表，落到目标。 */
        data class Resolved(val target: DeepLinkTarget) : Landing

        /** 失效/异常：说明页模型 + 三要素提示。 */
        data class NotFound(val page: NotFoundPageModel, val notice: ImportFailureNotice) : Landing
    }

    /** 受理协议：应用内深链 + 常规 http/https 落地页。 */
    private val knownSchemes = setOf("legado", "http", "https")

    fun resolve(link: String?, registry: DeepLinkRegistry): Landing {
        val raw = link?.trim().orEmpty()
        if (raw.isEmpty()) {
            val page = NotFoundPageModel.ofInvalid(null)
            return Landing.NotFound(page, emptyLinkNotice(page))
        }
        val scheme = schemeOf(raw)
        if (scheme == null || scheme !in knownSchemes) {
            val shown = scheme ?: "未知"
            val page = NotFoundPageModel.ofUnknownScheme(shown)
            return Landing.NotFound(page, unknownSchemeNotice(page, shown))
        }
        val target = registry.resolve(raw)
            ?: return Landing.NotFound(
                NotFoundPageModel.ofInvalid(raw),
                invalidLinkNotice(NotFoundPageModel.ofInvalid(raw)),
            )
        return Landing.Resolved(target)
    }

    /** 取 scheme；无 `://` 分隔或 scheme 为空返回 null。 */
    private fun schemeOf(link: String): String? {
        val idx = link.indexOf("://")
        if (idx <= 0) return null
        return link.substring(0, idx).lowercase()
    }

    private fun emptyLinkNotice(page: NotFoundPageModel) = ImportFailureNotice(
        code = FailureCode.INVALID_LINK,
        reason = "分享链接为空，无法落地",
        nextAction = page.invalidStateText,
        alternative = "可返回上一页，或通过手动录入查找书籍",
    )

    private fun unknownSchemeNotice(page: NotFoundPageModel, scheme: String) = ImportFailureNotice(
        code = FailureCode.UNKNOWN_SCHEME,
        reason = "不支持的链接协议：$scheme",
        nextAction = page.invalidStateText,
        alternative = "可返回上一页，或通过手动录入查找书籍",
    )

    private fun invalidLinkNotice(page: NotFoundPageModel) = ImportFailureNotice(
        code = FailureCode.INVALID_LINK,
        reason = "分享链接已失效或对应内容不存在",
        nextAction = page.invalidStateText,
        alternative = "可返回上一页，或通过手动录入查找书籍",
    )
}
