package io.legado.app.core.text.layout.verse

/**
 * 韵文体裁粗判结果。
 *
 * 为什么只能粗判：入库底本多为 TXT / 扫描转写，不带词牌、韵部、体裁标注，本层拿不到
 * 人工分类信息，只能凭行数长短、句长整齐度与标点停顿猜；猜错的版式代价与回落口径
 * 见交付报告「二阶三阶影响」，[UNKNOWN] 一律回落普通正文排版路径。
 */
enum class VerseKind {
    /** 诗：四 / 五 / 七言，句长整齐，两句成对。 */
    POEM,

    /** 词：长短句交错，依词牌分片，片间空一行。 */
    CI,

    /** 赋：长句铺陈，对偶宽于骈文，排比连缀。 */
    FU,

    /** 骈文：长句，相邻两句严格字数对仗。 */
    PIAN,

    /** 特征不足：回落普通正文排版，不走韵文版式。 */
    UNKNOWN,
}

/** 片段角色：题 / 正文 / 注。居中、小字缩进等视觉口径归渲染层，本件只打标。 */
enum class VerseRole {
    TITLE,
    BODY,
    NOTE,
}

/**
 * 片 / 阕：词的上下片、诗的一韵一节，按原文空行或章法切分。
 *
 * @property lines 片内原始行，未做折行；折行归 [VerseLayout]，分页归 [VersePager]。
 * @property stanzaSplit 片高超页高、被迫跨页后由分页器置位；正常整片落页为 false。
 */
data class VerseStanza(
    val lines: List<String>,
    var stanzaSplit: Boolean = false,
)

/**
 * 一首韵文：题、正文分片、注。纯数据，不绑排版结果。
 *
 * @property kind 粗判体裁；[VerseKind.UNKNOWN] 时 [fallbackToPlain] 为 true。
 * @property title 题；底本无题时为 null。
 * @property stanzas 正文片 / 阕，序与原文一致。
 * @property notes 注行（题下注、篇末注），不参与分片。
 * @property fallbackToPlain 特征不足、回落普通正文排版路径的标记。
 */
data class Verse(
    val kind: VerseKind,
    val title: String?,
    val stanzas: List<VerseStanza>,
    val notes: List<String> = emptyList(),
    val fallbackToPlain: Boolean = false,
) {
    /** 正文总行数（跨片累加）；不含题与注。 */
    val bodyLineCount: Int get() = stanzas.sumOf { it.lines.size }

    /** 片数；无正文为 0。 */
    val stanzaCount: Int get() = stanzas.size

    companion object {
        /**
         * 回落普通正文的兜底模型：正文仍按片留存供普通正文路径流动，只是版式不走韵文；
         * 统计层据此计「回落普通正文的条数」，不空抛内容。
         */
        fun plainFallback(title: String?, stanzas: List<VerseStanza>, notes: List<String> = emptyList()) =
            Verse(VerseKind.UNKNOWN, title, stanzas, notes, fallbackToPlain = true)
    }
}
