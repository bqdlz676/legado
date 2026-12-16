package io.legado.app.core.text.layout.wordcount

/**
 * 小注种类：双行夹注按半字折算，独立小注不折算。
 */
enum class NoteKind {

    /** 双行小注：夹在正文两行之间，排版占半行，字数按半字折算。 */
    INLINE,

    /** 独立小注：自成段落 / 整块，字数不折算。 */
    BLOCK,
}

/**
 * 小注折算结果。
 *
 * @property count 折算后计入阅读量的字数；越界输入回 0。
 * @property assumed 种类未识别，按 [NoteKind.BLOCK] 兜底时标真。
 * @property clamped 原始字数为负，钳到 0 时标真。
 * @property invalid 输入不合法（负字数或未知种类口径）时标真，坏数据不顶翻上层汇总。
 */
data class NoteResult(
    val count: Int,
    val assumed: Boolean,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 小注字数折算：双行注 ceil(字数 / 2)，独立注原值；未知种类归 BLOCK 标 assumed，
 * 负字数判 invalid、返 0 标 clamped。
 */
object Note {

    /**
     * 解析种类标签；空串 / 无法识别的标签归 [NoteKind.BLOCK] 并标 assumed，
     * 不把未知注型按双行注打折，避免阅读量被低估。
     */
    fun parseKind(raw: String?): Pair<NoteKind, Boolean> = when (raw?.trim()?.uppercase()) {
        "INLINE" -> NoteKind.INLINE to false
        "BLOCK" -> NoteKind.BLOCK to false
        else -> NoteKind.BLOCK to true
    }

    /** 按已确认种类折算；[assumed] 由解析层传入，标记种类是否为兜底推断。 */
    fun note(charCount: Int, kind: NoteKind, assumed: Boolean = false): NoteResult {
        if (charCount < 0) {
            return NoteResult(count = 0, assumed = assumed, clamped = true, invalid = true)
        }
        val adjusted = when (kind) {
            // 半字折算向上取整：(n + 1) / 2，n 为奇数时余数那半字仍占半个版面，进 1。
            NoteKind.INLINE -> (charCount + 1) / 2
            NoteKind.BLOCK -> charCount
        }
        return NoteResult(count = adjusted, assumed = assumed, clamped = false, invalid = false)
    }

    /** 接受原始种类标签的入口：先解析兜底，再折算。 */
    fun note(charCount: Int, rawKind: String?): NoteResult {
        val (kind, assumed) = parseKind(rawKind)
        return note(charCount, kind, assumed)
    }
}
