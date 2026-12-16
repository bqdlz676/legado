package io.legado.app.ui.main.bookshelf.annot

/**
 * 批注集四章纯模型（不依赖 android，可在 JVM 单测直接验收）。
 *
 * 规格（落文-原文-03-阅读进度云同步 §输出格式）：竖排 PDF，封面书名 + 阅读起止日期 +
 * 「落文 · 阅读笔记」；分四章 字词 | 典故 | 人物 | 批注；正文竖排，字义横排小字注在旁侧。
 */

/** 字词条：[token] 为字头，[source] 为出处（书名/章节）。 */
data class AnnotationSetTerm(
    val token: String,
    val source: String,
)

/** 典故条：[word] 词形，[meaning] 释义，[source] 出处。基线无已点典故持久化源时落空集合，不造假。 */
data class AnnotationSetAllusion(
    val word: String,
    val meaning: String,
    val source: String,
)

/** 人物条：[name] 称呼，[identity] 身份，[chapter] 首见章节。 */
data class AnnotationSetPerson(
    val name: String,
    val identity: String,
    val chapter: String,
)

/** 批注条：[kind] 小类（划线/书签/心得），[chapterName] 章节，[text] 原文，[note] 附言。 */
data class AnnotationSetNote(
    val kind: String,
    val chapterName: String,
    val text: String,
    val note: String,
)

/** 收集侧传入的生字本原始记录（纯数据，不引用 NotebookStore 的 android 上下文，便于 JVM 验收）。 */
data class NotebookEntryInput(
    val token: String,
    val bookName: String,
    val chapterTitle: String,
    val timestamp: Long,
)

/** 批注集台账：四章条目 + 封面字段；纯数据，排序/去重由伴生纯函数承担。 */
data class AnnotationSetData(
    val bookName: String,
    val startDate: String,
    val endDate: String,
    val terms: List<AnnotationSetTerm>,
    val allusions: List<AnnotationSetAllusion>,
    val persons: List<AnnotationSetPerson>,
    val notes: List<AnnotationSetNote>,
) {

    /** 四章全空才视为空集；任一章有条目即可出件。 */
    val isEmpty: Boolean
        get() = terms.isEmpty() && allusions.isEmpty() && persons.isEmpty() && notes.isEmpty()

    /** 按章序号判断空章（0 字词 / 1 典故 / 2 人物 / 3 批注），空章由 PDF 层落空态兜底行。 */
    fun chapterEmpty(index: Int): Boolean = when (index) {
        0 -> terms.isEmpty()
        1 -> allusions.isEmpty()
        2 -> persons.isEmpty()
        else -> notes.isEmpty()
    }

    companion object {
        /** 四章标题，顺序即规格给定 字词 | 典故 | 人物 | 批注。 */
        val chapterTitles: List<String> = listOf("字词", "典故", "人物", "批注")

        /** 空章兜底行：无收录时落规格空态，不伪造条目。 */
        const val EMPTY_CHAPTER_LABEL: String = "本卷暂无收录"

        /** 封面落款固定文案。 */
        const val COVER_FOOTER: String = "落文 · 阅读笔记"

        /**
         * 字词收集：按本书书名过滤，同词去重保留首次出现；出处拼「书名/章节」。
         * 纯函数：输入顺序即首次出现顺序，不按时间戳重排；空词条跳过，不造空条目。
         */
        fun collectTerms(entries: List<NotebookEntryInput>, bookName: String): List<AnnotationSetTerm> {
            val target = bookName.trim()
            val seen = HashSet<String>()
            val out = ArrayList<AnnotationSetTerm>()
            entries.forEach { e ->
                val token = e.token.trim()
                if (token.isEmpty()) return@forEach
                if (e.bookName.trim() != target) return@forEach
                if (!seen.add(token)) return@forEach
                val source = listOf(e.bookName.trim(), e.chapterTitle.trim())
                    .filter { it.isNotEmpty() }
                    .joinToString("/")
                out.add(AnnotationSetTerm(token, source))
            }
            return out
        }

        /** 文件名：落文笔记_书名_日期.pdf；日期由调用侧按紧凑格式给入（如 20260122）。 */
        fun fileName(bookName: String, date: String): String {
            val clean = sanitize(bookName)
            val day = date.trim().ifBlank { "未署日期" }
            return "落文笔记_${clean}_${day}.pdf"
        }

        /** 文件名清洗：非法文件名字符压成下划线（保留原字位置，避免两书名清洗后撞名），空白同样压成下划线，空名回落书卷名。 */
        fun sanitize(name: String): String {
            val cleaned = name.trim()
                .replace("[/\\:*?\"<>|]".toRegex(), "_")
                .replace("\\s+".toRegex(), "_")
                .take(60)
            return cleaned.ifBlank { "未命名书卷" }
        }
    }
}
