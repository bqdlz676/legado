package io.legado.app.core.sessionrestore.state

// 手工字符串编解码：不引入 json/nio，字段用 ';' 分隔、'=' 分隔键值，保证纯 JVM 可读写
object SessionCodec {

    private const val SEP = ';'  // 字段分隔符；固定六个字段，数量不符即判脏数据
    private const val KV = '='   // 键值分隔符；取首个 '=' 切分，避免值内出现 '=' 时误切

    // 编码：按固定顺序拼接六个字段，格式 bookId=..;chapter=..;offset=..;page=..;at=..;dev=..
    fun encode(s: ReadingSession): String {
        return "bookId=${s.bookId}" + SEP +
            "chapter=${s.chapterIndex}" + SEP +
            "offset=${s.offsetInChapter}" + SEP +
            "page=${s.pageIndex}" + SEP +
            "at=${s.updatedAtMs}" + SEP +
            "dev=${s.deviceTag}"
    }

    // 解码：缺任意字段、字段数不符、数字非法（非整数/非长整数）均回 null，避免脏快照喂进恢复流程
    fun decode(raw: String): ReadingSession? {
        val fields = raw.split(SEP)
        if (fields.size != 6) return null
        val map = HashMap<String, String>()
        for (field in fields) {
            val idx = field.indexOf(KV)
            if (idx <= 0) return null  // 缺键或键为空，判非法
            map[field.substring(0, idx)] = field.substring(idx + 1)
        }
        val bookId = map["bookId"] ?: return null
        val chapter = toInt(map["chapter"]) ?: return null
        val offset = toInt(map["offset"]) ?: return null
        val page = toInt(map["page"]) ?: return null
        val at = toLong(map["at"]) ?: return null
        val dev = map["dev"] ?: return null
        return ReadingSession(bookId, chapter, offset, page, at, dev)
    }

    // 整数解析：解析失败回 null 而非抛异常，保证脏输入被解码侧统一拦截
    private fun toInt(v: String?): Int? {
        if (v == null) return null
        return try {
            v.toInt()
        } catch (e: NumberFormatException) {
            null
        }
    }

    // 长整数解析：时间戳为 Long，单独走 toLong，避免 Int 溢出被误判合法
    private fun toLong(v: String?): Long? {
        if (v == null) return null
        return try {
            v.toLong()
        } catch (e: NumberFormatException) {
            null
        }
    }
}
