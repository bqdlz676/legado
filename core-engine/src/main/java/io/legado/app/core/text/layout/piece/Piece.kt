package io.legado.app.core.text.layout.piece

/**
 * 散篇种类：序、跋、题跋识语、书札、其他。
 *
 * 〔口径〕种类只决定散篇在起排 / 居中 / 落款裁决里归哪一档；篇内字句与断行由上层
 * 排版引擎负责，本层不读正文、不画版心。
 */
enum class PieceKind {

    /** PREFACE：正文前的序、叙、引言。 */
    PREFACE,

    /** POSTSCRIPT：正文后的跋、后记。 */
    POSTSCRIPT,

    /** COLOPHON：卷末题跋、识语、题记一类短跋尾。 */
    COLOPHON,

    /** LETTER：附卷书札、尺牍、手札。 */
    LETTER,

    /** OTHER：未识别种类的兜底档。 */
    OTHER;

    companion object {

        /**
         * 种类解析回执。
         *
         * @property kind 实际采用种类；未识别回落 [OTHER]。
         * @property invalid 种类名未识别，触发了回落。
         * @property assumed 种类按 [OTHER] 假设采用。
         */
        data class KindResolution(
            val kind: PieceKind,
            val invalid: Boolean,
            val assumed: Boolean,
        )

        /**
         * 按名字解析种类；未知 / 空名判 [KindResolution.invalid] 回落 [OTHER] 标 [KindResolution.assumed]。
         *
         * 为什么回落而不是抛错：古籍前置名混写「序 / 跋 / 识语 / 书」，解析层宁可归到
         * 兜底档并留痕，也不让一篇散篇整体掉出起排判定。
         *
         * @param name 种类名（不区分大小写）；null / 空白按未知处理。
         */
        fun parse(name: String?): KindResolution {
            val key = name?.trim()?.lowercase() ?: ""
            val resolved = when (key) {
                "preface", "foreword", "xu", "序", "序言", "叙", "引言" -> PREFACE
                "postscript", "afterword", "ba", "跋", "后记", "跋尾" -> POSTSCRIPT
                "colophon", "tiba", "题跋", "识语", "题记", "跋语" -> COLOPHON
                "letter", "epistle", "shuzha", "书札", "尺牍", "手札" -> LETTER
                "other", "misc", "杂篇" -> OTHER
                else -> null
            }
            if (resolved == null) {
                return KindResolution(kind = OTHER, invalid = true, assumed = true)
            }
            return KindResolution(kind = resolved, invalid = false, assumed = false)
        }
    }
}

/**
 * 散篇：题跋、序、后记这一类独立短文。
 *
 * 〔口径〕本件只是不可变纯数据；起排、居中、落款裁决分别归 [Start] / [Center] /
 * [Signature]。lineCount ≤0 的篇判 [invalid] 跳过——无行的篇不进起排判定；
 * 题为空只标 [untitled]，无题不等于无篇，仍参与起排。
 *
 * @property pieceId 篇标识；空串由上层补号，本层不改写。
 * @property kind 实际采用种类；未知回落 [PieceKind.OTHER]。
 * @property lineCount 篇内行数；≤0 判 [invalid]，不进起排 / 居中 / 落款判定。
 * @property hasSignature 篇末是否带落款。
 * @property title 篇题；空白标 [untitled]。
 * @property invalid 入参非法（种类未知或行数非正）。
 * @property assumed 种类未识别、按 [PieceKind.OTHER] 假设采用。
 * @property untitled 篇题为空。
 */
data class Piece(
    val pieceId: String,
    val kind: PieceKind,
    val lineCount: Int,
    val hasSignature: Boolean,
    val title: String,
    val invalid: Boolean,
    val assumed: Boolean,
    val untitled: Boolean,
) {

    companion object {

        /**
         * 由申请值拼散篇：先解析种类，再判行数与题空留痕。
         *
         * @param pieceId 篇标识。
         * @param kindName 种类名；未知归 [PieceKind.OTHER] 标 [Piece.assumed]。
         * @param lineCount 篇内行数；≤0 标 [Piece.invalid]。
         * @param hasSignature 篇末是否带落款。
         * @param title 篇题；空白标 [Piece.untitled]。
         */
        fun of(
            pieceId: String,
            kindName: String?,
            lineCount: Int,
            hasSignature: Boolean,
            title: String,
        ): Piece {
            val resolution = PieceKind.parse(kindName)
            val lineInvalid = lineCount <= 0
            val normalizedTitle = title.trim()
            return Piece(
                pieceId = pieceId,
                kind = resolution.kind,
                lineCount = lineCount,
                hasSignature = hasSignature,
                title = normalizedTitle,
                invalid = resolution.invalid || lineInvalid,
                assumed = resolution.assumed,
                untitled = normalizedTitle.isEmpty(),
            )
        }
    }
}
