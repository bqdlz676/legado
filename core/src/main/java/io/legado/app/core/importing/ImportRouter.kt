package io.legado.app.core.importing

/**
 * 类型归一路由器（纯 JVM 纯函数，不读平台 API、不抛异常）。
 *
 * 口径：
 * 1. 内容全空 → [ImportKind.EMPTY]，空输入兜底，不进落库管道；
 * 2. MIME 缺失 → [ImportKind.UNSUPPORTED]，缺类型给可行动提示；
 * 3. text/plain → [ImportKind.TEXT] 落库路径；
 * 4. image/* → [ImportKind.IMAGE] 书封/OCR 路径；
 * 5. 其余类型 → [ImportKind.UNSUPPORTED]，格式不支持给可行动提示与替代方案。
 */
object ImportRouter {

    fun classify(envelope: ImportEnvelope): ImportRoute {
        if (envelope.isContentEmpty()) {
            return ImportRoute(ImportKind.EMPTY, reason = "分享内容为空，未携带文本、图片链接或深链")
        }
        val mime = envelope.normalizedMime()
        if (mime.isEmpty()) {
            return ImportRoute(ImportKind.UNSUPPORTED, reason = "缺少 MIME 类型，无法判断分享内容")
        }
        return when {
            mime == "text/plain" -> ImportRoute(ImportKind.TEXT)
            mime.startsWith("image/") -> ImportRoute(ImportKind.IMAGE)
            else -> ImportRoute(ImportKind.UNSUPPORTED, reason = "不支持的分享类型：$mime")
        }
    }
}
