package io.legado.app.core.a11y.deepen.speak

/**
 * 拼装后保留的一个段位片段（不可变）；缺项已跳过，故不存在空白片段。
 *
 * @param section 段位角色，回写 [SpeakSegment.section]。
 * @param text 段位成文：气口已补、句截已收，可直接交 TTS 层。
 */
data class SpeakPart(
    val section: SpeakSection,
    val text: String,
)

/**
 * 拼装结果（不可变）。
 *
 * @param parts 保留段位，顺序恒为 标题 → 正文 → 状态；缺项不占位。
 * @param assembledText 可直接念出的合成文本；段位间用气口占位分隔。
 * @param breathCount 标点间补入的气口数量；段位分隔不计入。
 * @param truncated 正文是否按句（或硬截字）截断过。
 * @param omittedTail 截断后是否有句子被整体舍弃。
 */
data class SpeakPiece(
    val parts: List<SpeakPart>,
    val assembledText: String,
    val breathCount: Int,
    val truncated: Boolean,
    val omittedTail: Boolean,
)
