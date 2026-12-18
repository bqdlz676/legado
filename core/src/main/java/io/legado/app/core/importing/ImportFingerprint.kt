package io.legado.app.core.importing

/**
 * 内容指纹：FNV-1a 32 位手工实现，纯 JVM 不引 java.security。
 *
 * 为什么手算摘要：去重只比对不可变快照，不必把整段正文带进判重结果；
 * 同一段内容两次摘要必须一致，空内容给空串供上层识别。口径与 core/imports/dup 一致。
 */
internal object ImportFingerprint {

    fun of(kind: ImportKind, text: String?, uri: String?): String {
        val payload = buildString {
            append(kind.name)
            append('|')
            append(text?.trim().orEmpty())
            append('|')
            append(uri?.trim().orEmpty())
        }
        if (payload.isBlank()) return ""
        var hash: Long = 2166136261L // FNV offset basis
        for (ch in payload) {
            hash = hash xor ch.code.toLong()
            hash = (hash * 16777615L) and 0xFFFFFFFFL // FNV prime，截断到 32 位
        }
        return hash.toString(16)
    }
}
