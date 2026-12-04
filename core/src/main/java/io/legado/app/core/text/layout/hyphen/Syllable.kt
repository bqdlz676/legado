package io.legado.app.core.text.layout.hyphen

/**
 * 音节候选断点：按元音核把拉丁词切成可断位置。
 *
 * 为什么只做元音 / 辅音分组、不上词典：本层不联网、不内置词表，规则只能看到字母分组，
 * 看不到真实音节归属；拿不准的位置宁可不标，词典级断词留给上层后续接词典单。
 *
 * 断点位置 [Breaks.breaks] 中的 [at] 为半开上界：断在 `word[at-1]` 与 `word[at]`
 * 之间，前缀 `word.substring(0, at)`，余下 `word.substring(at)`。
 */
object Syllable {

    /** 提取结果：候选断点表 + 口径标记；值对象不可变。 */
    data class Breaks(
        val breaks: List<Int>,
        val status: Status,
    ) {
        /** 是否没有任何可给断点（空串 / 单音节 / 纯非拉丁片段）。 */
        val isNoBreak: Boolean get() = status == Status.NO_BREAK
    }

    /** 提取口径：[OK] 给出了候选断点；[NO_BREAK] 无断点机会。 */
    enum class Status { OK, NO_BREAK }

    /**
     * 拉丁元音表：基础 a/e/i/o/u/y 之外，并入非 ASCII 拉丁元音（变音、分音、连字），
     * 与基础元音同属一个元音核。
     */
    private val VOWELS = setOf(
        'a', 'e', 'i', 'o', 'u', 'y', 'A', 'E', 'I', 'O', 'U', 'Y',
        'à', 'á', 'â', 'ã', 'ä', 'å', 'À', 'Á', 'Â', 'Ã', 'Ä', 'Å',
        'è', 'é', 'ê', 'ë', 'È', 'É', 'Ê', 'Ë',
        'ì', 'í', 'î', 'ï', 'Ì', 'Í', 'Î', 'Ï',
        'ò', 'ó', 'ô', 'õ', 'ö', 'ø', 'Ò', 'Ó', 'Ô', 'Õ', 'Ö', 'Ø',
        'ù', 'ú', 'û', 'ü', 'Ù', 'Ú', 'Û', 'Ü',
        'ý', 'ÿ', 'Ý', 'æ', 'Æ', 'œ', 'Œ',
    )

    /** 拉丁字母判定：ASCII 与 Latin-1 / 扩展区拉丁字母同类；其余文字（汉字、西里尔、希腊等）不参与切分。 */
    private fun isLatinLetter(c: Char): Boolean =
        c.isLetter() && Character.UnicodeScript.of(c.code) == Character.UnicodeScript.LATIN

    private fun isVowel(c: Char): Boolean = c in VOWELS

    /**
     * 切词：返回候选断点表。
     *
     * 空串、单音节词、纯非拉丁片段返空表并标 [Status.NO_BREAK]；输入夹有非拉丁字符时，
     * 只在连续拉丁字母片段内部给断点，非拉丁字符所在位置不给。
     */
    fun breaks(word: String): Breaks {
        if (word.isEmpty()) return Breaks(emptyList(), Status.NO_BREAK)
        val out = mutableListOf<Int>()
        var i = 0
        val n = word.length
        while (i < n) {
            if (!isLatinLetter(word[i])) {
                i++
                continue
            }
            val start = i
            while (i < n && isLatinLetter(word[i])) i++
            collectFragment(word, start, i, out)
        }
        if (out.isEmpty()) return Breaks(emptyList(), Status.NO_BREAK)
        return Breaks(out, Status.OK)
    }

    /** 在一段连续拉丁字母内按元音核切分；断点写回 [out]（相对原词的绝对位置）。 */
    private fun collectFragment(word: String, start: Int, end: Int, out: MutableList<Int>) {
        val nuclei = mutableListOf<IntRange>()
        var j = start
        while (j < end) {
            if (!isVowel(word[j])) {
                j++
                continue
            }
            val lo = j
            while (j < end && isVowel(word[j])) j++
            nuclei += lo until j
        }
        // 一个核即单音节：首尾辅音不构成核间断点。
        if (nuclei.size <= 1) return
        for (k in 0 until nuclei.size - 1) {
            val clusterLo = nuclei[k].last + 1
            val clusterHi = nuclei[k + 1].first
            out += clusterCut(clusterLo, clusterHi)
        }
    }

    /**
     * 核间辅音簇断点：单辅音归后（断在簇前，辅音起下一音节）；双辅音分属前后（断在中间）；
     * 三辅音以上首辅音归前、余下归后。
     */
    private fun clusterCut(lo: Int, hi: Int): Int {
        val len = hi - lo
        return when {
            len <= 1 -> lo
            len == 2 -> lo + 1
            else -> lo + 1
        }
    }
}
