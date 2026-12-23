package io.legado.app.core.readingdeepen.wrap

/**
 * 行内断点留痕封闭族：每条被规则拦下或被迫硬切的位置都落明确结论，不出现静默跳过。
 *
 * 为什么四类分开留痕：避头尾拦截是排版规则生效，词 / 数字保护是单元不拆，硬切是
 * 兜底失控；三类回查路径不同，混记一条会让接线层分不清是规则问题还是容量问题。
 */
sealed interface WrapTrace {

    /** 避头尾拦截：候选断点因 [ch] 触犯行首 / 行尾禁则被跳过。 */
    data class KinsokuSkipped(
        val index: Int,
        val ch: Char,
        val side: KinsokuSide,
        val reason: String,
    ) : WrapTrace

    /** 英文词受保护：整团字母不切，断点只能落在词外空格。 */
    data class WordProtected(val text: String, val start: Int, val end: Int) : WrapTrace

    /** 数字 + 单位整团受保护：数字、小数点与尾随单位不切。 */
    data class NumberUnitProtected(val text: String, val start: Int, val end: Int) : WrapTrace

    /** 无合法断点被迫按字硬切；[index] 为硬切落点，[ch] 为被切到的字。 */
    data class HardCut(val index: Int, val ch: Char) : WrapTrace
}

/** 避头尾被触犯的一侧：断点前还是断点后。 */
enum class KinsokuSide {

    /** 断点前一字触犯行尾禁则（开括号不能留在行尾）。 */
    END,

    /** 断点后一字触犯行首禁则（闭标点不能提到行首）。 */
    START,
}
