package io.legado.app.core.text.layout.justify

/**
 * 字符归类：决定混排间隙落位与两端对齐拉伸候选位；归类由调用方按字符注入，本件不读字体资产。
 */
enum class CharKind {

    /** 汉字（东亚表意字）：可参与字间拉伸，与半角字符间加混排间隙。 */
    HANZI,

    /** 汉字标点（，。；：「」……）：归东亚侧；其尾随空白是允许的拉伸位。 */
    HANZI_PUNCT,

    /** 半角拉丁字母：不参与字间拉伸，与汉字间加混排间隙。 */
    LATIN,

    /** 半角数字：不参与字间拉伸；后随拉丁字母视为数字—单位，中间不加间隙。 */
    DIGIT,

    /** 空白：自带占位宽，混排与拉伸都不再额外加隙。 */
    WHITESPACE,

    /** 其余字符：按不参与拉伸、不加混排间隙的兜底侧处理。 */
    OTHER,
}

/**
 * 行内单个字符槽：原文字符 + 归类；字宽不内建，由 [JustifyInput.widthOf] 现量。
 *
 * 〔为什么不内建字宽〕度量归字体回退链与排版调度层；本内核只做几何分配，换字号 / 换字体
 * 不需要改动本件，注入同一个槽列表即可复算。
 */
data class CharSlot(
    val char: Char,
    val kind: CharKind,
)

/**
 * 行内对齐输入：一行字符、段首 / 段尾标记、可用宽，字宽由调用方注入。
 *
 * 〔纯度口径〕本件不持字体、不读资产、不联网；除本包类型外不引用 core 下断行 / 分页 /
 * 竖排任一兄弟件，纯 JVM 可测。
 */
data class JustifyInput(
    /** 本行字符槽，按下标顺序排列；空行传空列表。 */
    val line: List<CharSlot>,
    /** 是否段首行：首行缩进只落在段首。 */
    val isParagraphStart: Boolean,
    /** 是否段尾行：段尾行两端对齐时不拉伸。 */
    val isParagraphEnd: Boolean,
    /** 版心可用宽（已含缩进所占位置）。 */
    val availableWidth: Float,
    /** 字宽注入：返回单槽字身宽（不含附加间隙与拉伸量）。 */
    val widthOf: (CharSlot) -> Float,
)
