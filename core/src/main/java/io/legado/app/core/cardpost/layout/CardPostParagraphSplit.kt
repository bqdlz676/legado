package io.legado.app.core.cardpost.layout

import kotlin.math.ceil

/**
 * 摘录卡片正文 · 段落切分与留痕纯函数（纯 JVM）。
 * 为什么按段切：卡片版面小，超长摘录若按字符硬切会把句子 / 段落拦腰截断；按既有段落
 * （换行分隔）成段，排不下的整段标 [ParagraphSlice.carriedOver] 留痕，交上层分段成卡，
 * 本件不在卡面硬塞半段。
 */
object CardPostParagraphSplit {

    /** 换行判定字符集：`\n` 分段，`\r` 折叠进 `\n`；连续换行只出一个空段，空白段由调用方折叠。 */
    private val LINE_BREAK_CHARS = charArrayOf('\n', '\r')

    /**
     * 把正文切成段落列表：以换行符分隔；段内首尾空白折叠；纯空白段剔除（连续换行不出空槽位）。
     * 为什么剔除空白段：空段在卡面上只占行高不承载文字，留着会把版面预算白白扣掉。
     * @return 非空白段落，保留原文先后顺序。
     */
    fun split(body: String): List<String> {
        if (body.isEmpty()) return emptyList()
        return body.split(*LINE_BREAK_CHARS)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /**
     * 一段文本在给定每行字数下所需行数：按整行向上取整，不留半行裁切。
     * 为什么向上取整：末行不足一行仍占一个行槽，行数按整行计才不虚减版面。
     * @param charsPerLine 每行可容字数（格折算后）；≤0 时返回 0，由门面判非法几何。
     */
    fun linesFor(text: String, charsPerLine: Int): Int {
        if (charsPerLine <= 0) return 0
        if (text.isEmpty()) return 0
        return ceil(text.length.toFloat() / charsPerLine).toInt()
    }
}

/**
 * 段落排布结果切片（不可变；留痕用）。
 * @param index 段落原始序号（自 0 起，按切分顺序）。
 * @param text 段落文本（已折叠空白）。
 * @param lines 该段在当前字号 / 版宽下占的整行数。
 * @param carriedOver `true` = 本段未能排入卡片，溢出留痕，须上层另起一张卡承接；
 * `false` = 本段已排入当前卡片。
 */
data class ParagraphSlice(
    val index: Int,
    val text: String,
    val lines: Int,
    val carriedOver: Boolean,
)
