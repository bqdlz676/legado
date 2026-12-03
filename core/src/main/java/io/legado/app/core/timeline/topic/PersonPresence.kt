package io.legado.app.core.timeline.topic

/**
 * 章回人物出场表：四大名著回目级人物出场归一与检索。
 *
 * 职责边界：本件只回答「某人在哪几回出场 / 某回有哪些人物」；人物同名异地消歧、
 * 人物卡生卒归人物层。本件纯 JVM：不读盘、不联网、不取时钟随机，文本由构造缝注入。
 *
 * 口径回源：`assets/people/person_events.json` 的 `books` 数组；三国 / 水浒 / 西游 /
 * 红楼四块结构不一——三国无 `canonical` 键，水浒 / 西游 / 红楼带 `canonical`；
 * 西游存在 `surface`（词面）与 `canonical`（归一人）不一致。本件在装载期做一次归一：
 * 身份键取 canonical → surface → personId 兜底，匹配同时认 canonical / surface /
 * aliasOf / personId 四个槽位。
 *
 * 〔缺考口径〕人物名 / 回目缺考的事件行进坏行留痕，不进索引；查不到返空表 / null，
 * 不抛异常。回目边界 0 与超出总回目（如 121）一律返空表。
 */
class PersonPresence private constructor(
    /** 书名（资产原串）→ 回目索引；键保资产原始顺序。 */
    private val books: Map<String, BookIndex>,
) {

    /** 已登记书名清单；供接线层 / 测试对账。 */
    val bookKeys: List<String> get() = books.keys.toList()

    /**
     * 人物在某书的出场回目区间；查不到返 null，不造空区间。
     *
     * @param person 人物名（认 canonical / surface / aliasOf / personId 任一槽位）
     * @param book 书名（原串精确匹配优先，回落互相包含的子串匹配）
     */
    fun presenceOf(person: String, book: String): ChapterSpan? {
        val index = resolveBook(book) ?: return null
        val chapters = index.personChapters[person].orEmpty()
        if (chapters.isEmpty()) return null
        return ChapterSpan(
            book = resolveBookKey(book) ?: book,
            person = person,
            firstChapter = chapters.minOrNull() ?: 0,
            lastChapter = chapters.maxOrNull() ?: 0,
        )
    }

    /**
     * 某一回目出场的人物名（去重升序）；回目越界返空表，不崩。
     *
     * @param book 书名（匹配口径同 [presenceOf]）
     * @param chapter 回目序号；<1 或 > 总回目返空表
     */
    fun personsIn(book: String, chapter: Int): List<String> {
        val index = resolveBook(book) ?: return emptyList()
        if (chapter < 1 || chapter > index.maxChapter) return emptyList()
        return index.byChapter[chapter].orEmpty().sorted().distinct()
    }

    /** 书名解析：原串精确优先；回落任一方向包含匹配；都不中返 null。 */
    private fun resolveBook(book: String): BookIndex? =
        books[book] ?: books.entries.firstOrNull { (key, _) ->
            key.contains(book) || book.contains(key)
        }?.value

    /** 取命中的资产原串键；未命中返回 null。 */
    private fun resolveBookKey(book: String): String? =
        books.keys.firstOrNull { it == book }
            ?: books.keys.firstOrNull { it.contains(book) || book.contains(it) }

    companion object {

        /** 文本装配入口：person_events.json 文本注入；null / 空白按空表降级。 */
        fun fromText(personEvents: String?): PersonPresence {
            val root = JsonMini.parse(personEvents)
            val out = LinkedHashMap<String, BookIndex>()
            JsonMini.arr(JsonMini.obj(root)["books"]).forEach { block ->
                val b = JsonMini.obj(block)
                val bookName = JsonMini.str(b["book"]) ?: return@forEach
                val byChapter = LinkedHashMap<Int, MutableSet<String>>()
                val personChapters = LinkedHashMap<String, MutableList<Int>>()
                var maxChapter = 0
                JsonMini.arr(b["events"]).forEach { event ->
                    val e = JsonMini.obj(event)
                    val chapter = JsonMini.num(e["chapter"]).asChapter()
                    val identity = pickIdentity(e) ?: return@forEach
                    if (chapter == null) return@forEach
                    maxChapter = maxOf(maxChapter, chapter)
                    byChapter.getOrPut(chapter) { mutableSetOf() }.add(identity)
                    personChapters.getOrPut(identity) { mutableListOf() }.add(chapter)
                    // 别名槽位同样挂到身份键下，保证按别名也能查到回目区间。
                    listOf(JsonMini.str(e["surface"]), JsonMini.str(e["aliasOf"]), JsonMini.str(e["personId"]))
                        .forEach { slot ->
                            if (slot != null) personChapters.getOrPut(slot) { mutableListOf() }.add(chapter)
                        }
                }
                out[bookName] = BookIndex(
                    byChapter = byChapter.mapValues { it.value.toSet() },
                    personChapters = personChapters.mapValues { it.value.sorted().distinct() },
                    maxChapter = maxChapter,
                )
            }
            return PersonPresence(out)
        }

        /** 身份键兜底序：canonical 正名 > surface 词面 > personId；全缺考返 null。 */
        private fun pickIdentity(event: Map<String, Any?>): String? =
            JsonMini.str(event["canonical"])
                ?: JsonMini.str(event["surface"])
                ?: JsonMini.str(event["personId"])

        /** 回目序号收口：非数值返 null；不做越界校正，越界查询由检索层拦。 */
        private fun Double?.asChapter(): Int? = this?.toInt()
    }
}

/**
 * 某书某人物的出场回目区间（不可变纯数据）。
 *
 * @param book 书名（资产原串）
 * @param person 查询用人物名
 * @param firstChapter 首次出场回目（含）
 * @param lastChapter 末次出场回目（含）
 */
data class ChapterSpan(
    val book: String,
    val person: String,
    val firstChapter: Int,
    val lastChapter: Int,
)

/** 单书回目索引：回目 → 人物名集；人物 → 出场回目列表；总回目上界。 */
private data class BookIndex(
    val byChapter: Map<Int, Set<String>>,
    val personChapters: Map<String, List<Int>>,
    val maxChapter: Int,
)
