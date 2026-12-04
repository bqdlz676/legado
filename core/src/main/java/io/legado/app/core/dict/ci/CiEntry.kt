package io.legado.app.core.dict.ci

/**
 * 词条（词 / 成语）只读快照。
 *
 * 可空口径（缺什么标什么，禁止用邻字段凑数）：
 * - [pinyin] 词级拼音；缺词级读音为 null，本层不逐字合成（逐字兜底归运行时装配层）；
 * - [gloss] 释义；空释义为 null，不拿拼音、出处或置信档顶替；
 * - [freq] 字频；本批源表无频位列，恒为 null，留待语料字频层回填。
 *
 * [headChar] 词条首字，前缀桶与首字分组的回源锚点；空词不入表，故非空。
 */
data class CiEntry(
    val word: String,
    val pinyin: String?,
    val gloss: String?,
    val freq: Int?,
    val headChar: String,
)
