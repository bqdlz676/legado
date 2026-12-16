package io.legado.app.core.text.layout.verse

/** 句读停顿字符：折行只能落在这些字符之后；与避头尾表各自登记，互不引用。 */
internal val CLAUSE_PUNCT = charArrayOf('，', '。', '、', '；', '：', '！', '？')

/** 去标点与空白后的实字数；句长比对只认实字，避免句读标点干扰长短判定。 */
internal fun contentLength(line: String): Int =
    line.count { it !in CLAUSE_PUNCT && !it.isWhitespace() }

/** 行内是否含句读标点。 */
internal fun hasClausePunct(line: String): Boolean = line.any { it in CLAUSE_PUNCT }

/** 诗的齐言句式字数档：四 / 五 / 七言；六言属别支，本层不并入诗。 */
private val POEM_LEN_BANDS = setOf(4, 5, 7)

/** 题的实字上限：超出即不当题，避免把首句长行误判成题。 */
private const val TITLE_MAX_CHARS = 8

/** 长句下限：骈 / 赋判定只看达到此长度的行占比。 */
private const val LONG_LINE_MIN = 8

/** 词的长短句交错下限：最长与最短实字数差 / 最长字长低于此值不算交错。 */
private const val CI_VARIATION = 0.35

/** 骈文对偶下限：相邻等长对占比低于此值不算工整对仗。 */
private const val PIAN_PARALLEL_RATIO = 0.5

/** 赋的弱对偶下限：有相邻等长对即可，宽于骈文。 */
private val FU_PARALLEL_RATIO = 1.0 / 3.0

/**
 * 韵文体裁粗判器：由原始行列表做「行数特征 + 标点特征」判定，不读资产、不联网、
 * 不依赖既有排版包。判定顺序即裁决顺序：诗最硬的指纹是齐言成对，先判；
 * 词需分片空行、句读、交错三证齐备，避免齐言律诗被误认成词；骈严对偶、赋宽对偶。
 */
class VerseClassifier {

    /** 粗判一首韵文；空输入回落无题兜底。纯函数，不改入参。 */
    fun classify(rawLines: List<String>): Verse {
        val trimmed = rawLines.map { it.trim() }
        val blocks = splitByBlank(trimmed)
        if (blocks.isEmpty()) return Verse.plainFallback(null, emptyList())

        // 题：首块单独成行、其后有空行隔开，且短而无句读标点；
        // 不满足「独立成块」时不把首句误吃成题（诗首句往往也是四 / 五 / 七言）。
        val firstBlock = blocks.first()
        val title: String?
        val bodyBlocks: List<List<String>>
        val isTitleBlock = blocks.size > 1 &&
            firstBlock.size == 1 &&
            contentLength(firstBlock.first()) <= TITLE_MAX_CHARS &&
            !hasClausePunct(firstBlock.first())
        if (isTitleBlock) {
            title = firstBlock.first()
            bodyBlocks = blocks.drop(1)
        } else {
            title = null
            bodyBlocks = blocks
        }

        val bodyLines = bodyBlocks.flatten()
        if (bodyLines.isEmpty()) return Verse.plainFallback(title, emptyList())

        val kind = judge(bodyLines.map(::contentLength), bodyLines, bodyBlocks.size)
        val stanzas = bodyBlocks.map { VerseStanza(it) }
        return if (kind == VerseKind.UNKNOWN) {
            Verse.plainFallback(title, stanzas)
        } else {
            Verse(kind, title, stanzas)
        }
    }

    /** 特征裁决：各档阈值见件内常量注释；证据不足一律落 [VerseKind.UNKNOWN]。 */
    private fun judge(lens: List<Int>, lines: List<String>, blockCount: Int): VerseKind {
        val n = lens.size
        if (n == 0) return VerseKind.UNKNOWN

        val punctLines = lines.count(::hasClausePunct)
        val equalAdjacent = lens.zipWithNext().count { (a, b) -> a == b }
        val longRatio = lens.count { it >= LONG_LINE_MIN }.toDouble() / n
        val lenMin = lens.minOrNull() ?: 0
        val lenMax = lens.maxOrNull() ?: 0
        val variation = if (lenMax == 0) 0.0 else (lenMax - lenMin).toDouble() / lenMax

        // 诗：齐言、成对、句长落四 / 五 / 七言档。
        if (n >= 2 &&
            lens.all { it in POEM_LEN_BANDS } &&
            equalAdjacent >= (n - 1) / 2
        ) return VerseKind.POEM

        // 词：分片空行 + 句读标点 + 长短句交错；三证齐备才判。
        if (blockCount >= 2 && punctLines >= 1 && variation >= CI_VARIATION) return VerseKind.CI

        val median = lens.sorted()[n / 2]
        // 骈文：长句为主，相邻两句严格等长对偶。
        if (longRatio >= 0.5 &&
            equalAdjacent >= n * PIAN_PARALLEL_RATIO &&
            median >= LONG_LINE_MIN
        ) return VerseKind.PIAN

        // 赋：长句铺陈，对偶宽于骈文，只要求存在相邻等长对。
        if (longRatio >= 0.5 && equalAdjacent >= n * FU_PARALLEL_RATIO) return VerseKind.FU

        return VerseKind.UNKNOWN
    }

    /** 按空行把原始行切成片；纯空行不产生空片。 */
    private fun splitByBlank(lines: List<String>): List<List<String>> {
        val blocks = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        for (line in lines) {
            if (line.isEmpty()) {
                if (current.isNotEmpty()) {
                    blocks += current
                    current = mutableListOf()
                }
            } else {
                current += line
            }
        }
        if (current.isNotEmpty()) blocks += current
        return blocks
    }
}
