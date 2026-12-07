package io.legado.app.core.host.readingquires

/**
 * 折帖切分模型：把一章按字数与段落切成「折帖」单元。纯 JVM 纯数据，不引用其他 host 包。
 */

/** 章内段落；空串占段落位但不计字数。 */
data class QuiresParagraph(
    val id: String,
    val text: String,
)

/**
 * 一帖（折帖单元）。
 * @property startOffset 章内起始字符偏移（含）；[endOffset] 结束偏移（不含）。
 * @property brokenAcrossPage 本帖末尾是否落在段落中段，需跨页续排。
 */
data class Quire(
    val index: Int,
    val startOffset: Int,
    val endOffset: Int,
    val paragraphCount: Int,
    val charCount: Int,
    val brokenAcrossPage: Boolean,
)

/** 切分快照（不可变，外部只读）。 */
data class QuiresState(
    val quires: List<Quire>,
    val totalChars: Int,
    val droppedParagraphs: Int,
)

/** 事件封闭集合：切分侧发动作，收口规则在 [ReadingquiresHost]。 */
sealed interface QuiresEvent {

    /** 载入一章；[charsPerQuire] 每帖目标字数上限，必须 > 0。 */
    data class LoadChapter(
        val paragraphs: List<QuiresParagraph>,
        val charsPerQuire: Int,
    ) : QuiresEvent

    /** 人工标注某帖在页间断开；index 越界记 INVALID。 */
    data class MarkBreak(val quireIndex: Int) : QuiresEvent

    /** 章节数据缺失，落 Failed。 */
    data class ChapterMissing(val reason: String) : QuiresEvent

    /** 复位：清空帖序列与累计统计。 */
    data object Reset : QuiresEvent
}

/** 收口标记：[PLAIN] 常规；[INVALID] 越界或非正容量；[DEGRADED] 有超长段兜底。 */
enum class QuiresMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 常规；[Degraded] 超长段独立成帖；[Empty] 零段落；[Failed] 数据缺失。 */
sealed interface QuiresStage {
    data object Ready : QuiresStage
    data object Degraded : QuiresStage
    data object Empty : QuiresStage
    data object Failed : QuiresStage
}
