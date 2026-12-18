package io.legado.app.core.importing

/**
 * 外部导入统一入口的原始信封（只读值对象，纯 JVM）。
 *
 * 为什么是值对象：本内核只搬运「什么类型、带了什么内容、从哪个 App 来、带没带深链」
 * 的元数据，不直接碰文件系统与平台 API；真实读取由上层端口注入实现，便于纯 JVM 单测，
 * 同输入两次构造结果逐位一致。
 *
 * @param mimeType 分享 MIME 类型（如 text/plain、image/png）；null/空白走缺类型分支。
 * @param text 分享文本；图片场景可为空。
 * @param uri 内容定位串（上层解释为内容 URI / 路径，本层不解析）。
 * @param sourceApp 发起分享的来源 App 名，仅留痕。
 * @param deepLink 附带的深链，落地状态由 [DeepLinkResolver] 判定。
 */
data class ImportEnvelope(
    val mimeType: String?,
    val text: String? = null,
    val uri: String? = null,
    val sourceApp: String? = null,
    val deepLink: String? = null,
) {
    /** 内容是否全空：文本、URI、深链皆空白；空输入兜底分支据此判定，不崩。 */
    fun isContentEmpty(): Boolean =
        text.isNullOrBlank() && uri.isNullOrBlank() && deepLink.isNullOrBlank()

    /** MIME 归一：去空白、小写；空串供路由层判缺类型。 */
    internal fun normalizedMime(): String = mimeType?.trim()?.lowercase().orEmpty()
}
