package io.legado.app.ui.book.read.ink

/**
 * 正文链接分类 / 路由裁决纯 JVM 件（对账 L-1、L-3、L-4、E-6）。
 *
 * 口径回源旧面：
 *  - 链接列 `TextHtmlColumn.linkUrl` 由 `URLSpan` 抽取；点击拉起外链确认弹窗；
 *  - 内部章跳转交既有翻章 / 目录定位通道，章内锚点交页内定位；
 *  - 长按复制旧面复制选中可见文本，原始 URL 复制为补齐裁决位。
 *
 * 本件只做 URL 分类与复制文本裁决，不持有 Activity / Context，不直接打开链接。
 */

/** 链接路由目标。 */
sealed interface InkLinkTarget {

    /** 外部 URL：交既有外链确认弹窗通道。 */
    data class External(val url: String) : InkLinkTarget

    /** 内部章：交既有翻章 / 目录定位通道。 */
    data class InternalChapter(val chapterUrl: String) : InkLinkTarget

    /** 章内锚点：交既有页内定位通道。 */
    data class Anchor(val ref: String) : InkLinkTarget

    /** 脚注引用：交脚注面板通道。 */
    data class FootnoteRef(val id: String) : InkLinkTarget

    /** 空链接 / 无法识别：不出跳转 / 复制动作。 */
    data object Unresolved : InkLinkTarget
}

object InkLinkRouter {

    private const val SCHEME_HTTP = "http://"
    private const val SCHEME_HTTPS = "https://"
    private const val SCHEME_FTP = "ftp://"
    private const val SCHEME_MAILTO = "mailto:"
    private const val SCHEME_TEL = "tel:"
    private const val SCHEME_FOOTNOTE = "footnote:"
    private const val SCHEME_NOTE = "note:"

    /** 分类链接；空白 / 无法识别返回 [InkLinkTarget.Unresolved]。 */
    fun classify(url: String?): InkLinkTarget {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return InkLinkTarget.Unresolved

        when {
            raw.startsWith(SCHEME_FOOTNOTE, ignoreCase = true) ->
                return InkLinkTarget.FootnoteRef(raw.substring(SCHEME_FOOTNOTE.length))
            raw.startsWith(SCHEME_NOTE, ignoreCase = true) ->
                return InkLinkTarget.FootnoteRef(raw.substring(SCHEME_NOTE.length))
            raw.startsWith("#") ->
                return InkLinkTarget.Anchor(raw.removePrefix("#"))
            isExternalScheme(raw) ->
                return InkLinkTarget.External(raw)
        }

        // 带自定义 scheme（非 http/ftp/mailto/tel）视为内部章引用；裸片段按章内锚点。
        return if (raw.contains("://")) {
            InkLinkTarget.InternalChapter(raw)
        } else {
            InkLinkTarget.Anchor(raw)
        }
    }

    /** 是否外部可打开链接（http / https / ftp / mailto / tel）。 */
    fun isExternal(url: String?): Boolean {
        val raw = url?.trim().orEmpty()
        return isExternalScheme(raw)
    }

    /**
     * 长按复制裁决：优先复制可见文本；可见文本为空时回退原始 URL；两者皆空返回 `null`。
     * 对齐旧面「复制选中可见文本」口径，原始 URL 复制为补齐位。
     */
    fun copyText(visible: String?, url: String?): String? {
        val text = visible?.trim().orEmpty()
        if (text.isNotEmpty()) return text
        val link = url?.trim().orEmpty()
        return link.ifEmpty { null }
    }

    private fun isExternalScheme(raw: String): Boolean =
        raw.startsWith(SCHEME_HTTP, ignoreCase = true) ||
            raw.startsWith(SCHEME_HTTPS, ignoreCase = true) ||
            raw.startsWith(SCHEME_FTP, ignoreCase = true) ||
            raw.startsWith(SCHEME_MAILTO, ignoreCase = true) ||
            raw.startsWith(SCHEME_TEL, ignoreCase = true)
}
