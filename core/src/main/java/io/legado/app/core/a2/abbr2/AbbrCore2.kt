package io.legado.app.core.a2.abbr2

/**
 * 缩写归一核心件。
 *
 * 口径：点号 / 连字符 / 撇号 / 空格折叠后转小写查表；唯一解直出，多解保留
 * 双解标推定；超长串前缀夹取；空串、非法字符、折叠为空、表外词条判非法。
 * 纯计算，无 IO、无线程、无可变全局。
 */
object AbbrCore2 {

    /** 默认串长阈值；超出后前缀夹取。 */
    const val DEFAULT_MAX_LENGTH: Int = 24

    /**
     * 归一一个缩写串。
     *
     * @param raw 待归一缩写
     * @param maxLength 串长阈值；超出按前缀夹取
     */
    fun normalize(raw: String, maxLength: Int = DEFAULT_MAX_LENGTH): AbbrOut2 {
        if (raw.isBlank()) {
            return AbbrOut2(raw, null, emptyList(), AbbrMark2.INVALID, "空串无可归一")
        }
        if (!raw.all { AbbrRules2.isLegalChar(it) }) {
            return AbbrOut2(raw, null, emptyList(), AbbrMark2.INVALID, "含非法字符")
        }

        var mark = AbbrMark2.PLAIN
        var issue: String? = null
        var work = raw
        if (work.length > maxLength) {
            work = work.substring(0, maxLength)
            mark = AbbrMark2.CLAMPED
            issue = "超长缩写串夹取到 $maxLength 字符"
        }

        val folded = AbbrRules2.fold(work)
        if (folded.isEmpty()) {
            return AbbrOut2(raw, null, emptyList(), AbbrMark2.INVALID, "折叠后为空串")
        }

        val expansions = AbbrRules2.TABLE[folded]
            ?: return AbbrOut2(raw, null, emptyList(), AbbrMark2.INVALID, "表内未收录缩写「$folded」")

        val canonical = expansions.first()
        if (expansions.size > 1 && mark == AbbrMark2.PLAIN) {
            mark = AbbrMark2.ASSUMED
            issue = "歧义缩写，保留双解不取一弃一"
        }
        return AbbrOut2(raw, canonical, expansions, mark, issue)
    }
}
