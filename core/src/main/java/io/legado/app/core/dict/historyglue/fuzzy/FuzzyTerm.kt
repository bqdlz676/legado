package io.legado.app.core.dict.historyglue.fuzzy

/**
 * 近词召回的候选词条（本包输入模型，纯 JVM 不可变值）。
 *
 * @param word 候选词面；空白折叠后为空的候选在召回时剔入留痕、不参与距离计算
 * @param frequency 词频（历史查询次数）；同距离近词按词频降序排序，负值在入口钳到 0
 */
data class FuzzyTerm(
    val word: String,
    val frequency: Int,
)
