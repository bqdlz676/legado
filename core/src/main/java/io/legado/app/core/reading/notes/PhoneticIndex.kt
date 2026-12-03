package io.legado.app.core.reading.notes

/** 读音标注体例：反切 / 拼音（含拉丁转写、直音）/ 原始串无法归类。 */
enum class PhoneticScheme {
    /** 反切：上下字相切，注文以「切」收尾。 */
    FANQIE,

    /** 拼音 / 拉丁转写：含拉丁字母的读音标注。 */
    PINYIN,

    /** 原始串：既非反切也不含拉丁字母（假名、直音符号等），原样保留不猜读。 */
    RAW,
}

/** 一条音注反查记录：字 → 读音 + 体例 + 注家（出注本）溯源。 */
data class Phonetic(
    val char: String,
    val reading: String,
    val scheme: PhoneticScheme,
    val source: String,
    val noteId: String,
)

/**
 * 音注专用反查表：`字 → 反切/拼音/声调来源`。同一字多读音按注家（[Phonetic.source]）分组；
 * 同注家内按读音、noteId 凝固顺序，保证渲染可复现。
 */
class PhoneticIndex private constructor(
    private val byChar: Map<String, List<Phonetic>>,
) {
    /** 某字全部读音；无字返空表（不返 null）。 */
    fun reverse(char: String): List<Phonetic> = byChar[char].orEmpty()

    /** 某字读音按注家分组：source → 读音清单；无字返空表。 */
    fun bySource(char: String): Map<String, List<Phonetic>> =
        reverse(char).groupBy { it.source }

    companion object {
        /** 从全量锚点筛 [NoteKind.PHONETIC] 建表；非音注条目不进入。 */
        fun from(anchors: List<NoteAnchor>): PhoneticIndex {
            val grouped = LinkedHashMap<String, MutableList<Phonetic>>()
            anchors.filter { it.kind == NoteKind.PHONETIC }.forEach { a ->
                val ph = Phonetic(
                    char = a.lemma,
                    reading = a.text,
                    scheme = schemeOf(a.text),
                    source = a.book,
                    noteId = a.noteId,
                )
                grouped.getOrPut(ph.char) { mutableListOf() }.add(ph)
            }
            grouped.values.forEach { list ->
                list.sortWith(compareBy({ it.source }, { it.reading }, { it.noteId }))
            }
            return PhoneticIndex(grouped)
        }

        /** 拉丁字母：拼音 / 转写识别用；汉字假名不计入。 */
        private val latinLetter = Regex("[A-Za-z]")

        /** 体例识别：以「切」收尾判反切；含拉丁字母判拼音；余归原始串。 */
        private fun schemeOf(reading: String): PhoneticScheme = when {
            reading.endsWith("切") -> PhoneticScheme.FANQIE
            latinLetter.containsMatchIn(reading) -> PhoneticScheme.PINYIN
            else -> PhoneticScheme.RAW
        }
    }
}
