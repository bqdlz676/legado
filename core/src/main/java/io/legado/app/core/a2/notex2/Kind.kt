package io.legado.app.core.a2.notex2

/**
 * 读书笔记四型：摘录 / 想法 / 批注 / 资料。
 *
 * 为什么收口在枚举：上层落库与统计都按型分桶；若型以自由字符串流转，
 * 同一含义会出现「想法 / 心得 / 笔记」多个写法，分桶口径在各页面漂移。
 */
enum class NoteKind {

    /** 摘录：原文片段照录。 */
    EXCERPT,

    /** 想法：读者随感。 */
    IDEA,

    /** 批注：对原文的评注。 */
    ANNOTATION,

    /** 资料：外部引用的背景材料。 */
    REFERENCE;

    companion object {

        /**
         * 原始标签归并到四型；无法归并时归 [EXCERPT] 并标 invalid。
         *
         * 为什么未知型不直接拒收：落库链路不能因为一条脏标签中断整批导入；
         * 兜底成摘录保留内容，invalid 标记留给上层人工校正与统计对账。
         */
        fun parse(label: String?): ParsedKind {
            val raw = label?.trim().orEmpty()
            return when (raw) {
                "摘录", "excerpt", "EXCERPT" -> ParsedKind(EXCERPT, invalid = false)
                "想法", "idea", "IDEA" -> ParsedKind(IDEA, invalid = false)
                "批注", "annotation", "ANNOTATION" -> ParsedKind(ANNOTATION, invalid = false)
                "资料", "reference", "REFERENCE" -> ParsedKind(REFERENCE, invalid = false)
                else -> ParsedKind(EXCERPT, invalid = true)
            }
        }
    }
}

/**
 * 归并后的型 + 未知兜底标记。
 *
 * @param kind 归并结果；未知标签归 [NoteKind.EXCERPT]
 * @param invalid 原始标签不在四型词表内；落库前须人工校正
 */
data class ParsedKind(
    val kind: NoteKind,
    val invalid: Boolean,
)

/**
 * 一条读书笔记：型 + 正文。
 *
 * @param kind 笔记型（归并后）
 * @param content 正文原文；空白视为无正文
 * @param emptyContent 正文为空白；拒绝落库
 * @param invalid 型为未知兜底；脏数据不进画像
 */
data class Note(
    val kind: NoteKind,
    val content: String,
    val emptyContent: Boolean,
    val invalid: Boolean,
) {

    /** 可落库条件：有正文且型可识别；两条任一不满足都不进持久化层。 */
    val canPersist: Boolean get() = !emptyContent && !invalid

    companion object {

        /**
         * 由原始标签与正文构造笔记。
         *
         * 空白正文统一判 emptyContent；型走 [NoteKind.parse] 兜底归并，
         * 两层判定互不覆盖——正文缺失与型缺失分别计数，便于定位脏数据来源。
         */
        fun of(rawKind: String?, content: String?): Note {
            val body = content?.trim().orEmpty()
            val parsed = NoteKind.parse(rawKind)
            return Note(
                kind = parsed.kind,
                content = body,
                emptyContent = body.isEmpty(),
                invalid = parsed.invalid,
            )
        }
    }
}
