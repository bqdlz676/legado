package io.legado.app.core.text.sentence

/**
 * 句读切分可配置项；默认值集中在 companion 常量区，供排版 / 注疏两层覆写。
 *
 * 为什么做成值对象而不是散落布尔参数：断句口径会被典故锚点、朗读停顿、排版换行三处
 * 复用，口径必须一处改处处一致；纯 JVM 不可变对象，不读配置、不持状态、不引平台 API。
 *
 * 〔与既有件划界〕[core.compute.ProsodySentenceSplitter] 判句 / 读 / 顿层级、对仗与
 * 韵脚；本件只出扁平句列与句级锚点区间，不补韵律层级、不配对仗、不压韵脚。
 */
data class SentenceProfile(

    /** 是否把分号（全角 `；` 与半角 `;`）当断句；false 时分号只作句内停顿，并入上一句。 */
    val breakOnSemicolon: Boolean = DEFAULT_BREAK_ON_SEMICOLON,

    /**
     * 极短句合并阈值：正文长度小于该值的句与下一句并成一句；0 关闭合并。
     * 合并区间跨原两句，文本取原文整段直摘（含句内原标点留痕）；末句无后继则保留。
     */
    val shortMergeThreshold: Int = DEFAULT_SHORT_MERGE_THRESHOLD,

    /** 书名号（《》〈〉）内是否保护不断；false 时书名号内的断句标点照常切。 */
    val protectBookTitle: Boolean = DEFAULT_PROTECT_BOOK_TITLE,
) {

    companion object {

        /** 默认分号即断句：古文 `；` 与句末完足停顿同级，白话段亦可在分号处收句。 */
        const val DEFAULT_BREAK_ON_SEMICOLON: Boolean = true

        /** 默认关闭极短句合并：锚点精度优先，先不把短句并掉；需要连读节奏时上层覆写。 */
        const val DEFAULT_SHORT_MERGE_THRESHOLD: Int = 0

        /** 默认保护书名号：题名内的句读标点不构成句界，避免把篇名切成两句。 */
        const val DEFAULT_PROTECT_BOOK_TITLE: Boolean = true

        /** 出厂缺省口径；与无参构造同值，供接线层显式传「内核默认」。 */
        val Default: SentenceProfile = SentenceProfile()
    }

    /**
     * 断句标点判定：句读四标点（。！？）与省略号 `…`、破折号 `—` 恒断；
     * 分号按 [breakOnSemicolon] 开关。其余字符（含逗号、顿号、冒号）只作句内停顿。
     */
    fun isBreakChar(c: Char): Boolean = when (c) {
        '。', '！', '？', '…', '—' -> true
        '；', ';' -> breakOnSemicolon
        else -> false
    }
}
