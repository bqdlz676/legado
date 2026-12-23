package io.legado.app.audio

/**
 * 朗读断句单元（X74 桥件数据模型，纯 JVM 不可变值）。
 *
 * 〔下标口径〕[charStart] / [charEnd] 是原正文的 UTF-16 字符下标，与系统
 * `UtteranceProgressListener.onRangeStart(start, end)` 的区间口径一致：后续壳层高亮直接拿
 * 这两个下标去正文跨度取词，不做二次换算。区间约定半开：`[charStart, charEnd)`，
 * 且 `0 <= charStart < charEnd <= 原文长度`。
 *
 * 〔切片口径〕[text] 是 `原文.substring(charStart, charEnd)` 的原样切片，句末标点保留在
 * 句内；断句器不做繁简转换、不改写字词，只切边界。
 *
 * 〔代理对〕[charStart] 不会落在低代理上，[charEnd] 不会落在高代理上，避免把 emoji / 生僻
 * 字的代理对切成两半导致合成乱码。
 *
 * @param index 在本次断句结果中的序号，从 0 起；句子跳转与进度回调用它定位。
 * @param charStart 句首字符下标（含前导空白已被跳过）。
 * @param charEnd 句尾字符下标（不含）。
 * @param text 句内文本原样切片。
 * @param pauseBeforeMs 本段之前的停顿（ms）；默认 0，无词典 / 纯标点旧用例行为不破。
 * @param pauseAfterMs 本段之后的停顿（ms）；默认 0。
 * @param pauseKind 本段停顿主导类别；无停顿为 null。
 */
data class TtsSegment(
    val index: Int,
    val charStart: Int,
    val charEnd: Int,
    val text: String,
    val pauseBeforeMs: Int = 0,
    val pauseAfterMs: Int = 0,
    val pauseKind: PauseKind? = null,
) {

    /** 句内字符数（UTF-16 码元数），进度估算按它累计字数。 */
    val charCount: Int get() = charEnd - charStart

    init {
        require(charStart >= 0) { "句首下标不能为负: $charStart" }
        require(charEnd > charStart) { "句尾下标必须大于句首: [$charStart, $charEnd)" }
        require(text.length == charCount) { "切片长度与区间不一致: $text" }
        require(pauseBeforeMs >= 0) { "段前停顿不能为负: $pauseBeforeMs" }
        require(pauseAfterMs >= 0) { "段后停顿不能为负: $pauseAfterMs" }
    }
}
