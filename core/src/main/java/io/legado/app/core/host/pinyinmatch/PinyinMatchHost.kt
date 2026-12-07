package io.legado.app.core.host.pinyinmatch

/**
 * 检索匹配 Host：索引串 + 用户输入（可含空格分词）-> 命中与否、命中位置、连续匹配长度。
 * 规则：
 * - 查询按空白字符切分为若干词元（字符遍历，不用正则），词元拼接为待匹配串；
 * - ASCII 字母按大小写不敏感比较；汉字与数字按原码位比较；
 * - 命中取首个连续匹配起点；未命中 position = -1、matchLength = 0；
 * - 纯 JVM，不引第三方库，不取系统时间。
 */
class PinyinMatchHost {

    /**
     * 执行匹配。
     * @param index  索引串（由索引层产出）
     * @param query  用户原始输入，可含空格分词
     * @param nowMs  调用时刻毫秒戳，由外层传入
     */
    fun match(index: String, query: String, nowMs: Long): PinyinMatchState {
        if (index.isBlank()) {
            return PinyinMatchState.Empty(reason = "索引串为空白", nowMs = nowMs)
        }
        if (query.isBlank()) {
            return PinyinMatchState.Empty(reason = "查询串为空白", nowMs = nowMs)
        }
        val tokens = tokenize(query)
        if (tokens.isEmpty()) {
            return PinyinMatchState.Empty(reason = "查询分词为空", nowMs = nowMs)
        }
        val collapsed = hasCollapsedWhitespace(query)
        val needle = joinTokens(tokens)
        val hay = upperAscii(index)
        val upNeedle = upperAscii(needle)
        val position = indexOf(hay, upNeedle)
        return if (collapsed) {
            PinyinMatchState.Degraded(
                index = index,
                query = query,
                note = "连续或首尾空白已折叠，按 ${tokens.size} 个词元匹配",
                tokenCount = tokens.size,
                nowMs = nowMs
            )
        } else if (position >= 0) {
            PinyinMatchState.Ready(
                index = index,
                query = query,
                hit = true,
                position = position,
                matchLength = upNeedle.length,
                tokenCount = tokens.size,
                nowMs = nowMs
            )
        } else {
            PinyinMatchState.Ready(
                index = index,
                query = query,
                hit = false,
                position = -1,
                matchLength = 0,
                tokenCount = tokens.size,
                nowMs = nowMs
            )
        }
    }

    /** 按空白字符切分词元；空白定义为空格、制表符、换行、回车（字符遍历判定） */
    private fun tokenize(raw: String): List<String> {
        val tokens = mutableListOf<String>()
        val buf = StringBuilder()
        raw.forEach { c ->
            if (isWhitespace(c)) {
                if (buf.isNotEmpty()) {
                    tokens.add(buf.toString())
                    buf.clear()
                }
            } else {
                buf.append(c)
            }
        }
        if (buf.isNotEmpty()) tokens.add(buf.toString())
        return tokens
    }

    /** 拼接词元：分词后仅用于连续匹配，词元间不再补空格 */
    private fun joinTokens(tokens: List<String>): String {
        val out = StringBuilder()
        tokens.forEach { out.append(it) }
        return out.toString()
    }

    /** 检测首尾或连续空白（折叠标记），仅统计空白排布，不改动原串 */
    private fun hasCollapsedWhitespace(raw: String): Boolean {
        if (raw.isEmpty()) return false
        if (isWhitespace(raw[0]) || isWhitespace(raw[raw.length - 1])) return true
        var prevBlank = false
        raw.forEach { c ->
            val blank = isWhitespace(c)
            if (blank && prevBlank) return true
            prevBlank = blank
        }
        return false
    }

    private fun isWhitespace(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\r'

    /** 仅大写化 ASCII 字母；其余字符保持原码位 */
    private fun upperAscii(s: String): String {
        val out = StringBuilder(s.length)
        s.forEach { c ->
            out.append(if (c in 'a'..'z') c - 32 else c)
        }
        return out.toString()
    }

    /** 手工子串查找：返回首个命中起点，未命中返回 -1 */
    private fun indexOf(hay: String, needle: String): Int {
        if (needle.isEmpty()) return 0
        if (needle.length > hay.length) return -1
        val last = hay.length - needle.length
        var i = 0
        while (i <= last) {
            var j = 0
            while (j < needle.length && hay[i + j] == needle[j]) {
                j += 1
            }
            if (j == needle.length) return i
            i += 1
        }
        return -1
    }
}
