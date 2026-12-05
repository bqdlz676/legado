package io.legado.app.core.a2.vocab2

import kotlin.math.pow

/**
 * 词表裁剪辅助件：长词惩罚得分、词形长度与条目合法性判定。
 *
 * 为什么把打分从核心件拆出：覆盖率截断按得分排序，长词惩罚的指数口径可能随语种
 * （单字汉语 vs 分词西文）调整；辅助件封闭打分公式，核心件只负责裁剪收口。
 */
object VocabScore2 {

    /**
     * 长词惩罚得分：score = freq / length^exponent。
     *
     * 长度越大、指数越高，长词被摊薄越狠；频次低的长词在覆盖率截断中先被剔除。
     * 频次为负、长度非正、指数为负均属非法口径，返回 0.0 不参与排序。
     */
    fun penalizedScore(freq: Int, length: Int, exponent: Double): Double {
        if (freq < 0 || length <= 0 || exponent < 0.0) return 0.0
        return freq / length.pow(exponent)
    }

    /** 词形长度（UTF-16 码元数）；先去首尾空白再计量，避免缩进空格拉长词形。 */
    fun termLength(term: String): Int = term.trim().length

    /** 条目合法性：词形非空白且频次非负。 */
    fun isValid(term: String, freq: Int): Boolean = term.isNotBlank() && freq >= 0
}
