package io.legado.app.core.dict.char

/**
 * 单字字书条目：音 / 义 / 形 / 异体 / 出处的只读快照（core 零平台依赖，不持平台类型）。
 *
 * 可空字段口径（缺什么标什么，禁止用邻字段凑数）：
 * - [radical] 部首：本批源表无独立部首列；说文表部首归 [ShuowenIndex]，未在此回填；
 * - [strokes] 笔画：本批源表无笔画数列；康熙 v3f 笔画嵌在条目正文中，本件不解析；
 * - [gloss] 释义：缺失为 null，不允许拿读音、部首或例句顶替。
 *
 * [pinyin] 保序去重的读音列表（多音并列，后见读音不覆盖先见读音）；
 * [variants] 保序去重的关联字形；[sources] 贡献本条目的源表 relPath 与行内来源标签并集，
 * 可回源是哪张表喂出这条。
 */
data class CharEntry(
    val char: String,
    val pinyin: List<String>,
    val radical: String?,
    val strokes: Int?,
    val gloss: String?,
    val variants: List<String>,
    val sources: List<String>,
)
