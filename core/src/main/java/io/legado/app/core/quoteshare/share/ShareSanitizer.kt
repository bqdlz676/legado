package io.legado.app.core.quoteshare.share

/**
 * 分享文本清洗：去控制字符与首尾空白，连续空行压成单空行。
 * 不改动可见文字，仅规整不可见字符与排版空白。
 */
object ShareSanitizer {

    fun sanitize(raw: String): String {
        val cleaned = StringBuilder(raw.length)
        for (ch in raw) {
            // 剔除 C0/C1 控制字符；换行/制表保留，供后续空行规整使用。
            if (isControl(ch)) continue
            cleaned.append(ch)
        }
        // 连续空行（两个及以上换行）压成单空行；先按行折叠再统一去首尾空白。
        val lines = cleaned.toString().split('\n')
        val folded = ArrayList<String>()
        var blankRun = 0
        for (line in lines) {
            if (line.isBlank()) {
                blankRun++
                if (blankRun == 1) folded.add("")
            } else {
                blankRun = 0
                folded.add(line.trimEnd())
            }
        }
        return folded.joinToString("\n").trim()
    }

    /** 控制字符判定：ASCII 0x00-0x1F 与 0x7F-0x9F；换行/制表/回车不在剔除之列。 */
    private fun isControl(ch: Char): Boolean {
        val code = ch.code
        if (code == '\n'.code || code == '\t'.code || code == '\r'.code) return false
        return code in 0x00..0x1F || code in 0x7F..0x9F
    }
}
