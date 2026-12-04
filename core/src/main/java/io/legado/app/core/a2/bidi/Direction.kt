package io.legado.app.core.a2.bidi

/**
 * 字符方向五分类。
 *
 * 为什么分这五档：强方向只有 LTR / RTL 两档可独立裁段；数字在 UBA 里属弱方向，自身不带强
 * 方向，显示次序跟随相邻强上下文、两侧无强方向时缺省落左向，故单列 DIGIT 与强方向区分；
 * 中立与标点同为弱中立，切 run 时不独立成强段，再由 Reorder 按邻段裁决。
 */
enum class Direction {

    /** 强左向：拉丁、西里尔、CJK 等从左到右的字母。 */
    LTR,

    /** 强右向：希伯来、阿拉伯等从右到左的字母。 */
    RTL,

    /** 弱中立：空格、换行、制表等空白符；不自带方向，归属靠邻段。 */
    NEUTRAL,

    /** 弱左向数字：不参与强方向切分，随相邻强段落位。 */
    DIGIT,

    /** 弱中立标点：不镜像、不成段，归属靠邻段。 */
    PUNCT,
    ;

    /** 弱中立族：中立与标点在切 run 时不独立成强段，供 Run 整段兜底判断。 */
    val weakNeutral: Boolean
        get() = this == NEUTRAL || this == PUNCT
}

/**
 * 单码点裁决结果：方向分类 + 是否命中未知区间兜底。
 *
 * 为什么保留 assumed 标志而不是只回方向：未知码点先按中立兜底，上层若收集到一批 assumed，
 * 可以回灌字表补录区间；统计件据此计数，避免未知字符被静默当成已确认中立。
 */
data class Classified(
    val direction: Direction,
    val assumed: Boolean,
)

/**
 * 码点方向分类器：闭区间码点表 + 固定判定顺序。
 *
 * 为什么顺序是「数字 → RTL 强字母 → LTR 字母 → 标点 → 空白 → 未知兜底」：阿拉伯-印度数字
 * （0660–06F9）落在阿拉伯字母块内部，若先判 RTL 块会把数字误吞成 RTL 强方向，所以数字必须
 * 最先摘出；标点与空白排在字母之后，避免 ASCII 符号被字母区间误收；未列入任何区间的码点一律
 * 归中立并标 assumed，宁可兜底中立，不猜一个强方向。
 */
object DirectionClassifier {

    /** 数字：ASCII 数字、阿拉伯-印度数字、扩展阿拉伯-印度数字。 */
    private val DIGIT_RANGES = intArrayOf(
        0x0030, 0x0039,
        0x0660, 0x0669,
        0x06F0, 0x06F9,
    )

    /** RTL 强字母块：希伯来、阿拉伯、叙利亚、塔纳、西非书面字母、阿拉伯扩展与展示形式。 */
    private val RTL_RANGES = intArrayOf(
        0x0590, 0x05FF,
        0x0600, 0x06FF,
        0x0700, 0x074F,
        0x0750, 0x077F,
        0x0780, 0x07BF,
        0x07C0, 0x07FF,
        0x08A0, 0x08FF,
        0xFB1D, 0xFB4F,
        0xFB50, 0xFDFF,
        0xFE70, 0xFEFF,
    )

    /** LTR 字母：ASCII 拉丁、拉丁补充与扩展、西里尔、假名、CJK 表意。 */
    private val LTR_RANGES = intArrayOf(
        0x0041, 0x005A,
        0x0061, 0x007A,
        0x00C0, 0x00D6,
        0x00D8, 0x00F6,
        0x00F8, 0x00FF,
        0x0100, 0x024F,
        0x0400, 0x04FF,
        0x1E00, 0x1EFF,
        0x3040, 0x30FF,
        0x3400, 0x4DBF,
        0x4E00, 0x9FFF,
    )

    /** ASCII 与通用标点：归类弱中立标点，不做镜像配对。 */
    private val PUNCT_RANGES = intArrayOf(
        0x0021, 0x002F,
        0x003A, 0x0040,
        0x005B, 0x0060,
        0x007B, 0x007E,
        0x2000, 0x206F,
    )

    /** 已确认的空白符：显式归中立且不标 assumed；其余空白形态未收录则走未知兜底。 */
    private fun isWhitespace(cp: Int): Boolean =
        cp == 0x0020 || cp == 0x0009 || cp == 0x000A || cp == 0x000D

    private fun inRanges(cp: Int, pairs: IntArray): Boolean {
        var k = 0
        while (k < pairs.size) {
            if (cp >= pairs[k] && cp <= pairs[k + 1]) return true
            k += 2
        }
        return false
    }

    /**
     * 裁决单个码点。返回 [Classified]；未知码点归 [Direction.NEUTRAL] 且 [Classified.assumed] 为 true。
     *
     * 为什么数字记弱 LTR 而不是强 LTR：UBA 中欧洲数字 EN、阿拉伯数字 AN 均为弱类型，数字串
     * 内部不镜像、两侧强方向不一致时跟随主方向；本内核沿用这一口径，只把数字从 RTL 字母块里
     * 摘出，不替数字做左右镜像。
     */
    fun classify(cp: Int): Classified = when {
        inRanges(cp, DIGIT_RANGES) -> Classified(Direction.DIGIT, assumed = false)
        inRanges(cp, RTL_RANGES) -> Classified(Direction.RTL, assumed = false)
        inRanges(cp, LTR_RANGES) -> Classified(Direction.LTR, assumed = false)
        inRanges(cp, PUNCT_RANGES) -> Classified(Direction.PUNCT, assumed = false)
        isWhitespace(cp) -> Classified(Direction.NEUTRAL, assumed = false)
        else -> Classified(Direction.NEUTRAL, assumed = true)
    }

    /** 方向速取：只关心强弱落位时免取 assumed 标志。 */
    fun directionOf(cp: Int): Direction = classify(cp).direction
}
